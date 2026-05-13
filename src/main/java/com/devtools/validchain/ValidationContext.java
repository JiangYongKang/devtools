package com.devtools.validchain;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class ValidationContext {

    private final Map<String, Object> fieldValues;
    private final String locale;

    public ValidationContext(Map<String, Object> fieldValues, String locale) {
        if (fieldValues == null) {
            this.fieldValues = Collections.emptyMap();
        } else {
            this.fieldValues = Collections.unmodifiableMap(new HashMap<>(fieldValues));
        }
        this.locale = locale;
    }

    public Map<String, Object> getFieldValues() {
        return fieldValues;
    }

    public String getLocale() {
        return locale;
    }

    public Object getValue(String fieldName) {
        return fieldValues.get(fieldName);
    }
}
