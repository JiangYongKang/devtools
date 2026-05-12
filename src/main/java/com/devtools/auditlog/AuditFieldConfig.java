package com.devtools.auditlog;

public record AuditFieldConfig(
        String fieldName,
        FieldType fieldType,
        MaskingRule maskingRule,
        boolean required,
        String defaultValue
) {
}
