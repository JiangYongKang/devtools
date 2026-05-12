package com.devtools.auditlog;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 字段覆盖顺序：按模板定义的 fieldName 字典序输出，确保键序确定。
 * 脱敏是否可逆：所有规则不可逆，由 MaskingService 统一处理。
 * 最坏情况序列化时间：O(n * log n) 字段排序 + O(n) 逐字段序列化，线性叠加。
 * 输出长度阶数：与字段数和每个字段长度线性相关，受 maxOutputBytes 约束。
 * 线程安全：使用 ConcurrentHashMap 管理模板缓存，读写并发安全；
 * 模板热换读一致性：模板缓存使用不可变快照，热换后新请求使用新模板，进行中请求使用旧模板。
 * 时区契约：时间戳使用 UTC 时区，ISO-8601 格式，精确到毫秒，与 DOC 对齐。
 */
public class AuditLogService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_NULL_TEMPLATE = "NULL_TEMPLATE";
    private static final String ERROR_CODE_TEMPLATE_NOT_FOUND = "TEMPLATE_NOT_FOUND";
    private static final String ERROR_CODE_MISSING_REQUIRED_FIELD = "MISSING_REQUIRED_FIELD";
    private static final String ERROR_CODE_OUTPUT_TOO_LARGE = "OUTPUT_TOO_LARGE";
    private static final String ERROR_CODE_NESTED_DEPTH_EXCEEDED = "NESTED_DEPTH_EXCEEDED";
    private static final String ERROR_CODE_TOO_MANY_FIELDS = "TOO_MANY_FIELDS";
    private static final String ERROR_CODE_INVALID_FIELD_TYPE = "INVALID_FIELD_TYPE";

    private static final String OUTPUT_VERSION = "1.0.0";

    private final ConcurrentHashMap<String, AuditLogTemplate> templateRegistry;
    private final MaskingService maskingService;
    private final DateTimeFormatter timestampFormatter;

    /**
     * 字段覆盖顺序：默认模板按插入顺序存入 registry。
     * 脱敏是否可逆：委托 MaskingService，所有规则不可逆。
     * 最坏情况序列化时间：构造函数 O(1)。
     * 输出长度阶数：不涉及输出。
     * 线程安全：构造时初始化 ConcurrentHashMap，线程安全。
     * 模板热换读一致性：注册的模板可被后续热换覆盖。
     * 时区契约：使用 UTC 时区，ISO-8601 格式。
     */
    public AuditLogService() {
        this.templateRegistry = new ConcurrentHashMap<>();
        this.maskingService = new MaskingService();
        this.timestampFormatter = DateTimeFormatter
                .ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
                .withZone(ZoneId.of("UTC"));
        registerBuiltinTemplates();
    }

    /**
     * 字段覆盖顺序：按模板配置的 maxNestedDepth 递归校验。
     * 脱敏是否可逆：脱敏仅在字段值层面对象/数组内部值不递归脱敏。
     * 最坏情况序列化时间：O(n) 字段数 + O(d) 嵌套深度遍历。
     * 输出长度阶数：与字段数和嵌套深度线性相关，受边界约束。
     * 线程安全：registry 读操作线程安全，序列化过程无共享状态。
     * 模板热换读一致性：模板引用在方法调用时快照，热换不影响当前调用。
     * 时区契约：timestampMillis 使用 UTC 毫秒，格式化为 ISO-8601。
     */
    public AuditLogResult processEvent(AuditLogEvent event, AuditLogTemplate template) {
        if (event == null) {
            throw new AuditLogException(ERROR_CODE_NULL_INPUT, "Event cannot be null");
        }
        if (template == null) {
            throw new AuditLogException(ERROR_CODE_NULL_TEMPLATE, "Template cannot be null");
        }

        Map<String, Object> payload = event.payload() != null ? event.payload() : Collections.emptyMap();
        validatePayload(payload, template);

        Map<String, Object> outputMap = buildOutputMap(event, template, payload);
        String json = serializeToSortedJson(outputMap);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);

        if (bytes.length > template.maxOutputBytes()) {
            throw new AuditLogException(
                    ERROR_CODE_OUTPUT_TOO_LARGE,
                    "Output size exceeds limit: " + bytes.length + " > " + template.maxOutputBytes(),
                    (long) bytes.length,
                    template.maxOutputBytes()
            );
        }

        return new AuditLogResult(
                json,
                outputMap.size(),
                bytes.length,
                template.templateName(),
                template.templateVersion()
        );
    }

    /**
     * 字段覆盖顺序：先校验必填字段，再校验字段数，最后递归校验嵌套深度。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(n) 字段校验 + O(d) 嵌套深度。
     * 输出长度阶数：不涉及输出。
     * 线程安全：无状态校验。
     * 模板热换读一致性：使用传入模板快照。
     * 时区契约：不涉及时间。
     */
    private void validatePayload(Map<String, Object> payload, AuditLogTemplate template) {
        for (AuditFieldConfig field : template.fields()) {
            if (field.required()) {
                Object value = payload.get(field.fieldName());
                if (value == null && field.defaultValue() == null) {
                    throw new AuditLogException(
                            ERROR_CODE_MISSING_REQUIRED_FIELD,
                            "Missing required field: " + field.fieldName(),
                            field.fieldName()
                    );
                }
            }
        }

        if (payload.size() > template.maxFieldCount()) {
            throw new AuditLogException(
                    ERROR_CODE_TOO_MANY_FIELDS,
                    "Field count exceeds limit: " + payload.size() + " > " + template.maxFieldCount(),
                    (long) payload.size(),
                    (long) template.maxFieldCount()
            );
        }

        int depth = calculateNestedDepth(payload);
        if (depth > template.maxNestedDepth()) {
            throw new AuditLogException(
                    ERROR_CODE_NESTED_DEPTH_EXCEEDED,
                    "Nested depth exceeds limit: " + depth + " > " + template.maxNestedDepth(),
                    depth,
                    template.maxNestedDepth()
            );
        }
    }

    /**
     * 字段覆盖顺序：递归计算对象/数组的最大嵌套深度。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(d) 递归遍历。
     * 输出长度阶数：不涉及输出。
     * 线程安全：无状态。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：不涉及时间。
     */
    private int calculateNestedDepth(Object obj) {
        if (obj instanceof Map) {
            int maxDepth = 1;
            for (Object value : ((Map<?, ?>) obj).values()) {
                maxDepth = Math.max(maxDepth, 1 + calculateNestedDepth(value));
            }
            return maxDepth;
        }
        if (obj instanceof List) {
            int maxDepth = 1;
            for (Object item : (List<?>) obj) {
                maxDepth = Math.max(maxDepth, 1 + calculateNestedDepth(item));
            }
            return maxDepth;
        }
        return 0;
    }

    /**
     * 字段覆盖顺序：先写入元数据字段，再写入 payload 字段，均按字典序排序。
     * 脱敏是否可逆：payload 字段按模板配置脱敏。
     * 最坏情况序列化时间：O(n * log n) 字段排序。
     * 输出长度阶数：字段数线性增长。
     * 线程安全：无共享状态。
     * 模板热换读一致性：使用传入模板快照。
     * 时区契约：timestampMillis 格式化为 ISO-8601 UTC。
     */
    private Map<String, Object> buildOutputMap(
            AuditLogEvent event,
            AuditLogTemplate template,
            Map<String, Object> payload
    ) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("version", OUTPUT_VERSION);
        meta.put("templateName", template.templateName());
        meta.put("templateVersion", template.templateVersion());
        meta.put("eventType", template.eventType());
        meta.put("eventId", event.eventId() != null ? event.eventId() : generateEventId());
        meta.put("timestamp", formatTimestamp(event.timestampMillis()));
        meta.put("timestampMillis", event.timestampMillis() != null ? event.timestampMillis() : Instant.now().toEpochMilli());

        List<AuditFieldConfig> sortedFields = new ArrayList<>(template.fields());
        sortedFields.sort(Comparator.comparing(AuditFieldConfig::fieldName));

        Map<String, Object> data = new LinkedHashMap<>();
        for (AuditFieldConfig field : sortedFields) {
            Object rawValue = payload.get(field.fieldName());
            if (rawValue == null) {
                rawValue = parseDefaultValue(field);
            }
            Object processedValue = processFieldValue(rawValue, field);
            if (processedValue != null) {
                data.put(field.fieldName(), processedValue);
            }
        }

        Map<String, Object> output = new LinkedHashMap<>();
        List<String> metaKeys = new ArrayList<>(meta.keySet());
        Collections.sort(metaKeys);
        for (String key : metaKeys) {
            output.put(key, meta.get(key));
        }
        output.put("data", data);

        return output;
    }

    /**
     * 字段覆盖顺序：根据 defaultValue 字符串解析为对应类型。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1)。
     * 输出长度阶数：不涉及输出。
     * 线程安全：无状态。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：不涉及时间。
     */
    private Object parseDefaultValue(AuditFieldConfig field) {
        if (field.defaultValue() == null) {
            return null;
        }
        return switch (field.fieldType()) {
            case STRING -> field.defaultValue();
            case INTEGER -> parseLongSafe(field.defaultValue());
            case BOOLEAN -> Boolean.parseBoolean(field.defaultValue());
            case TIMESTAMP_MILLIS -> parseLongSafe(field.defaultValue());
            default -> field.defaultValue();
        };
    }

    private Long parseLongSafe(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 字段覆盖顺序：先进行类型转换，再按规则脱敏（仅字符串类型支持脱敏）。
     * 脱敏是否可逆：所有脱敏不可逆。
     * 最坏情况序列化时间：O(n) 脱敏处理。
     * 输出长度阶数：与字段值长度线性相关。
     * 线程安全：委托 MaskingService，线程安全。
     * 模板热换读一致性：使用传入模板字段配置快照。
     * 时区契约：TIMESTAMP_MILLIS 不做格式化，保持原始数值。
     */
    private Object processFieldValue(Object rawValue, AuditFieldConfig field) {
        if (rawValue == null) {
            return null;
        }
        Object converted = convertType(rawValue, field.fieldType());
        if (converted == null) {
            throw new AuditLogException(
                    ERROR_CODE_INVALID_FIELD_TYPE,
                    "Cannot convert field '" + field.fieldName() + "' to type " + field.fieldType()
            );
        }
        if (converted instanceof String && field.maskingRule() != MaskingRule.NONE) {
            return maskingService.mask(converted, field.maskingRule());
        }
        return converted;
    }

    /**
     * 字段覆盖顺序：按 FieldType 枚举依次尝试转换。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1) 类型判断。
     * 输出长度阶数：不涉及输出。
     * 线程安全：无状态。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：不涉及时间。
     */
    private Object convertType(Object value, FieldType type) {
        String text = String.valueOf(value);
        return switch (type) {
            case STRING -> text;
            case INTEGER, TIMESTAMP_MILLIS -> {
                try {
                    yield Long.parseLong(text);
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
            case BOOLEAN -> {
                String lower = text.toLowerCase();
                if ("true".equals(lower) || "false".equals(lower)) {
                    yield Boolean.parseBoolean(lower);
                }
                yield null;
            }
            case OBJECT, ARRAY -> value;
        };
    }

    /**
     * 字段覆盖顺序：递归遍历，Map 按键字典序排序后输出。
     * 脱敏是否可逆：不涉及脱敏，仅序列化。
     * 最坏情况序列化时间：O(n * log n) 排序 + O(n) 拼接。
     * 输出长度阶数：与数据量线性相关。
     * 线程安全：无共享状态。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：时间字段已在上层格式化。
     */
    private String serializeToSortedJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder();
        serializeMap(map, sb);
        return sb.toString();
    }

    private void serializeMap(Map<String, Object> map, StringBuilder sb) {
        sb.append('{');
        List<String> keys = new ArrayList<>(map.keySet());
        Collections.sort(keys);
        boolean first = true;
        for (String key : keys) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"').append(escapeJson(key)).append('"').append(':');
            serializeValue(map.get(key), sb);
        }
        sb.append('}');
    }

    private void serializeValue(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
            return;
        }
        if (value instanceof String) {
            sb.append('"').append(escapeJson((String) value)).append('"');
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> mapValue = (Map<String, Object>) value;
            serializeMap(mapValue, sb);
        } else if (value instanceof List) {
            serializeList((List<?>) value, sb);
        } else {
            sb.append('"').append(escapeJson(String.valueOf(value))).append('"');
        }
    }

    private void serializeList(List<?> list, StringBuilder sb) {
        sb.append('[');
        boolean first = true;
        for (Object item : list) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            serializeValue(item, sb);
        }
        sb.append(']');
    }

    private String escapeJson(String text) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * 字段覆盖顺序：将毫秒时间戳格式化为 ISO-8601 UTC。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1) DateTimeFormatter 格式化。
     * 输出长度阶数：固定 24 字符格式。
     * 线程安全：DateTimeFormatter 不可变，线程安全。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：固定 UTC 时区，与 DOC 对齐。
     */
    private String formatTimestamp(Long millis) {
        long ts = millis != null ? millis : Instant.now().toEpochMilli();
        return timestampFormatter.format(Instant.ofEpochMilli(ts));
    }

    /**
     * 字段覆盖顺序：基于当前时间戳生成事件ID。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1)。
     * 输出长度阶数：固定长度。
     * 线程安全：使用 System.nanoTime 避免并发冲突。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：不涉及格式化，仅作为标识。
     */
    private String generateEventId() {
        return "evt-" + System.currentTimeMillis() + "-" + System.nanoTime() % 100000;
    }

    /**
     * 字段覆盖顺序：按 templateName:templateVersion 作为复合键。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1) HashMap 操作。
     * 输出长度阶数：不涉及输出。
     * 线程安全：ConcurrentHashMap 并发安全。
     * 模板热换读一致性：新注册模板覆盖旧版本，后续请求使用新模板。
     * 时区契约：不涉及时间。
     */
    public void registerTemplate(AuditLogTemplate template) {
        String key = buildTemplateKey(template.templateName(), template.templateVersion());
        templateRegistry.put(key, template);
    }

    public AuditLogTemplate getTemplate(String templateName, String templateVersion) {
        String key = buildTemplateKey(templateName, templateVersion);
        return templateRegistry.get(key);
    }

    private String buildTemplateKey(String name, String version) {
        return name + ":" + (version != null ? version : "default");
    }

    /**
     * 字段覆盖顺序：内置用户操作审计模板，字段按定义顺序。
     * 脱敏是否可逆：手机号、邮箱、身份证使用不可逆脱敏。
     * 最坏情况序列化时间：O(n) 初始化。
     * 输出长度阶数：不涉及输出。
     * 线程安全：构造时执行，无并发问题。
     * 模板热换读一致性：内置模板可被后续 registerTemplate 覆盖。
     * 时区契约：包含 timestamp 字段但在运行时填充。
     */
    private void registerBuiltinTemplates() {
        List<AuditFieldConfig> userActionFields = List.of(
                new AuditFieldConfig("userId", FieldType.STRING, MaskingRule.NONE, true, null),
                new AuditFieldConfig("userName", FieldType.STRING, MaskingRule.NONE, true, null),
                new AuditFieldConfig("action", FieldType.STRING, MaskingRule.NONE, true, null),
                new AuditFieldConfig("resource", FieldType.STRING, MaskingRule.NONE, false, null),
                new AuditFieldConfig("phone", FieldType.STRING, MaskingRule.PHONE, false, null),
                new AuditFieldConfig("email", FieldType.STRING, MaskingRule.EMAIL, false, null),
                new AuditFieldConfig("idCard", FieldType.STRING, MaskingRule.ID_CARD, false, null),
                new AuditFieldConfig("ipAddress", FieldType.STRING, MaskingRule.NONE, false, null),
                new AuditFieldConfig("userAgent", FieldType.STRING, MaskingRule.NONE, false, null),
                new AuditFieldConfig("result", FieldType.STRING, MaskingRule.NONE, false, "success")
        );

        AuditLogTemplate userActionTemplate = new AuditLogTemplate(
                "user_action",
                "1.0.0",
                "USER_OPERATION",
                userActionFields,
                50,
                3,
                8192
        );
        registerTemplate(userActionTemplate);

        List<AuditFieldConfig> loginFields = List.of(
                new AuditFieldConfig("userId", FieldType.STRING, MaskingRule.NONE, true, null),
                new AuditFieldConfig("loginTime", FieldType.TIMESTAMP_MILLIS, MaskingRule.NONE, false, null),
                new AuditFieldConfig("ipAddress", FieldType.STRING, MaskingRule.NONE, false, null),
                new AuditFieldConfig("deviceId", FieldType.STRING, MaskingRule.SHA256_HASH, false, null),
                new AuditFieldConfig("success", FieldType.BOOLEAN, MaskingRule.NONE, false, "true")
        );

        AuditLogTemplate loginTemplate = new AuditLogTemplate(
                "login_event",
                "1.0.0",
                "LOGIN",
                loginFields,
                30,
                2,
                4096
        );
        registerTemplate(loginTemplate);
    }
}
