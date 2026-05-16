package com.devtools.i18nplaceholder;

public final class I18nPlaceholderPolicy {

    public static final String POLICY_VERSION = "1.0.0";
    public static final String SYNTAX_VERSION = "i18nph-v1";

    public static final int DEFAULT_MAX_BATCH_KEYS = 100;
    public static final int DEFAULT_MAX_MESSAGE_LENGTH = 10000;
    public static final int DEFAULT_MAX_NESTING_DEPTH = 10;
    public static final int DEFAULT_MISSING_KEYS_REPORT_LIMIT = 1000;

    public static final String ROOT_LOCALE = "";

    public static final String SELECTOR_PLURAL = "plural";
    public static final String SELECTOR_GENDER = "gender";

    public static final String PLURAL_KEY_OTHER = "other";
    public static final String PLURAL_KEY_ONE = "one";
    public static final String PLURAL_KEY_ZERO = "zero";
    public static final String PLURAL_KEY_TWO = "two";
    public static final String PLURAL_KEY_FEW = "few";
    public static final String PLURAL_KEY_MANY = "many";

    public static final String GENDER_KEY_MALE = "male";
    public static final String GENDER_KEY_FEMALE = "female";
    public static final String GENDER_KEY_OTHER = "other";
    public static final String GENDER_KEY_NEUTRAL = "neutral";

    public static final String ERROR_CODE_INVALID_PARAMETER = "INVALID_PARAMETER";
    public static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    public static final String ERROR_CODE_SYNTAX_ERROR = "SYNTAX_ERROR";
    public static final String ERROR_CODE_MISSING_KEY = "MISSING_KEY";
    public static final String ERROR_CODE_EXTRA_ARGUMENT = "EXTRA_ARGUMENT";
    public static final String ERROR_CODE_MISSING_ARGUMENT = "MISSING_ARGUMENT";
    public static final String ERROR_CODE_CIRCULAR_REFERENCE = "CIRCULAR_REFERENCE";
    public static final String ERROR_CODE_NESTING_TOO_DEEP = "NESTING_TOO_DEEP";
    public static final String ERROR_CODE_MESSAGE_TOO_LONG = "MESSAGE_TOO_LONG";
    public static final String ERROR_CODE_VERSION_CONFLICT = "VERSION_CONFLICT";
    public static final String ERROR_CODE_EMPTY_LOCALE_WARNING = "EMPTY_LOCALE_WARNING";

    private final int maxBatchKeys;
    private final int maxMessageLength;
    private final int maxNestingDepth;
    private final int missingKeysReportLimit;

    public I18nPlaceholderPolicy() {
        this.maxBatchKeys = DEFAULT_MAX_BATCH_KEYS;
        this.maxMessageLength = DEFAULT_MAX_MESSAGE_LENGTH;
        this.maxNestingDepth = DEFAULT_MAX_NESTING_DEPTH;
        this.missingKeysReportLimit = DEFAULT_MISSING_KEYS_REPORT_LIMIT;
    }

    public I18nPlaceholderPolicy(int maxBatchKeys, int maxMessageLength, int maxNestingDepth, int missingKeysReportLimit) {
        this.maxBatchKeys = maxBatchKeys;
        this.maxMessageLength = maxMessageLength;
        this.maxNestingDepth = maxNestingDepth;
        this.missingKeysReportLimit = missingKeysReportLimit;
    }

    public int getMaxBatchKeys() {
        return maxBatchKeys;
    }

    public int getMaxMessageLength() {
        return maxMessageLength;
    }

    public int getMaxNestingDepth() {
        return maxNestingDepth;
    }

    public int getMissingKeysReportLimit() {
        return missingKeysReportLimit;
    }
}
