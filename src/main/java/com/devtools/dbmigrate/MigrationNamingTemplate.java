package com.devtools.dbmigrate;

import java.util.List;

public record MigrationNamingTemplate(
        int maxPathDepth,
        int maxBatchSize,
        List<String> allowedExtensions
) {

    public MigrationNamingTemplate {
        if (maxPathDepth < 0) {
            throw new DbMigrateException("INVALID_TEMPLATE", "maxPathDepth 不能为负数");
        }
        if (maxBatchSize < 1) {
            throw new DbMigrateException("INVALID_TEMPLATE", "maxBatchSize 必须大于 0");
        }
        if (allowedExtensions == null || allowedExtensions.isEmpty()) {
            throw new DbMigrateException("INVALID_TEMPLATE", "allowedExtensions 不能为空");
        }
    }
}
