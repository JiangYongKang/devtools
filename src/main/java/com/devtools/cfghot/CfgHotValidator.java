package com.devtools.cfghot;

@FunctionalInterface
public interface CfgHotValidator {

    ValidationResult validate(CfgHotSnapshot snapshot);

    record ValidationResult(boolean valid, String errorCode, String errorMessage) {
        public static ValidationResult ok() {
            return new ValidationResult(true, null, null);
        }

        public static ValidationResult fail(String errorCode, String errorMessage) {
            return new ValidationResult(false, errorCode, errorMessage);
        }
    }
}
