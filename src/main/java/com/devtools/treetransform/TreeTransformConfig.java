package com.devtools.treetransform;

public class TreeTransformConfig {

    public static final int MAX_DEPTH = 100;
    public static final int MAX_NODES = 10000;
    public static final String PATH_SEPARATOR = ".";
    public static final int ESCAPE_TABLE_VERSION = 1;
    public static final int MAX_METADATA_SIZE = 1024;

    public static final char ESCAPE_CHAR = '\\';
    public static final char SEPARATOR_CHAR = '.';
    public static final char ARRAY_START_CHAR = '[';
    public static final char ARRAY_END_CHAR = ']';

    public static int getMaxDepth() {
        return MAX_DEPTH;
    }

    public static int getMaxNodes() {
        return MAX_NODES;
    }

    public static String getPathSeparator() {
        return PATH_SEPARATOR;
    }

    public static int getEscapeTableVersion() {
        return ESCAPE_TABLE_VERSION;
    }

    public static int getMaxMetadataSize() {
        return MAX_METADATA_SIZE;
    }
}
