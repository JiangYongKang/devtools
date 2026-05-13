package com.devtools.streamexport;

import java.util.List;

public record StreamExportRequest(
        String charset,
        String lineSeparator,
        String delimiter,
        String quoteChar,
        Boolean includeHeader,
        Long flushIntervalRows,
        Long writeTimeoutMs,
        Integer maxColumns,
        Integer maxRowWidthBytes,
        List<String> columns
) {

    public static String DEFAULT_CHARSET = "UTF-8";
    public static String DEFAULT_LINE_SEPARATOR = "\n";
    public static String DEFAULT_DELIMITER = ",";
    public static String DEFAULT_QUOTE_CHAR = "\"";
    public static boolean DEFAULT_INCLUDE_HEADER = true;
    public static long DEFAULT_FLUSH_INTERVAL_ROWS = 1000L;
    public static long DEFAULT_WRITE_TIMEOUT_MS = 30000L;
    public static int DEFAULT_MAX_COLUMNS = 1000;
    public static int DEFAULT_MAX_ROW_WIDTH_BYTES = 8192;

    public static int MIN_COLUMNS = 1;
    public static int MAX_COLUMNS = 10000;
    public static int MIN_ROW_WIDTH = 128;
    public static int MAX_ROW_WIDTH = 1048576;
}
