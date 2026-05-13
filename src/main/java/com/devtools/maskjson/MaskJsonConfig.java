package com.devtools.maskjson;

import java.util.List;

public record MaskJsonConfig(
        List<MaskRule> rules,
        List<String> whitelistPaths,
        Integer maxTreeDepth,
        Integer maxNodeCount,
        Integer maxInputBytes,
        Integer maxKeepLength,
        String defaultHashSalt,
        String defaultMaskChar
) {
    private static final int DEFAULT_MAX_TREE_DEPTH = 20;
    private static final int DEFAULT_MAX_NODE_COUNT = 10000;
    private static final int DEFAULT_MAX_INPUT_BYTES = 1024 * 1024;
    private static final int DEFAULT_MAX_KEEP_LENGTH = 16;
    private static final String DEFAULT_MASK_CHAR = "*";

    public MaskJsonConfig {
        if (rules == null) {
            rules = List.of();
        }
        if (whitelistPaths == null) {
            whitelistPaths = List.of();
        }
        if (maxTreeDepth == null || maxTreeDepth <= 0) {
            maxTreeDepth = DEFAULT_MAX_TREE_DEPTH;
        }
        if (maxNodeCount == null || maxNodeCount <= 0) {
            maxNodeCount = DEFAULT_MAX_NODE_COUNT;
        }
        if (maxInputBytes == null || maxInputBytes <= 0) {
            maxInputBytes = DEFAULT_MAX_INPUT_BYTES;
        }
        if (maxKeepLength == null || maxKeepLength < 0) {
            maxKeepLength = DEFAULT_MAX_KEEP_LENGTH;
        }
        if (defaultMaskChar == null || defaultMaskChar.isEmpty()) {
            defaultMaskChar = DEFAULT_MASK_CHAR;
        }
    }

    public static MaskJsonConfig defaults() {
        return new MaskJsonConfig(List.of(), List.of(), null, null, null, null, null, null);
    }

    public static int getDefaultMaxTreeDepth() {
        return DEFAULT_MAX_TREE_DEPTH;
    }

    public static int getDefaultMaxNodeCount() {
        return DEFAULT_MAX_NODE_COUNT;
    }

    public static int getDefaultMaxInputBytes() {
        return DEFAULT_MAX_INPUT_BYTES;
    }

    public static int getDefaultMaxKeepLength() {
        return DEFAULT_MAX_KEEP_LENGTH;
    }
}
