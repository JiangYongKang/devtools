package com.devtools.csvimport;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 约束执行器。
 *
 * <p>反压与背压回调契约：本对象为无状态工具类，多线程安全。
 * <p>引用字符转义假设：单元格值已按 CSV 解码，不含额外转义。
 * <p>最坏情况单行长上界：单个约束校验复杂度为 O(n)，n 为单元格值长度。
 */
public class ConstraintExecutor {

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"
    );

    private static final Pattern INTEGER_PATTERN = Pattern.compile(
            "^-?\\d+$"
    );

    private static final Pattern POSITIVE_INTEGER_PATTERN = Pattern.compile(
            "^[1-9]\\d*$"
    );

    private static final Pattern DECIMAL_PATTERN = Pattern.compile(
            "^-?\\d+(\\.\\d+)?$"
    );

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter DATETIME_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private static final int CELL_VALUE_TRUNCATE_LENGTH = 100;

    /**
     * 执行单列约束校验。
     *
     * @param constraint 约束定义
     * @param cellValue 单元格值
     * @return 校验结果
     */
    public ConstraintExecutionResult execute(ColumnConstraint constraint, String cellValue) {
        if (constraint == null) {
            return ConstraintExecutionResult.success();
        }

        boolean passed = switch (constraint.type()) {
            case NOT_NULL -> cellValue != null;
            case NOT_BLANK -> cellValue != null && !cellValue.isBlank();
            case MAX_LENGTH -> cellValue == null || cellValue.length() <= constraint.maxLength();
            case MIN_LENGTH -> cellValue == null || cellValue.length() >= constraint.minLength();
            case REGEX -> matchesRegex(cellValue, constraint.pattern());
            case IN -> cellValue == null || constraint.allowedValues().contains(cellValue);
            case INTEGER -> cellValue == null || INTEGER_PATTERN.matcher(cellValue).matches();
            case POSITIVE_INTEGER -> cellValue == null || POSITIVE_INTEGER_PATTERN.matcher(cellValue).matches();
            case DECIMAL -> cellValue == null || DECIMAL_PATTERN.matcher(cellValue).matches();
            case DATE -> cellValue == null || isValidDate(cellValue);
            case DATETIME -> cellValue == null || isValidDateTime(cellValue);
            case EMAIL -> cellValue == null || EMAIL_PATTERN.matcher(cellValue).matches();
            case UUID -> cellValue == null || isValidUuid(cellValue);
        };

        if (passed) {
            return ConstraintExecutionResult.success();
        }

        String message = constraint.message();
        if (message == null) {
            message = buildDefaultMessage(constraint, cellValue);
        }

        return ConstraintExecutionResult.failed(
                constraint.type().name(),
                message,
                truncateCellValue(cellValue),
                constraint.params()
        );
    }

    private boolean matchesRegex(String cellValue, String pattern) {
        if (cellValue == null) {
            return true;
        }
        if (pattern == null) {
            return true;
        }
        try {
            return Pattern.compile(pattern).matcher(cellValue).matches();
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    private boolean isValidDate(String value) {
        try {
            LocalDate.parse(value, DATE_FORMATTER);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private boolean isValidDateTime(String value) {
        try {
            LocalDateTime.parse(value, DATETIME_FORMATTER);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private boolean isValidUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private String buildDefaultMessage(ColumnConstraint constraint, String cellValue) {
        return switch (constraint.type()) {
            case NOT_NULL -> "Value cannot be null";
            case NOT_BLANK -> "Value cannot be blank";
            case MAX_LENGTH -> "Value exceeds maximum length of " + constraint.maxLength();
            case MIN_LENGTH -> "Value is shorter than minimum length of " + constraint.minLength();
            case REGEX -> "Value does not match pattern";
            case IN -> "Value is not in allowed set";
            case INTEGER -> "Value is not a valid integer";
            case POSITIVE_INTEGER -> "Value is not a positive integer";
            case DECIMAL -> "Value is not a valid decimal";
            case DATE -> "Value is not a valid date (expected YYYY-MM-DD)";
            case DATETIME -> "Value is not a valid datetime (expected YYYY-MM-DDTHH:MM:SS)";
            case EMAIL -> "Value is not a valid email";
            case UUID -> "Value is not a valid UUID";
        };
    }

    private String truncateCellValue(String cellValue) {
        if (cellValue == null) {
            return null;
        }
        if (cellValue.length() <= CELL_VALUE_TRUNCATE_LENGTH) {
            return cellValue;
        }
        return cellValue.substring(0, CELL_VALUE_TRUNCATE_LENGTH) + "...";
    }

    /**
     * 约束执行结果。
     */
    public record ConstraintExecutionResult(
            boolean passed,
            String errorCode,
            String message,
            String truncatedCellValue,
            Map<String, String> params
    ) {
        public static ConstraintExecutionResult success() {
            return new ConstraintExecutionResult(true, null, null, null, null);
        }

        public static ConstraintExecutionResult failed(
                String errorCode,
                String message,
                String truncatedCellValue,
                Map<String, String> params
        ) {
            return new ConstraintExecutionResult(false, errorCode, message, truncatedCellValue, params);
        }
    }
}
