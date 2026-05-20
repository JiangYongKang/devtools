package com.devtools.asyncapi;

import java.util.HashMap;
import java.util.Map;

public class Binding {
    private final BindingType type;
    private final Map<String, Object> properties;
    private final boolean modeled;

    public Binding(BindingType type, Map<String, Object> properties) {
        this.type = type;
        this.properties = properties != null ? properties : new HashMap<>();
        this.modeled = type != BindingType.UNKNOWN;
    }

    public BindingType getType() {
        return type;
    }

    public Map<String, Object> getProperties() {
        return properties;
    }

    public boolean isModeled() {
        return modeled;
    }

    public String getQos() {
        if (type == BindingType.MQTT && properties.containsKey("qos")) {
            return properties.get("qos").toString();
        }
        return null;
    }

    public String getPartitionKey() {
        if (type == BindingType.KAFKA && properties.containsKey("key")) {
            return properties.get("key").toString();
        }
        return null;
    }
}
