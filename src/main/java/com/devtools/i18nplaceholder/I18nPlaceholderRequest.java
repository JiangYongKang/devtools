package com.devtools.i18nplaceholder;

import java.util.List;
import java.util.Map;

public record I18nPlaceholderRequest(
        String locale,
        List<String> keys,
        Map<String, Map<String, Object>> arguments,
        I18nPlaceholderSnapshot resourceSnapshot,
        String resourceVersion
) {
    public static final int DEFAULT_MAX_BATCH_KEYS = 100;
    public static final int DEFAULT_MAX_MESSAGE_LENGTH = 10000;
    public static final int DEFAULT_MAX_NESTING_DEPTH = 10;

    public String localeOrDefault() {
        return locale != null ? locale : "";
    }

    public List<String> keysOrDefault() {
        return keys != null ? keys : List.of();
    }

    public Map<String, Map<String, Object>> argumentsOrDefault() {
        return arguments != null ? arguments : Map.of();
    }
}
