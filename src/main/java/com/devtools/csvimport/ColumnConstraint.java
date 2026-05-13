package com.devtools.csvimport;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * 单列约束定义。
 *
 * <p>反压与背压回调契约：本对象为不可变快照，在规则图校验后即视为只读，禁止下游修改。
 * <p>引用字符转义假设：pattern 字段按 Java 正则表达式语法处理，不含 CSV 转义语义。
 * <p>最坏情况单行长上界：单个对象占用约 256 字节以内。
 *
 * @param columnName 目标列名（映射后的逻辑列名）
 * @param type 约束类型
 * @param pattern 正则表达式模式（REGEX 类型时使用）
 * @param maxLength 最大长度（MAX_LENGTH 类型时使用）
 * @param minLength 最小长度（MIN_LENGTH 类型时使用）
 * @param allowedValues 允许值集合（IN 类型时使用）
 * @param message 自定义错误消息
 * @param params 消息参数
 */
public record ColumnConstraint(
        String columnName,
        ColumnConstraintType type,
        String pattern,
        Integer maxLength,
        Integer minLength,
        Set<String> allowedValues,
        String message,
        Map<String, String> params
) {
    public ColumnConstraint {
        if (columnName == null || columnName.isBlank()) {
            throw new CsvImportException("INVALID_CONSTRAINT", "columnName cannot be blank");
        }
        if (type == null) {
            throw new CsvImportException("INVALID_CONSTRAINT", "type cannot be null");
        }
        if (allowedValues == null) {
            allowedValues = Collections.emptySet();
        }
        if (params == null) {
            params = Collections.emptyMap();
        }
    }

    public static ColumnConstraint notNull(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.NOT_NULL, null, null, null, null, null, null);
    }

    public static ColumnConstraint notBlank(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.NOT_BLANK, null, null, null, null, null, null);
    }

    public static ColumnConstraint maxLength(String columnName, int maxLength) {
        return new ColumnConstraint(columnName, ColumnConstraintType.MAX_LENGTH, null, maxLength, null, null, null, null);
    }

    public static ColumnConstraint minLength(String columnName, int minLength) {
        return new ColumnConstraint(columnName, ColumnConstraintType.MIN_LENGTH, null, null, minLength, null, null, null);
    }

    public static ColumnConstraint regex(String columnName, String pattern) {
        return new ColumnConstraint(columnName, ColumnConstraintType.REGEX, pattern, null, null, null, null, null);
    }

    public static ColumnConstraint in(String columnName, Set<String> allowedValues) {
        return new ColumnConstraint(columnName, ColumnConstraintType.IN, null, null, null, allowedValues, null, null);
    }

    public static ColumnConstraint integer(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.INTEGER, null, null, null, null, null, null);
    }

    public static ColumnConstraint positiveInteger(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.POSITIVE_INTEGER, null, null, null, null, null, null);
    }

    public static ColumnConstraint decimal(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.DECIMAL, null, null, null, null, null, null);
    }

    public static ColumnConstraint date(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.DATE, null, null, null, null, null, null);
    }

    public static ColumnConstraint datetime(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.DATETIME, null, null, null, null, null, null);
    }

    public static ColumnConstraint email(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.EMAIL, null, null, null, null, null, null);
    }

    public static ColumnConstraint uuid(String columnName) {
        return new ColumnConstraint(columnName, ColumnConstraintType.UUID, null, null, null, null, null, null);
    }
}
