package com.devtools.errmap;

import com.devtools.errmap.ErrorCodeRegistry.MappingEntry;
import com.devtools.errmap.ErrorCodeRegistry.RegistrySnapshot;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public class ErrorMappingService {

    private final ErrorCodeRegistry registry;
    private final Function<String, String> sensitiveFilter;

    public static final String FALLBACK_EXTERNAL_CODE = "UNKNOWN_ERROR";
    public static final int FALLBACK_HTTP_STATUS = 500;
    public static final String FALLBACK_USER_MESSAGE = "系统处理中发生错误，请稍后重试";

    public ErrorMappingService(ErrorCodeRegistry registry) {
        this(registry, input -> input);
    }

    public ErrorMappingService(ErrorCodeRegistry registry, Function<String, String> sensitiveFilter) {
        this.registry = registry;
        this.sensitiveFilter = sensitiveFilter == null ? input -> input : sensitiveFilter;
    }

    /**
     * 根据内部错误码映射到对外错误体。
     * 映射确定性：相同内部信号与码表版本下，对外码与HTTP状态确定。
     * 并发读快照可见性：通过AtomicReference获取快照引用，可见性由volatile写保证。
     * 最坏情况码表查找时间上界：O(1) HashMap查找。
     */
    public ErrorMappingResult mapError(String internalCode, String diagnosticContext) {
        return mapError(internalCode, diagnosticContext, null);
    }

    /**
     * 根据内部异常映射到对外错误体。
     * 映射确定性：相同内部异常类型与码表版本下，对外码与HTTP状态确定。
     * 并发读快照可见性：原子引用快照读取，多线程下确保快照一致性。
     * 最坏情况码表查找时间上界：O(1) HashMap查找。
     */
    public ErrorMappingResult mapError(Throwable throwable) {
        String internalCode = extractInternalCode(throwable);
        String diagnostic = buildDiagnosticContext(throwable);
        return mapError(internalCode, diagnostic, throwable);
    }

    private ErrorMappingResult mapError(String internalCode, String diagnosticContext, Throwable throwable) {
        RegistrySnapshot snapshot = registry.getSnapshot();
        MappingEntry entry = snapshot.getMapping(internalCode);

        String externalCode;
        int httpStatus;
        boolean retryable;
        boolean idempotent;
        String userMessage;
        boolean isUnknown;
        boolean isDeprecated;
        String deprecationInfo;

        if (entry == null) {
            externalCode = FALLBACK_EXTERNAL_CODE;
            httpStatus = FALLBACK_HTTP_STATUS;
            retryable = false;
            idempotent = false;
            userMessage = FALLBACK_USER_MESSAGE;
            isUnknown = true;
            isDeprecated = false;
            deprecationInfo = null;
        } else {
            externalCode = entry.getExternalCode();
            httpStatus = entry.getHttpStatus();
            retryable = entry.isRetryable();
            idempotent = entry.isIdempotent();
            userMessage = entry.getUserMessage();
            isUnknown = false;
            isDeprecated = entry.isDeprecated();
            deprecationInfo = entry.getDeprecationInfo();
        }

        DiagnosticContext processedDiagnostic = processDiagnostic(diagnosticContext);

        return new ErrorMappingResult(
                snapshot.getVersion(),
                internalCode,
                externalCode,
                httpStatus,
                retryable,
                idempotent,
                userMessage,
                processedDiagnostic,
                isUnknown,
                isDeprecated,
                deprecationInfo
        );
    }

    private String extractInternalCode(Throwable throwable) {
        if (throwable instanceof MappedException mapped) {
            return mapped.getInternalCode();
        }
        String className = throwable.getClass().getSimpleName();
        return className.toUpperCase();
    }

    private String buildDiagnosticContext(Throwable throwable) {
        StringBuilder sb = new StringBuilder();
        sb.append(throwable.getClass().getName());
        if (throwable.getMessage() != null) {
            sb.append(": ").append(throwable.getMessage());
        }
        StackTraceElement[] stack = throwable.getStackTrace();
        if (stack != null && stack.length > 0) {
            sb.append(" @ ").append(stack[0].toString());
        }
        return sb.toString();
    }

    /**
     * 处理诊断上下文，执行敏感信息过滤、长度截断和深度限制。
     * 敏感信息过滤钩子语义：通过构造函数注入的sensitiveFilter函数处理，默认保留原文。
     * 长度上界：MAX_DIAGNOSTIC_LENGTH，截断时添加TRUNCATED_SUFFIX标记。
     * 深度上界：MAX_DIAGNOSTIC_DEPTH，超过时停止递归。
     */
    private DiagnosticContext processDiagnostic(String rawDiagnostic) {
        if (rawDiagnostic == null) {
            return new DiagnosticContext(null, false, 0);
        }

        String filtered = sensitiveFilter.apply(rawDiagnostic);

        boolean truncated = false;
        int depth = calculateDepth(filtered);

        if (filtered.length() > ErrorCodeRegistry.MAX_DIAGNOSTIC_LENGTH) {
            int allowedLength = ErrorCodeRegistry.MAX_DIAGNOSTIC_LENGTH - ErrorCodeRegistry.TRUNCATED_SUFFIX.length();
            filtered = filtered.substring(0, allowedLength) + ErrorCodeRegistry.TRUNCATED_SUFFIX;
            truncated = true;
        }

        if (depth > ErrorCodeRegistry.MAX_DIAGNOSTIC_DEPTH) {
            filtered = depthLimitFilter(filtered, ErrorCodeRegistry.MAX_DIAGNOSTIC_DEPTH);
            truncated = true;
            depth = ErrorCodeRegistry.MAX_DIAGNOSTIC_DEPTH;
        }

        return new DiagnosticContext(filtered, truncated, depth);
    }

    private int calculateDepth(String text) {
        int maxDepth = 0;
        int currentDepth = 0;
        for (char c : text.toCharArray()) {
            if (c == '{' || c == '[' || c == '(') {
                currentDepth++;
                maxDepth = Math.max(maxDepth, currentDepth);
            } else if (c == '}' || c == ']' || c == ')') {
                currentDepth--;
            }
        }
        return maxDepth;
    }

    private String depthLimitFilter(String text, int maxDepth) {
        StringBuilder result = new StringBuilder();
        int currentDepth = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '{' || c == '[' || c == '(') {
                if (currentDepth >= maxDepth) {
                    result.append("[DEPTH_LIMITED]");
                    while (i < text.length() && currentDepth >= maxDepth) {
                        char nc = text.charAt(i);
                        if (nc == '{' || nc == '[' || nc == '(') currentDepth++;
                        if (nc == '}' || nc == ']' || nc == ')') currentDepth--;
                        i++;
                    }
                    continue;
                }
                currentDepth++;
            } else if (c == '}' || c == ']' || c == ')') {
                currentDepth--;
            }
            result.append(c);
            i++;
        }
        return result.toString();
    }

    /**
     * 根据对外错误码查询内部映射（对账支持）。
     * 映射确定性：版本不变下查询结果确定。
     * 并发读快照可见性：原子引用快照读取。
     * 最坏情况码表查找时间上界：O(1) HashMap查找。
     */
    public String lookupInternalCode(String externalCode) {
        RegistrySnapshot snapshot = registry.getSnapshot();
        return snapshot.getInternalByExternal(externalCode);
    }

    /**
     * 获取当前码表版本。
     * 并发读快照可见性：原子引用快照读取。
     * 最坏情况码表查找时间上界：O(1)。
     */
    public String getCurrentCodeTableVersion() {
        return registry.getSnapshot().getVersion();
    }

    public record DiagnosticContext(String content, boolean truncated, int depth) {}

    public record ErrorMappingResult(
            String codeTableVersion,
            String internalCode,
            String externalCode,
            int httpStatus,
            boolean retryable,
            boolean idempotent,
            String userMessage,
            DiagnosticContext diagnostic,
            boolean isUnknown,
            boolean isDeprecated,
            String deprecationInfo
    ) {}

    public static class MappedException extends RuntimeException {
        private final String internalCode;
        private final Map<String, Object> diagnosticData;

        public MappedException(String internalCode, String message) {
            this(internalCode, message, null, null);
        }

        public MappedException(String internalCode, String message, Throwable cause) {
            this(internalCode, message, cause, null);
        }

        public MappedException(String internalCode, String message, Throwable cause, Map<String, Object> diagnosticData) {
            super(message, cause);
            this.internalCode = internalCode;
            this.diagnosticData = diagnosticData == null ? Map.of() : Map.copyOf(diagnosticData);
        }

        public String getInternalCode() {
            return internalCode;
        }

        public Map<String, Object> getDiagnosticData() {
            return diagnosticData;
        }
    }
}
