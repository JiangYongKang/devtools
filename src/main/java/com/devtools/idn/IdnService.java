package com.devtools.idn;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class IdnService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_DOMAIN = "EMPTY_DOMAIN";
    private static final String ERROR_CODE_TOO_LONG = "DOMAIN_TOO_LONG";
    private static final String ERROR_CODE_TOO_MANY_LABELS = "TOO_MANY_LABELS";
    private static final String ERROR_CODE_LABEL_TOO_LONG = "LABEL_TOO_LONG";
    private static final String ERROR_CODE_EMPTY_LABEL = "EMPTY_LABEL";
    private static final String ERROR_CODE_INVALID_CHAR = "INVALID_CHAR";
    private static final String ERROR_CODE_INVALID_LDH = "INVALID_LDH";
    private static final String ERROR_CODE_MIXED_SCRIPT = "MIXED_SCRIPT";
    private static final String ERROR_CODE_INVALID_PUNYCODE = "INVALID_PUNYCODE";
    private static final String ERROR_CODE_INVALID_DIRECTION = "INVALID_DIRECTION";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";

    private static final int DEFAULT_MAX_LABEL_LENGTH = 63;
    private static final int DEFAULT_MAX_TOTAL_LENGTH = 253;
    private static final int DEFAULT_MAX_LABEL_COUNT = 127;
    private static final int DEFAULT_MAX_BATCH_SIZE = 100;

    private static final String ACE_PREFIX = "xn--";
    private static final String ACE_PREFIX_LOWER = "xn--";
    private static final String ACE_PREFIX_UPPER = "XN--";

    /**
     * 获取默认最大单标签长度。
     * DNS 规范限制标签长度不超过 63 字节（Punycode 编码后）。
     * 线程安全：静态常量，线程安全。
     * 最坏情况复杂度：O(1)。
     */
    public static int getDefaultMaxLabelLength() {
        return DEFAULT_MAX_LABEL_LENGTH;
    }

    /**
     * 获取默认最大总长度。
     * DNS 规范限制域名总长度不超过 253 字节。
     * 线程安全：静态常量，线程安全。
     * 最坏情况复杂度：O(1)。
     */
    public static int getDefaultMaxTotalLength() {
        return DEFAULT_MAX_TOTAL_LENGTH;
    }

    /**
     * 获取默认最大标签级数。
     * DNS 规范限制标签数量不超过 127。
     * 线程安全：静态常量，线程安全。
     * 最坏情况复杂度：O(1)。
     */
    public static int getDefaultMaxLabelCount() {
        return DEFAULT_MAX_LABEL_COUNT;
    }

    /**
     * 获取默认最大批量大小。
     * 线程安全：静态常量，线程安全。
     * 最坏情况复杂度：O(1)。
     */
    public static int getDefaultMaxBatchSize() {
        return DEFAULT_MAX_BATCH_SIZE;
    }

    /**
     * 转换单个域名（Unicode ↔ Punycode）。
     * 大小写归一顺序：先输入去首尾空白，再按方向执行转换，输出时统一小写（如配置）。
     * 标签空段拒绝：空标签（如连续点号或首尾点号）立即拒绝。
     * 最坏情况复杂度：O(N)，其中 N 为域名长度；标签切分线性扫描一次，Punycode 编解码线性处理。
     * 线程安全：无状态服务，线程安全。
     * 批量独立转换假设：每个域名独立转换，不共享状态。
     */
    public IdnConvertResult convert(IdnConvertRequest request) {
        if (request == null) {
            throw new IdnException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.domain() == null) {
            throw new IdnException(ERROR_CODE_NULL_INPUT, "Domain cannot be null", "domain");
        }

        String domain = request.domain().trim();
        if (domain.isEmpty()) {
            throw new IdnException(ERROR_CODE_EMPTY_DOMAIN, "Domain cannot be blank", "domain");
        }

        String direction = request.effectiveDirection();
        if (!IdnConvertRequest.DIRECTION_TO_PUNYCODE.equals(direction) &&
            !IdnConvertRequest.DIRECTION_TO_UNICODE.equals(direction)) {
            throw new IdnException(ERROR_CODE_INVALID_DIRECTION,
                    "Invalid direction: " + direction, "direction");
        }

        boolean toPunycode = IdnConvertRequest.DIRECTION_TO_PUNYCODE.equals(direction);
        boolean lowerCaseOutput = request.effectiveLowerCaseOutput();
        boolean allowMixedScript = request.effectiveAllowMixedScript();
        int maxLabelLength = request.effectiveMaxLabelLength();
        int maxTotalLength = request.effectiveMaxTotalLength();
        int maxLabelCount = request.effectiveMaxLabelCount();

        boolean hasTrailingDot = domain.endsWith(".") && domain.length() > 1;
        if (hasTrailingDot) {
            domain = domain.substring(0, domain.length() - 1);
        }

        String[] labels = domain.split("\\.", -1);

        if (labels.length > maxLabelCount) {
            throw new IdnException(ERROR_CODE_TOO_MANY_LABELS,
                    "Label count (" + labels.length + ") exceeds limit (" + maxLabelCount + ")",
                    "domain");
        }

        for (int i = 0; i < labels.length; i++) {
            if (labels[i].isEmpty()) {
                throw new IdnException(ERROR_CODE_EMPTY_LABEL,
                        "Empty label at position " + i, "label[" + i + "]");
            }
        }

        String[] outputLabels = new String[labels.length];
        boolean[] punycodeLabels = new boolean[labels.length];
        boolean mixedScriptDetected = false;

        for (int i = 0; i < labels.length; i++) {
            String label = labels[i];
            boolean isPunycode = isPunycodeLabel(label);
            punycodeLabels[i] = isPunycode;

            String processedLabel;
            if (toPunycode) {
                if (isPunycode) {
                    validatePunycodeLabel(label, maxLabelLength);
                    processedLabel = lowerCaseOutput ? label.toLowerCase(Locale.ROOT) : label;
                } else {
                    validateUnicodeLabel(label, allowMixedScript, maxLabelLength);
                    boolean hasNonAscii = hasNonAscii(label);
                    processedLabel = toPunycodeLabel(label);
                    if (lowerCaseOutput) {
                        processedLabel = processedLabel.toLowerCase(Locale.ROOT);
                    }
                    if (hasNonAscii) {
                        punycodeLabels[i] = true;
                    }
                }
            } else {
                if (isPunycode) {
                    validatePunycodeLabel(label, maxLabelLength);
                    processedLabel = fromPunycodeLabel(label);
                    if (lowerCaseOutput) {
                        processedLabel = processedLabel.toLowerCase(Locale.ROOT);
                    }
                    punycodeLabels[i] = false;
                } else {
                    validateUnicodeLabel(label, allowMixedScript, maxLabelLength);
                    processedLabel = lowerCaseOutput ? label.toLowerCase(Locale.ROOT) : label;
                }
            }

            if (processedLabel.length() > maxLabelLength) {
                throw new IdnException(ERROR_CODE_LABEL_TOO_LONG,
                        "Label " + i + " length (" + processedLabel.length() +
                                ") exceeds limit (" + maxLabelLength + ")",
                        "label[" + i + "]");
            }

            outputLabels[i] = processedLabel;
        }

        if (!allowMixedScript && toPunycode) {
            mixedScriptDetected = detectMixedScript(labels);
        } else if (!allowMixedScript && !toPunycode) {
            mixedScriptDetected = detectMixedScript(outputLabels);
        }

        StringBuilder outputBuilder = new StringBuilder();
        for (int i = 0; i < outputLabels.length; i++) {
            if (i > 0) {
                outputBuilder.append('.');
            }
            outputBuilder.append(outputLabels[i]);
        }
        if (hasTrailingDot) {
            outputBuilder.append('.');
        }

        String outputDomain = outputBuilder.toString();
        int totalLength = outputDomain.length();

        if (totalLength > maxTotalLength) {
            throw new IdnException(ERROR_CODE_TOO_LONG,
                    "Total domain length (" + totalLength + ") exceeds limit (" + maxTotalLength + ")",
                    "domain");
        }

        return new IdnConvertResult(
                request.domain(),
                outputDomain,
                direction,
                lowerCaseOutput,
                labels.length,
                totalLength,
                outputLabels,
                punycodeLabels,
                mixedScriptDetected
        );
    }

    /**
     * 批量转换域名。
     * 大小写归一顺序：委托 convert() 方法处理。
     * 标签空段拒绝：委托 convert() 方法处理。
     * 最坏情况复杂度：O(M * N)，其中 M 为批量条数，N 为单域名平均长度。
     * 线程安全：无状态服务，线程安全。
     * 批量独立转换假设：每个项独立转换，失败项不影响其他项（除非 failFast=true）。
     */
    public IdnBatchConvertResult batchConvert(IdnBatchConvertRequest request) {
        if (request == null || request.items() == null) {
            throw new IdnException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<IdnConvertRequest> items = request.items();
        int batchSize = items.size();
        int maxBatchSize = request.effectiveMaxBatchSize();

        if (batchSize > maxBatchSize) {
            throw new IdnException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + maxBatchSize + ")");
        }

        String defaultDirection = request.effectiveDirection();
        boolean defaultLowerCaseOutput = request.effectiveLowerCaseOutput();
        boolean defaultAllowMixedScript = request.effectiveAllowMixedScript();
        int defaultMaxLabelLength = request.effectiveMaxLabelLength();
        int defaultMaxTotalLength = request.effectiveMaxTotalLength();
        int defaultMaxLabelCount = request.effectiveMaxLabelCount();
        boolean failFast = request.effectiveFailFast();

        List<IdnBatchConvertResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            IdnConvertRequest item = items.get(i);
            IdnConvertRequest mergedItem = mergeWithDefaults(item,
                    defaultDirection, defaultLowerCaseOutput, defaultAllowMixedScript,
                    defaultMaxLabelLength, defaultMaxTotalLength, defaultMaxLabelCount);

            try {
                IdnConvertResult result = convert(mergedItem);
                results.add(new IdnBatchConvertResult.BatchResultItem(i, true, result, null, null, null));
                successCount++;
            } catch (IdnException e) {
                results.add(new IdnBatchConvertResult.BatchResultItem(i, false, null,
                        e.getErrorCode(), e.getMessage(), e.getComponent()));
                failureCount++;
                if (failFast) {
                    for (int j = i + 1; j < batchSize; j++) {
                        results.add(new IdnBatchConvertResult.BatchResultItem(j, false, null,
                                "SKIPPED", "Skipped due to failFast", null));
                    }
                    failureCount += (batchSize - i - 1);
                    break;
                }
            }
        }

        return new IdnBatchConvertResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    /**
     * 将单项请求与批处理默认值合并。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private IdnConvertRequest mergeWithDefaults(IdnConvertRequest item,
            String defaultDirection, boolean defaultLowerCaseOutput, boolean defaultAllowMixedScript,
            int defaultMaxLabelLength, int defaultMaxTotalLength, int defaultMaxLabelCount) {
        if (item == null) {
            return null;
        }
        String direction = item.direction() != null ? item.direction() : defaultDirection;
        Boolean lowerCaseOutput = item.lowerCaseOutput() != null ? item.lowerCaseOutput() : defaultLowerCaseOutput;
        Boolean allowMixedScript = item.allowMixedScript() != null ? item.allowMixedScript() : defaultAllowMixedScript;
        Integer maxLabelLength = item.maxLabelLength() != null ? item.maxLabelLength() : defaultMaxLabelLength;
        Integer maxTotalLength = item.maxTotalLength() != null ? item.maxTotalLength() : defaultMaxTotalLength;
        Integer maxLabelCount = item.maxLabelCount() != null ? item.maxLabelCount() : defaultMaxLabelCount;

        return new IdnConvertRequest(item.domain(), direction, lowerCaseOutput, allowMixedScript,
                maxLabelLength, maxTotalLength, maxLabelCount);
    }

    /**
     * 检查标签是否为 Punycode 格式（以 ACE 前缀开头）。
     * 大小写归一：接受 xn-- 和 XN-- 两种前缀。
     * 最坏情况复杂度：O(1) 前缀检查。
     * 线程安全：无状态，线程安全。
     */
    private boolean isPunycodeLabel(String label) {
        if (label.length() < ACE_PREFIX.length()) {
            return false;
        }
        String prefix = label.substring(0, ACE_PREFIX.length());
        return ACE_PREFIX_LOWER.equalsIgnoreCase(prefix);
    }

    /**
     * 验证 Punycode 标签格式。
     * 标签空段拒绝：已在上层检查。
     * 最坏情况复杂度：O(N) 字符校验，N 为标签长度。
     * 线程安全：无状态，线程安全。
     */
    private void validatePunycodeLabel(String label, int maxLabelLength) {
        if (label.length() < ACE_PREFIX.length() + 1) {
            throw new IdnException(ERROR_CODE_INVALID_PUNYCODE,
                    "Punycode label too short: " + label, "label");
        }

        String body = label.substring(ACE_PREFIX.length());
        if (body.isEmpty()) {
            throw new IdnException(ERROR_CODE_INVALID_PUNYCODE,
                    "Punycode label has empty body: " + label, "label");
        }

        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (!isValidLdhChar(c)) {
                throw new IdnException(ERROR_CODE_INVALID_LDH,
                        "Invalid character in Punycode label at position " + i, "label");
            }
        }

        if (body.length() > maxLabelLength - ACE_PREFIX.length()) {
            throw new IdnException(ERROR_CODE_LABEL_TOO_LONG,
                    "Punycode label body too long", "label");
        }
    }

    /**
     * 验证 Unicode 标签。
     * 标签空段拒绝：已在上层检查。
     * 标签长度检查：先检查输入标签长度。
     * 混合脚本检测：如不允许混合脚本，检测是否包含多脚本字符。
     * 最坏情况复杂度：O(N) 线性扫描字符，N 为标签长度。
     * 线程安全：无状态，线程安全。
     */
    private void validateUnicodeLabel(String label, boolean allowMixedScript, int maxLabelLength) {
        if (label.length() > maxLabelLength) {
            throw new IdnException(ERROR_CODE_LABEL_TOO_LONG,
                    "Label length (" + label.length() + ") exceeds limit (" + maxLabelLength + ")",
                    "label");
        }

        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            if (c == 0) {
                throw new IdnException(ERROR_CODE_INVALID_CHAR,
                        "Null character in label at position " + i, "label");
            }
        }

        if (!allowMixedScript) {
            detectSingleLabelMixedScript(label);
        }
    }

    /**
     * 检查字符是否为合法 LDH（Letter, Digit, Hyphen）字符。
     * LDH 规则：字母、数字、连字符；连字符不能在首尾。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private boolean isValidLdhChar(char c) {
        return (c >= 'a' && c <= 'z') ||
               (c >= 'A' && c <= 'Z') ||
               (c >= '0' && c <= '9') ||
               c == '-';
    }

    /**
     * 检查标签是否包含非 ASCII 字符。
     * 用于判断标签是否需要 Punycode 编码。
     * 最坏情况复杂度：O(N)，N 为标签长度。
     * 线程安全：无状态，线程安全。
     */
    private boolean hasNonAscii(String label) {
        for (int i = 0; i < label.length(); i++) {
            if (label.charAt(i) > 127) {
                return true;
            }
        }
        return false;
    }

    /**
     * 检测是否包含混合脚本（整个域名）。
     * 混合脚本检测：基于 Unicode Script 属性的粗略检测。
     * 最坏情况复杂度：O(N) 线性扫描所有字符，N 为所有标签总长。
     * 线程安全：无状态，线程安全。
     */
    private boolean detectMixedScript(String[] labels) {
        int dominantScript = -1;

        for (String label : labels) {
            for (int i = 0; i < label.length(); i++) {
                char c = label.charAt(i);
                if (Character.isLetterOrDigit(c)) {
                    int script = Character.UnicodeScript.of(c).ordinal();
                    if (dominantScript == -1) {
                        dominantScript = script;
                    } else if (script != dominantScript) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * 检测单标签内是否包含混合脚本。
     * 混合脚本检测：如发现不同脚本字符，抛出 MIXED_SCRIPT 错误。
     * 最坏情况复杂度：O(N) 线性扫描，N 为标签长度。
     * 线程安全：无状态，线程安全。
     */
    private void detectSingleLabelMixedScript(String label) {
        int dominantScript = -1;

        for (int i = 0; i < label.length(); i++) {
            char c = label.charAt(i);
            if (!Character.isLetterOrDigit(c)) {
                continue;
            }
            Character.UnicodeScript script = Character.UnicodeScript.of(c);
            if (script == Character.UnicodeScript.COMMON ||
                script == Character.UnicodeScript.INHERITED ||
                script == Character.UnicodeScript.UNKNOWN) {
                continue;
            }
            int scriptOrd = script.ordinal();
            if (dominantScript == -1) {
                dominantScript = scriptOrd;
            } else if (scriptOrd != dominantScript) {
                throw new IdnException(ERROR_CODE_MIXED_SCRIPT,
                        "Mixed script detected in label at position " + i, "label");
            }
        }
    }

    /**
     * 将 Unicode 标签转换为 Punycode。
     * 使用 Java 内置 IDN.toASCII 实现。
     * 大小写归一：输出按 lowerCaseOutput 选项决定。
     * 最坏情况复杂度：O(N) 基于 IDN 库实现。
     * 线程安全：无状态，线程安全。
     */
    private String toPunycodeLabel(String unicodeLabel) {
        try {
            return java.net.IDN.toASCII(unicodeLabel, java.net.IDN.ALLOW_UNASSIGNED);
        } catch (IllegalArgumentException e) {
            throw new IdnException(ERROR_CODE_INVALID_PUNYCODE,
                    "Failed to encode to Punycode: " + e.getMessage(), "label");
        }
    }

    /**
     * 将 Punycode 标签转换为 Unicode。
     * 使用 Java 内置 IDN.toUnicode 实现。
     * 大小写归一：输出按 lowerCaseOutput 选项决定。
     * 最坏情况复杂度：O(N) 基于 IDN 库实现。
     * 线程安全：无状态，线程安全。
     */
    private String fromPunycodeLabel(String punycodeLabel) {
        try {
            return java.net.IDN.toUnicode(punycodeLabel, java.net.IDN.ALLOW_UNASSIGNED);
        } catch (IllegalArgumentException e) {
            throw new IdnException(ERROR_CODE_INVALID_PUNYCODE,
                    "Failed to decode Punycode: " + e.getMessage(), "label");
        }
    }
}
