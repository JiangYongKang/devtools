package com.devtools.i18nplaceholder;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class I18nPlaceholderSnapshot {

    private final Map<String, Map<String, String>> localeResources;
    private final Map<String, String> keyVersions;
    private final String version;
    private final boolean frozen;

    public I18nPlaceholderSnapshot() {
        this.localeResources = new HashMap<>();
        this.keyVersions = new HashMap<>();
        this.version = "1.0.0";
        this.frozen = false;
    }

    public I18nPlaceholderSnapshot(Map<String, Map<String, String>> localeResources,
                                    Map<String, String> keyVersions,
                                    String version) {
        this.localeResources = new HashMap<>(localeResources);
        this.keyVersions = keyVersions != null ? new HashMap<>(keyVersions) : new HashMap<>();
        this.version = version != null ? version : "1.0.0";
        this.frozen = true;
    }

    public void addMessage(String locale, String key, String template) {
        if (frozen) {
            throw new IllegalStateException("Snapshot is frozen and cannot be modified");
        }
        localeResources
                .computeIfAbsent(locale, k -> new HashMap<>())
                .put(key, template);
    }

    public void addKeyVersion(String key, String version) {
        if (frozen) {
            throw new IllegalStateException("Snapshot is frozen and cannot be modified");
        }
        keyVersions.put(key, version);
    }

    public Map<String, String> getLocaleMessages(String locale) {
        Map<String, String> messages = localeResources.get(locale);
        return messages != null ? Collections.unmodifiableMap(messages) : Collections.emptyMap();
    }

    public String getMessage(String locale, String key) {
        Map<String, String> messages = localeResources.get(locale);
        if (messages != null) {
            return messages.get(key);
        }
        return null;
    }

    public String getKeyVersion(String key) {
        return keyVersions.get(key);
    }

    public String getVersion() {
        return version;
    }

    public boolean isFrozen() {
        return frozen;
    }

    public I18nPlaceholderSnapshot freeze() {
        return new I18nPlaceholderSnapshot(localeResources, keyVersions, version);
    }
}
