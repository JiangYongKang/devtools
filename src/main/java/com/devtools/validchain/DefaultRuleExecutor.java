package com.devtools.validchain;

import java.util.Map;
import java.util.regex.Pattern;

public class DefaultRuleExecutor implements RuleExecutor {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$");

    private static final Pattern UPPER_CASE = Pattern.compile("[A-Z]");
    private static final Pattern LOWER_CASE = Pattern.compile("[a-z]");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");
    private static final Pattern SPECIAL = Pattern.compile("[!@#$%^&*(),.?\":{}|<>]");

    @Override
    public boolean supports(RuleDefinition rule) {
        return true;
    }

    @Override
    public boolean execute(RuleDefinition rule, ValidationContext context) {
        String errorCode = rule.errorCode();
        if (errorCode == null) {
            return true;
        }

        return switch (errorCode) {
            case "FIELD_NOT_NULL" -> checkNotNull(rule, context);
            case "FIELD_NOT_BLANK" -> checkNotBlank(rule, context);
            case "FIELD_MIN_LENGTH" -> checkMinLength(rule, context);
            case "FIELD_MAX_LENGTH" -> checkMaxLength(rule, context);
            case "FIELD_EMAIL" -> checkEmail(rule, context);
            case "FIELD_PASSWORD_STRENGTH" -> checkPasswordStrength(rule, context);
            case "FIELD_POSITIVE" -> checkPositive(rule, context);
            case "FIELD_INTEGER" -> checkInteger(rule, context);
            case "CROSS_PASSWORD_MATCH" -> checkPasswordMatch(rule, context);
            case "CROSS_START_BEFORE_END" -> checkStartBeforeEnd(rule, context);
            case "CROSS_FIELD_DEPENDENCY" -> checkFieldDependency(rule, context);
            default -> true;
        };
    }

    private boolean checkNotNull(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        return value != null;
    }

    private boolean checkNotBlank(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return false;
        }
        if (value instanceof String s) {
            return !s.isBlank();
        }
        return true;
    }

    private boolean checkMinLength(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (!(value instanceof String s)) {
            return true;
        }
        Map<String, String> params = rule.messageParams();
        String minStr = params.get("min");
        if (minStr == null) {
            return true;
        }
        try {
            int min = Integer.parseInt(minStr);
            return s.length() >= min;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    private boolean checkMaxLength(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (!(value instanceof String s)) {
            return true;
        }
        Map<String, String> params = rule.messageParams();
        String maxStr = params.get("max");
        if (maxStr == null) {
            return true;
        }
        try {
            int max = Integer.parseInt(maxStr);
            return s.length() <= max;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    private boolean checkEmail(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (!(value instanceof String s)) {
            return false;
        }
        if (s.isBlank()) {
            return true;
        }
        return EMAIL_PATTERN.matcher(s).matches();
    }

    private boolean checkPasswordStrength(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (!(value instanceof String s)) {
            return false;
        }
        if (s.isBlank()) {
            return true;
        }
        return UPPER_CASE.matcher(s).find()
                && LOWER_CASE.matcher(s).find()
                && DIGIT.matcher(s).find()
                && SPECIAL.matcher(s).find();
    }

    private boolean checkPositive(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (value instanceof Number n) {
            return n.doubleValue() > 0;
        }
        if (value instanceof String s) {
            try {
                return Double.parseDouble(s) > 0;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    private boolean checkInteger(RuleDefinition rule, ValidationContext context) {
        Object value = context.getValue(rule.targetField());
        if (value == null) {
            return true;
        }
        if (value instanceof Integer || value instanceof Long) {
            return true;
        }
        if (value instanceof String s) {
            if (s.isBlank()) {
                return true;
            }
            try {
                Long.parseLong(s);
                return true;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        return false;
    }

    private boolean checkPasswordMatch(RuleDefinition rule, ValidationContext context) {
        if (rule.dependentFields() == null || rule.dependentFields().size() < 1) {
            return true;
        }
        Object password = context.getValue(rule.targetField());
        Object confirmPassword = context.getValue(rule.dependentFields().get(0));
        if (password == null && confirmPassword == null) {
            return true;
        }
        if (password == null || confirmPassword == null) {
            return false;
        }
        return password.equals(confirmPassword);
    }

    private boolean checkStartBeforeEnd(RuleDefinition rule, ValidationContext context) {
        if (rule.dependentFields() == null || rule.dependentFields().size() < 1) {
            return true;
        }
        Object start = context.getValue(rule.targetField());
        Object end = context.getValue(rule.dependentFields().get(0));
        if (start == null || end == null) {
            return true;
        }
        if (start instanceof Comparable s && end instanceof Comparable e) {
            try {
                return s.compareTo(e) < 0;
            } catch (Exception ex) {
                return true;
            }
        }
        return true;
    }

    private boolean checkFieldDependency(RuleDefinition rule, ValidationContext context) {
        if (rule.dependentFields() == null || rule.dependentFields().size() < 2) {
            return true;
        }
        String conditionField = rule.dependentFields().get(0);
        String requiredField = rule.dependentFields().get(1);
        Object conditionValue = context.getValue(conditionField);
        if (conditionValue == null || isEmpty(conditionValue)) {
            return true;
        }
        Object requiredValue = context.getValue(requiredField);
        return requiredValue != null && !isEmpty(requiredValue);
    }

    private boolean isEmpty(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String s) {
            return s.isBlank();
        }
        return false;
    }
}
