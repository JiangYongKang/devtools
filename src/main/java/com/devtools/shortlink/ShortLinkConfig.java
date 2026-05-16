package com.devtools.shortlink;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class ShortLinkConfig {

    public static final String POLICY_VERSION = "1.0.0";
    public static final String ALPHABET_VERSION = "v1";
    public static final String RESERVED_WORDS_VERSION = "2024.01";

    public static final int MAX_SLUG_LENGTH = 16;
    public static final int MIN_SLUG_LENGTH = 6;

    public static final int DEFAULT_COLLISION_RETRY_UPPER_BOUND = 8;
    public static final double STATISTICAL_FAILURE_RATE_UPPER_BOUND = 1e-9;

    public static final int MAX_TARGET_URL_LENGTH = 2048;
    public static final int MAX_URL_FRAGMENT_LENGTH = 512;

    public static final int DEFAULT_TENANT_DAILY_QUOTA = 10000;

    public static final String ALPHABET_BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    public static final String ALPHABET_URLSAFE = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_";

    private static final Set<String> RESERVED_WORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "api", "admin", "login", "logout", "signup", "signin", "register",
            "reset", "forgot", "verify", "confirm", "update", "delete",
            "create", "edit", "manage", "control", "dashboard", "panel",
            "settings", "config", "profile", "account", "user", "users",
            "auth", "token", "oauth", "callback", "redirect", "health",
            "metrics", "stats", "ping", "debug", "test", "docs",
            "swagger", "openapi", "graphql", "websocket", "ws", "wss",
            "static", "assets", "images", "css", "js", "favicon",
            "robots", "sitemap", "index", "home", "about", "contact"
    )));

    private static final Set<String> BRAND_CONFLICTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "google", "apple", "microsoft", "amazon", "meta", "facebook",
            "twitter", "x", "youtube", "instagram", "linkedin", "github",
            "gitlab", "bitbucket", "docker", "kubernetes", "aws", "azure",
            "gcp", "oracle", "ibm", "salesforce", "sap", "shopify"
    )));

    private ShortLinkConfig() {
    }

    public static Set<String> getReservedWords() {
        return RESERVED_WORDS;
    }

    public static Set<String> getBrandConflicts() {
        return BRAND_CONFLICTS;
    }

    public static boolean isReservedWord(String slug) {
        if (slug == null) {
            return false;
        }
        String lower = slug.toLowerCase();
        return RESERVED_WORDS.contains(lower) || BRAND_CONFLICTS.contains(lower);
    }
}
