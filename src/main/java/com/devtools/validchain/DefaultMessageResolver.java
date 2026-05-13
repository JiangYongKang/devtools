package com.devtools.validchain;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DefaultMessageResolver implements MessageResolver {

    private final Map<String, Map<String, String>> messageBundles = new ConcurrentHashMap<>();

    public DefaultMessageResolver() {
        loadDefaultBundles();
    }

    public void registerBundle(String locale, Map<String, String> messages) {
        if (locale == null || messages == null) {
            return;
        }
        messageBundles.put(locale, new ConcurrentHashMap<>(messages));
    }

    private void loadDefaultBundles() {
        Map<String, String> zhCN = new HashMap<>();
        zhCN.put("validchain.not_null", "字段不能为空");
        zhCN.put("validchain.not_blank", "字段不能为空白");
        zhCN.put("validchain.min_length", "字段长度不能少于 {min} 个字符");
        zhCN.put("validchain.max_length", "字段长度不能超过 {max} 个字符");
        zhCN.put("validchain.email_format", "邮箱格式不正确");
        zhCN.put("validchain.password_strength", "密码强度不足：需要大小写字母、数字和特殊字符");
        zhCN.put("validchain.password_match", "两次输入的密码不一致");
        zhCN.put("validchain.age_range", "年龄必须在 {min} 到 {max} 之间");
        zhCN.put("validchain.positive_number", "必须是正数");
        zhCN.put("validchain.integer_format", "必须是整数");
        zhCN.put("validchain.start_before_end", "{startField} 必须早于 {endField}");
        zhCN.put("validchain.field_dependency", "当 {conditionField} 存在时，{requiredField} 也必须存在");
        registerBundle("zh-CN", zhCN);

        Map<String, String> enUS = new HashMap<>();
        enUS.put("validchain.not_null", "Field cannot be null");
        enUS.put("validchain.not_blank", "Field cannot be blank");
        enUS.put("validchain.min_length", "Field length must be at least {min} characters");
        enUS.put("validchain.max_length", "Field length must not exceed {max} characters");
        enUS.put("validchain.email_format", "Invalid email format");
        enUS.put("validchain.password_strength", "Password too weak: requires upper, lower, digit, and special char");
        enUS.put("validchain.password_match", "Passwords do not match");
        enUS.put("validchain.age_range", "Age must be between {min} and {max}");
        enUS.put("validchain.positive_number", "Must be a positive number");
        enUS.put("validchain.integer_format", "Must be an integer");
        enUS.put("validchain.start_before_end", "{startField} must be before {endField}");
        enUS.put("validchain.field_dependency", "When {conditionField} is present, {requiredField} must also be present");
        registerBundle("en-US", enUS);
    }

    @Override
    public String resolve(String messageKey, String locale, Map<String, String> params) {
        String effectiveLocale = (locale != null) ? locale : "zh-CN";
        Map<String, String> bundle = messageBundles.get(effectiveLocale);
        if (bundle == null) {
            bundle = messageBundles.get("zh-CN");
        }
        if (bundle == null) {
            return messageKey;
        }

        String template = bundle.get(messageKey);
        if (template == null) {
            return messageKey;
        }

        if (params != null) {
            for (Map.Entry<String, String> entry : params.entrySet()) {
                template = template.replace("{" + entry.getKey() + "}", entry.getValue());
            }
        }

        return template;
    }
}
