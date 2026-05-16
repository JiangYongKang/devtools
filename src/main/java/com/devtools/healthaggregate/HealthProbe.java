package com.devtools.healthaggregate;

public interface HealthProbe {
    int MAX_ERROR_LENGTH = 200;
    String SECRET_MASK = "***";

    HealthCheckItemResult probe(HealthCheckItem item);

    default String maskSensitive(String input) {
        if (input == null) {
            return null;
        }
        String lower = input.toLowerCase();
        if (lower.contains("password") || lower.contains("secret") ||
            lower.contains("token") || lower.contains("key") ||
            lower.contains("credential")) {
            return SECRET_MASK;
        }
        return input;
    }

    default String truncateError(String error) {
        if (error == null) {
            return null;
        }
        if (error.length() <= MAX_ERROR_LENGTH) {
            return error;
        }
        return error.substring(0, MAX_ERROR_LENGTH) + "...";
    }
}
