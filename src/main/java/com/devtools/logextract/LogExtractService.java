package com.devtools.logextract;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class LogExtractService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_LINE_TOO_LONG = "LINE_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_INVALID_TIMEZONE = "INVALID_TIMEZONE";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_TIMESTAMP_PARSE_FAILED = "TIMESTAMP_PARSE_FAILED";

    private static final int MAX_LINE_LENGTH = 8192;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_BATCH_LENGTH_PRODUCT = 10000;
    private static final String DEFAULT_TIMEZONE = "UTC";

    private static final Map<String, LogLevel> LEVEL_ALIASES = new HashMap<>();
    static {
        LEVEL_ALIASES.put("TRACE", LogLevel.TRACE);
        LEVEL_ALIASES.put("trace", LogLevel.TRACE);
        LEVEL_ALIASES.put("DEBUG", LogLevel.DEBUG);
        LEVEL_ALIASES.put("debug", LogLevel.DEBUG);
        LEVEL_ALIASES.put("DBG", LogLevel.DEBUG);
        LEVEL_ALIASES.put("dbg", LogLevel.DEBUG);
        LEVEL_ALIASES.put("INFO", LogLevel.INFO);
        LEVEL_ALIASES.put("info", LogLevel.INFO);
        LEVEL_ALIASES.put("INF", LogLevel.INFO);
        LEVEL_ALIASES.put("inf", LogLevel.INFO);
        LEVEL_ALIASES.put("NOTICE", LogLevel.INFO);
        LEVEL_ALIASES.put("notice", LogLevel.INFO);
        LEVEL_ALIASES.put("WARN", LogLevel.WARN);
        LEVEL_ALIASES.put("warn", LogLevel.WARN);
        LEVEL_ALIASES.put("WARNING", LogLevel.WARN);
        LEVEL_ALIASES.put("warning", LogLevel.WARN);
        LEVEL_ALIASES.put("WRN", LogLevel.WARN);
        LEVEL_ALIASES.put("wrn", LogLevel.WARN);
        LEVEL_ALIASES.put("ERROR", LogLevel.ERROR);
        LEVEL_ALIASES.put("error", LogLevel.ERROR);
        LEVEL_ALIASES.put("ERR", LogLevel.ERROR);
        LEVEL_ALIASES.put("err", LogLevel.ERROR);
        LEVEL_ALIASES.put("SEVERE", LogLevel.ERROR);
        LEVEL_ALIASES.put("severe", LogLevel.ERROR);
        LEVEL_ALIASES.put("FATAL", LogLevel.FATAL);
        LEVEL_ALIASES.put("fatal", LogLevel.FATAL);
        LEVEL_ALIASES.put("CRITICAL", LogLevel.FATAL);
        LEVEL_ALIASES.put("critical", LogLevel.FATAL);
        LEVEL_ALIASES.put("CRIT", LogLevel.FATAL);
        LEVEL_ALIASES.put("crit", LogLevel.FATAL);
    }

    private static final Pattern LOG4J_PATTERN = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}(?:[,.]\\d{1,9})?)\\s+" +
            "(TRACE|DEBUG|INFO|WARN|WARNING|ERROR|FATAL|NOTICE|INF|ERR|WRN|DBG|CRITICAL|SEVERE|" +
            "trace|debug|info|warn|warning|error|fatal|notice|inf|err|wrn|dbg|critical|severe)" +
            "\\s+\\[([^\\]]+)\\]\\s+([^\\s]+)\\s+-\\s+(.*)$"
    );

    private static final Pattern LOGBACK_PATTERN = Pattern.compile(
            "^(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}(?:[,.]\\d{1,9})?)\\s+" +
            "(TRACE|DEBUG|INFO|WARN|ERROR|FATAL|trace|debug|info|warn|error|fatal)" +
            "\\s+\\d+\\s+---\\s+\\[([^\\]]+)\\]\\s+([^\\s]+)\\s*:\\s+(.*)$"
    );

    private static final Pattern JSON_LEVEL_PATTERN = Pattern.compile(
            "\"(?:level|log_level|severity)\"\\s*:\\s*\"([^\"]+)\""
    );
    private static final Pattern JSON_TIMESTAMP_PATTERN = Pattern.compile(
            "\"(?:timestamp|time|@timestamp)\"\\s*:\\s*\"([^\"]+)\""
    );
    private static final Pattern ZAP_TS_NUMERIC_PATTERN = Pattern.compile(
            "\"(?:ts|T)\"\\s*:\\s*(\\d+\\.?\\d*)"
    );
    private static final Pattern ZAP_SHORT_LEVEL_PATTERN = Pattern.compile(
            "\"L\"\\s*:\\s*\"?([^\"},\\s]+)"
    );
    private static final Pattern JSON_MESSAGE_PATTERN = Pattern.compile(
            "\"(?:message|msg|log_message)\"\\s*:\\s*\"([^\"]*)\""
    );
    private static final Pattern JSON_LOGGER_PATTERN = Pattern.compile(
            "\"(?:logger|logger_name|module)\"\\s*:\\s*\"([^\"]*)\""
    );
    private static final Pattern JSON_THREAD_PATTERN = Pattern.compile(
            "\"(?:thread|thread_name)\"\\s*:\\s*\"([^\"]*)\""
    );

    private static final Pattern NGINX_PATTERN = Pattern.compile(
            "^(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\\s+-\\s+-\\s+" +
            "\\[([^\\]]+)\\]\\s+\"([^\"]*)\"\\s+(\\d{3})\\s+(\\d+)"
    );

    private static final Pattern ZAP_JSON_LEVEL_PATTERN = Pattern.compile(
            "\"(?:level|L)\"\\s*:\\s*\"?([^\"},\\s]+)"
    );
    private static final Pattern ZAP_JSON_TIMESTAMP_PATTERN = Pattern.compile(
            "\"(?:ts|T)\"\\s*:\\s*(?:\"([^\"]+)\"|(\\d+\\.?\\d*))"
    );
    private static final Pattern ZAP_JSON_MESSAGE_PATTERN = Pattern.compile(
            "\"(?:msg|M)\"\\s*:\\s*\"([^\"]*)\""
    );
    private static final Pattern ZAP_JSON_LOGGER_PATTERN = Pattern.compile(
            "\"(?:logger|N)\"\\s*:\\s*\"([^\"]*)\""
    );

    private static final DateTimeFormatter[] TIMESTAMP_FORMATTERS = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss,SSS", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSSSSS", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH),
            DateTimeFormatter.ISO_INSTANT,
            DateTimeFormatter.ISO_OFFSET_DATE_TIME,
            DateTimeFormatter.ISO_LOCAL_DATE_TIME,
    };

    private static final Pattern[] FORMAT_DETECTION_ORDER = {
            JSON_TIMESTAMP_PATTERN,
            LOG4J_PATTERN,
            LOGBACK_PATTERN,
            NGINX_PATTERN,
    };

    /**
     * 抽取单条日志行的级别与时间字段。
     * 格式探测顺序：JSON -> Log4j -> Logback -> Nginx，任一匹配即停止。
     * 失败回退策略：时间戳解析失败时保留原始字符串，级别无法识别时标记 UNKNOWN。
     * 最坏情况复杂度：O(n) 其中 n 为单行长度，格式探测按固定顺序短路。
     * 线程安全：无状态服务，所有正则预编译，可安全并发调用。
     * 时区契约：默认 UTC，夏令时由 Java Time API 自动处理，亚秒精度保留至纳秒级。
     *
     * @param request 包含日志行和可选参数的请求对象
     * @return 结构化抽取结果，包含匹配状态与解析字段
     * @throws LogExtractException 当输入无效或参数非法时抛出
     */
    public LogExtractResult extract(LogExtractRequest request) {
        validateRequest(request);
        String logLine = request.logLine();
        int lineLength = logLine.length();

        if (logLine.isEmpty()) {
            return LogExtractResult.noMatch(lineLength);
        }

        if (logLine.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_LINE_LENGTH) {
            throw new LogExtractException(
                    ERROR_CODE_LINE_TOO_LONG,
                    "Line length (" + logLine.getBytes(java.nio.charset.StandardCharsets.UTF_8).length +
                    " bytes) exceeds limit (" + MAX_LINE_LENGTH + " bytes)"
            );
        }

        ZoneId zoneId = parseTimezone(request.timezoneOrDefault());
        LogFormat targetFormat = request.formatOrDefault();

        if (targetFormat == LogFormat.AUTO) {
            return tryExtractAllFormats(logLine, zoneId, lineLength);
        } else {
            return tryExtractSpecificFormat(logLine, targetFormat, zoneId, lineLength);
        }
    }

    /**
     * 批量抽取多行日志的级别与时间字段。
     * 格式探测顺序：逐项按 AUTO 探测顺序执行。
     * 部分成功聚合规则：failFast=false 时继续处理所有行；failFast=true 时首错即停，剩余标记 NOT_PROCESSED。
     * 最坏情况复杂度：O(N*n) 其中 N 为批次数，n 为单行平均长度，线性可扩展。
     * 线程安全：无状态服务，批量处理串行执行，每项独立；若需并行需调用方保证日志行无相互引用。
     *
     * @param request 包含日志行列表和批量策略的请求对象
     * @return 批量抽取结果，保持输入顺序
     * @throws LogExtractException 当批量参数无效时抛出
     */
    public LogExtractBatchResult batchExtract(LogExtractBatchRequest request) {
        validateBatchRequest(request);

        List<String> logLines = request.logLines();
        int batchSize = logLines.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new LogExtractException(
                    ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")"
            );
        }

        int totalLength = 0;
        for (String line : logLines) {
            if (line != null) {
                totalLength += line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            }
        }

        if (totalLength > MAX_BATCH_LENGTH_PRODUCT) {
            throw new LogExtractException(
                    ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total input length (" + totalLength + " bytes) exceeds limit (" + MAX_BATCH_LENGTH_PRODUCT + " bytes)"
            );
        }

        ZoneId zoneId = parseTimezone(request.timezoneOrDefault());
        LogFormat targetFormat = request.formatOrDefault();
        boolean failFast = request.failFastOrDefault();

        List<LogExtractBatchResult.BatchResultItem> items = new ArrayList<>(batchSize);
        int successCount = 0;
        int noMatchCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            String line = logLines.get(i);
            try {
                if (line == null) {
                    throw new LogExtractException(ERROR_CODE_NULL_INPUT, "Log line cannot be null");
                }
                int lineLen = line.length();
                LogExtractResult result;

                if (line.isEmpty()) {
                    result = LogExtractResult.noMatch(lineLen);
                } else if (line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_LINE_LENGTH) {
                    throw new LogExtractException(
                            ERROR_CODE_LINE_TOO_LONG,
                            "Line " + i + " exceeds length limit"
                    );
                } else if (targetFormat == LogFormat.AUTO) {
                    result = tryExtractAllFormats(line, zoneId, lineLen);
                } else {
                    result = tryExtractSpecificFormat(line, targetFormat, zoneId, lineLen);
                }

                if (result.matched()) {
                    successCount++;
                } else if ("NO_MATCH".equals(result.errorCode())) {
                    noMatchCount++;
                } else {
                    failureCount++;
                }
                items.add(new LogExtractBatchResult.BatchResultItem(
                        i, result.matched(), result, null, null
                ));
            } catch (LogExtractException e) {
                failureCount++;
                items.add(new LogExtractBatchResult.BatchResultItem(
                        i, false, null, e.getErrorCode(), e.getMessage()
                ));
                if (failFast) {
                    for (int j = i + 1; j < batchSize; j++) {
                        failureCount++;
                        items.add(new LogExtractBatchResult.BatchResultItem(
                                j, false, null, "NOT_PROCESSED",
                                "Not processed due to failFast"
                        ));
                    }
                    break;
                }
            }
        }

        return new LogExtractBatchResult(
                successCount == batchSize,
                batchSize,
                successCount,
                noMatchCount,
                failureCount,
                items
        );
    }

    private void validateRequest(LogExtractRequest request) {
        if (request == null) {
            throw new LogExtractException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.logLine() == null) {
            throw new LogExtractException(ERROR_CODE_NULL_INPUT, "Log line cannot be null");
        }
    }

    private void validateBatchRequest(LogExtractBatchRequest request) {
        if (request == null || request.logLines() == null) {
            throw new LogExtractException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }
    }

    private ZoneId parseTimezone(String timezone) {
        try {
            return ZoneId.of(timezone);
        } catch (Exception e) {
            throw new LogExtractException(
                    ERROR_CODE_INVALID_TIMEZONE,
                    "Invalid timezone: " + timezone
            );
        }
    }

    private LogExtractResult tryExtractAllFormats(String logLine, ZoneId zoneId, int lineLength) {
        boolean hasZapNumericTs = ZAP_TS_NUMERIC_PATTERN.matcher(logLine).find();
        boolean hasZapShortLevel = ZAP_SHORT_LEVEL_PATTERN.matcher(logLine).find();
        boolean hasJsonTimestamp = JSON_TIMESTAMP_PATTERN.matcher(logLine).find();
        boolean hasJsonLevel = JSON_LEVEL_PATTERN.matcher(logLine).find();

        if (hasZapNumericTs || hasZapShortLevel) {
            LogExtractResult zapResult = tryExtractZapJson(logLine, zoneId, lineLength);
            if (zapResult.matched()) {
                return zapResult;
            }
        }

        if (hasJsonTimestamp || hasJsonLevel) {
            LogExtractResult jsonResult = tryExtractJson(logLine, zoneId, lineLength);
            if (jsonResult.matched()) {
                return jsonResult;
            }
        }

        Matcher log4jMatcher = LOG4J_PATTERN.matcher(logLine);
        if (log4jMatcher.matches()) {
            return extractFromLog4j(log4jMatcher, zoneId, lineLength);
        }

        Matcher logbackMatcher = LOGBACK_PATTERN.matcher(logLine);
        if (logbackMatcher.matches()) {
            return extractFromLogback(logbackMatcher, zoneId, lineLength);
        }

        Matcher nginxMatcher = NGINX_PATTERN.matcher(logLine);
        if (nginxMatcher.find()) {
            return extractFromNginx(nginxMatcher, zoneId, lineLength);
        }

        return LogExtractResult.noMatch(lineLength);
    }

    private LogExtractResult tryExtractSpecificFormat(
            String logLine,
            LogFormat format,
            ZoneId zoneId,
            int lineLength
    ) {
        switch (format) {
            case LOG4J:
                Matcher log4jMatcher = LOG4J_PATTERN.matcher(logLine);
                if (log4jMatcher.matches()) {
                    return extractFromLog4j(log4jMatcher, zoneId, lineLength);
                }
                return LogExtractResult.noMatch(lineLength);

            case LOGBACK:
                Matcher logbackMatcher = LOGBACK_PATTERN.matcher(logLine);
                if (logbackMatcher.matches()) {
                    return extractFromLogback(logbackMatcher, zoneId, lineLength);
                }
                return LogExtractResult.noMatch(lineLength);

            case JSON:
                return tryExtractJson(logLine, zoneId, lineLength);

            case NGINX:
                Matcher nginxMatcher = NGINX_PATTERN.matcher(logLine);
                if (nginxMatcher.find()) {
                    return extractFromNginx(nginxMatcher, zoneId, lineLength);
                }
                return LogExtractResult.noMatch(lineLength);

            case GOLANG_ZAP:
                return tryExtractZapJson(logLine, zoneId, lineLength);

            case AUTO:
            default:
                return tryExtractAllFormats(logLine, zoneId, lineLength);
        }
    }

    private LogExtractResult extractFromLog4j(Matcher matcher, ZoneId zoneId, int lineLength) {
        String timestampRaw = matcher.group(1);
        String levelStr = matcher.group(2);
        String thread = matcher.group(3);
        String logger = matcher.group(4);
        String message = matcher.group(5);

        Instant timestamp = parseTimestamp(timestampRaw, zoneId);
        LogLevel level = normalizeLevel(levelStr);

        return LogExtractResult.success(
                LogFormat.LOG4J,
                level,
                timestamp,
                timestampRaw,
                message,
                logger,
                thread,
                lineLength
        );
    }

    private LogExtractResult extractFromLogback(Matcher matcher, ZoneId zoneId, int lineLength) {
        String timestampRaw = matcher.group(1);
        String levelStr = matcher.group(2);
        String thread = matcher.group(3);
        String logger = matcher.group(4);
        String message = matcher.group(5);

        Instant timestamp = parseTimestamp(timestampRaw, zoneId);
        LogLevel level = normalizeLevel(levelStr);

        return LogExtractResult.success(
                LogFormat.LOGBACK,
                level,
                timestamp,
                timestampRaw,
                message,
                logger,
                thread,
                lineLength
        );
    }

    private LogExtractResult extractFromNginx(Matcher matcher, ZoneId zoneId, int lineLength) {
        String timestampRaw = matcher.group(2);
        int status = Integer.parseInt(matcher.group(4));

        Instant timestamp = parseTimestamp(timestampRaw, zoneId);
        LogLevel level = status >= 500 ? LogLevel.ERROR : (status >= 400 ? LogLevel.WARN : LogLevel.INFO);

        return LogExtractResult.success(
                LogFormat.NGINX,
                level,
                timestamp,
                timestampRaw,
                matcher.group(3),
                "nginx",
                null,
                lineLength
        );
    }

    private LogExtractResult tryExtractJson(String logLine, ZoneId zoneId, int lineLength) {
        String timestampRaw = null;
        String levelStr = null;
        String message = null;
        String logger = null;
        String thread = null;

        Matcher tsMatcher = JSON_TIMESTAMP_PATTERN.matcher(logLine);
        if (tsMatcher.find()) {
            timestampRaw = tsMatcher.group(1);
        }

        Matcher levelMatcher = JSON_LEVEL_PATTERN.matcher(logLine);
        if (levelMatcher.find()) {
            levelStr = levelMatcher.group(1);
        }

        Matcher msgMatcher = JSON_MESSAGE_PATTERN.matcher(logLine);
        if (msgMatcher.find()) {
            message = msgMatcher.group(1);
        }

        Matcher loggerMatcher = JSON_LOGGER_PATTERN.matcher(logLine);
        if (loggerMatcher.find()) {
            logger = loggerMatcher.group(1);
        }

        Matcher threadMatcher = JSON_THREAD_PATTERN.matcher(logLine);
        if (threadMatcher.find()) {
            thread = threadMatcher.group(1);
        }

        if (timestampRaw == null && levelStr == null) {
            return LogExtractResult.noMatch(lineLength);
        }

        Instant timestamp = timestampRaw != null ? parseTimestamp(timestampRaw, zoneId) : null;
        LogLevel level = levelStr != null ? normalizeLevel(levelStr) : LogLevel.UNKNOWN;

        return LogExtractResult.success(
                LogFormat.JSON,
                level,
                timestamp,
                timestampRaw,
                message,
                logger,
                thread,
                lineLength
        );
    }

    private LogExtractResult tryExtractZapJson(String logLine, ZoneId zoneId, int lineLength) {
        String timestampRaw = null;
        String levelStr = null;
        String message = null;
        String logger = null;

        Matcher tsMatcher = ZAP_JSON_TIMESTAMP_PATTERN.matcher(logLine);
        if (tsMatcher.find()) {
            if (tsMatcher.group(1) != null) {
                timestampRaw = tsMatcher.group(1);
            } else if (tsMatcher.group(2) != null) {
                timestampRaw = tsMatcher.group(2);
            }
        }

        Matcher levelMatcher = ZAP_JSON_LEVEL_PATTERN.matcher(logLine);
        if (levelMatcher.find()) {
            levelStr = levelMatcher.group(1);
        }

        Matcher msgMatcher = ZAP_JSON_MESSAGE_PATTERN.matcher(logLine);
        if (msgMatcher.find()) {
            message = msgMatcher.group(1);
        }

        Matcher loggerMatcher = ZAP_JSON_LOGGER_PATTERN.matcher(logLine);
        if (loggerMatcher.find()) {
            logger = loggerMatcher.group(1);
        }

        if (timestampRaw == null && levelStr == null) {
            return LogExtractResult.noMatch(lineLength);
        }

        Instant timestamp = null;
        if (timestampRaw != null) {
            try {
                double epochSec = Double.parseDouble(timestampRaw);
                long epochMillis = (long) (epochSec * 1000);
                timestamp = Instant.ofEpochMilli(epochMillis);
            } catch (NumberFormatException e) {
                timestamp = parseTimestamp(timestampRaw, zoneId);
            }
        }

        LogLevel level = levelStr != null ? normalizeLevel(levelStr) : LogLevel.UNKNOWN;

        return LogExtractResult.success(
                LogFormat.GOLANG_ZAP,
                level,
                timestamp,
                timestampRaw,
                message,
                logger,
                null,
                lineLength
        );
    }

    private LogLevel normalizeLevel(String levelStr) {
        if (levelStr == null) {
            return LogLevel.UNKNOWN;
        }
        return LEVEL_ALIASES.getOrDefault(levelStr, LogLevel.UNKNOWN);
    }

    private Instant parseTimestamp(String timestampRaw, ZoneId zoneId) {
        if (timestampRaw == null) {
            return null;
        }

        for (DateTimeFormatter formatter : TIMESTAMP_FORMATTERS) {
            try {
                if (formatter.equals(DateTimeFormatter.ISO_INSTANT)) {
                    return Instant.parse(timestampRaw);
                }
                LocalDateTime localDt = LocalDateTime.parse(timestampRaw, formatter);
                ZonedDateTime zonedDt = localDt.atZone(zoneId);
                return zonedDt.toInstant();
            } catch (DateTimeParseException ignored) {
            }
        }

        try {
            return Instant.parse(timestampRaw);
        } catch (DateTimeParseException ignored) {
        }

        return null;
    }

    public static int getMaxLineLength() {
        return MAX_LINE_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxBatchLengthProduct() {
        return MAX_BATCH_LENGTH_PRODUCT;
    }

    public static String getDefaultTimezone() {
        return DEFAULT_TIMEZONE;
    }

    public static Map<String, LogLevel> getLevelAliases() {
        return new HashMap<>(LEVEL_ALIASES);
    }
}
