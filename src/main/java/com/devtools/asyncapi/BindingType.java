package com.devtools.asyncapi;

public enum BindingType {
    MQTT,
    KAFKA,
    AMQP,
    UNKNOWN;

    public static BindingType fromString(String value) {
        if (value == null) return UNKNOWN;
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
