package com.devtools.errmap;

import com.devtools.errmap.ErrorCodeRegistry.MappingEntry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class ErrorMappingConfig {

    @Bean
    public ErrorCodeRegistry errorCodeRegistry() {
        ErrorCodeRegistry registry = new ErrorCodeRegistry();
        registry.loadSnapshot("v1", createDefaultMappings(), createDefaultReverseMappings());
        return registry;
    }

    @Bean
    public ErrorMappingService errorMappingService(ErrorCodeRegistry registry) {
        return new ErrorMappingService(registry, this::defaultSensitiveFilter);
    }

    /**
     * 默认敏感信息过滤钩子。
     * 过滤语义：移除可能包含的IP地址、主机名等敏感模式。
     * 本实现为示例钩子，实际使用可根据业务需求增强。
     */
    private String defaultSensitiveFilter(String input) {
        if (input == null) return null;
        String filtered = input
                .replaceAll("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}", "[IP_MASKED]")
                .replaceAll("(?i)hostname[=:][^,\\s]+", "hostname=[HOST_MASKED]")
                .replaceAll("(?i)password[=:][^,\\s]+", "password=[PASSWORD_MASKED]")
                .replaceAll("(?i)secret[=:][^,\\s]+", "secret=[SECRET_MASKED]");
        return filtered;
    }

    private Map<String, MappingEntry> createDefaultMappings() {
        Map<String, MappingEntry> mappings = new HashMap<>();

        mappings.put("INVALID_PARAMETER",
                new MappingEntry("BAD_REQUEST", 400, false, true, "请求参数无效"));

        mappings.put("NULL_INPUT",
                new MappingEntry("BAD_REQUEST", 400, false, true, "输入不能为空"));

        mappings.put("NOT_FOUND",
                new MappingEntry("NOT_FOUND", 404, false, true, "资源不存在"));

        mappings.put("CONFLICT",
                new MappingEntry("CONFLICT", 409, false, true, "资源状态冲突"));

        mappings.put("RATE_LIMIT_EXCEEDED",
                new MappingEntry("TOO_MANY_REQUESTS", 429, true, true, "请求频率超限，请稍后重试"));

        mappings.put("SERVICE_UNAVAILABLE",
                new MappingEntry("SERVICE_UNAVAILABLE", 503, true, true, "服务暂时不可用"));

        mappings.put("TIMEOUT",
                new MappingEntry("GATEWAY_TIMEOUT", 504, true, true, "请求超时"));

        mappings.put("INTERNAL_ERROR",
                new MappingEntry("INTERNAL_ERROR", 500, false, false, "系统处理中发生错误"));

        mappings.put("DEPRECATED_CODE",
                new MappingEntry("DEPRECATED_ERROR", 500, false, false, "该错误码已弃用",
                        "Use NEW_ERROR_CODE instead, will be removed in v2"));

        return mappings;
    }

    private Map<String, String> createDefaultReverseMappings() {
        Map<String, String> reverse = new HashMap<>();
        reverse.put("BAD_REQUEST", "INVALID_PARAMETER");
        reverse.put("NOT_FOUND", "NOT_FOUND");
        reverse.put("CONFLICT", "CONFLICT");
        reverse.put("TOO_MANY_REQUESTS", "RATE_LIMIT_EXCEEDED");
        reverse.put("SERVICE_UNAVAILABLE", "SERVICE_UNAVAILABLE");
        reverse.put("GATEWAY_TIMEOUT", "TIMEOUT");
        reverse.put("INTERNAL_ERROR", "INTERNAL_ERROR");
        reverse.put("DEPRECATED_ERROR", "DEPRECATED_CODE");
        return reverse;
    }
}
