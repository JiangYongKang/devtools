package com.devtools.streamexport;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

@Service
public class StreamExportService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_COLUMNS = "EMPTY_COLUMNS";
    private static final String ERROR_CODE_COLUMN_COUNT_EXCEEDED = "COLUMN_COUNT_EXCEEDED";
    private static final String ERROR_CODE_ROW_WIDTH_EXCEEDED = "ROW_WIDTH_EXCEEDED";
    private static final String ERROR_CODE_INVALID_CHARSET = "INVALID_CHARSET";
    private static final String ERROR_CODE_INVALID_COLUMN = "INVALID_COLUMN";
    private static final String ERROR_CODE_INVALID_DELIMITER = "INVALID_DELIMITER";
    private static final String ERROR_CODE_INVALID_QUOTE = "INVALID_QUOTE";
    private static final String ERROR_CODE_INVALID_LINE_SEPARATOR = "INVALID_LINE_SEPARATOR";
    private static final String ERROR_CODE_WRITE_TIMEOUT = "WRITE_TIMEOUT";
    private static final String ERROR_CODE_CANCELLED = "CANCELLED";
    private static final String ERROR_CODE_WRITE_FAILURE = "WRITE_FAILURE";
    private static final String ERROR_CODE_COLUMN_MISMATCH = "COLUMN_MISMATCH";

    private static final int MIN_DELIMITER_LEN = 1;
    private static final int MAX_DELIMITER_LEN = 8;
    private static final int MAX_QUOTE_LEN = 1;
    private static final int MAX_LINE_SEPARATOR_LEN = 2;

    /**
     * 导出数据到输出流。
     *
     * <p>缓冲区复用策略：
     * <ul>
     *   <li>每行使用 StringBuilder 编码，编码后写入 ByteArrayOutputStream 临时缓冲。</li>
     *   <li>达到 flushIntervalRows 或结束时统一 flush 到输出流。</li>
     *   <li>字符集编码器在每次调用时创建，不跨调用复用，避免状态污染。</li>
     * </ul>
     *
     * <p>取消可见性：
     * <ul>
     *   <li>每行写出前检查 cancelled 标志，检查频率与行粒度一致。</li>
     *   <li>取消后立即停止，不丢弃已写入输出流的字节。</li>
     *   <li>写出过程中的 IO 异常会传播，不静默吞掉。</li>
     * </ul>
     *
     * <p>最坏情况每行转义扩张比例上界：
     * <ul>
     *   <li>当单元格全为引号字符时，转义后长度为 2*原长度 + 2（首尾引号）。</li>
     *   <li>列数为 N 时，行宽上界为 sum(2*cellLen_i + 2) + (N-1)*delimiterLen + lineSeparatorLen。</li>
     *   <li>输入单行最大字节数需配置足够容纳转义后的数据，否则抛出 ROW_WIDTH_EXCEEDED。</li>
     * </ul>
     *
     * <p>线程安全与单写出者假设：
     * <ul>
     *   <li>Service 对象无状态，可安全并发调用。</li>
     *   <li>每次 export 调用假设只有单个生产者写入 rows 迭代器。</li>
     *   <li>OutputSteam 由调用方提供，本类不负责关闭，写入需单线程。</li>
     * </ul>
     *
     * @param request 导出请求，包含列定义和编码策略
     * @param rows 行数据迭代器，每行是与 columns 对齐的值列表
     * @param output 目标输出流
     * @param cancelled 取消标志，设置为 true 后导出将尽快停止
     * @return 导出结果，包含写出统计和错误信息
     * @throws StreamExportException 校验失败或写出过程中发生异常
     */
    public StreamExportResult export(
            StreamExportRequest request,
            Supplier<Iterator<List<String>>> rows,
            OutputStream output,
            AtomicBoolean cancelled
    ) {
        validateRequest(request);

        Charset charset = resolveCharset(request.charset());
        String delimiter = request.delimiter() != null ? request.delimiter() : StreamExportRequest.DEFAULT_DELIMITER;
        String quote = request.quoteChar() != null ? request.quoteChar() : StreamExportRequest.DEFAULT_QUOTE_CHAR;
        String lineSeparator = request.lineSeparator() != null ? request.lineSeparator() : StreamExportRequest.DEFAULT_LINE_SEPARATOR;
        boolean includeHeader = request.includeHeader() != null ? request.includeHeader() : StreamExportRequest.DEFAULT_INCLUDE_HEADER;
        long flushInterval = request.flushIntervalRows() != null ? request.flushIntervalRows() : StreamExportRequest.DEFAULT_FLUSH_INTERVAL_ROWS;
        long writeTimeoutMs = request.writeTimeoutMs() != null ? request.writeTimeoutMs() : StreamExportRequest.DEFAULT_WRITE_TIMEOUT_MS;
        int maxRowWidthBytes = request.maxRowWidthBytes() != null ? request.maxRowWidthBytes() : StreamExportRequest.DEFAULT_MAX_ROW_WIDTH_BYTES;

        validateDelimiter(delimiter);
        validateQuote(quote);
        validateLineSeparator(lineSeparator);

        List<String> columns = request.columns();
        AtomicLong writtenRows = new AtomicLong(0);
        AtomicLong writtenBytes = new AtomicLong(0);
        AtomicBoolean hadReplacement = new AtomicBoolean(false);
        AtomicLong flushCounter = new AtomicLong(0);

        long startTime = System.currentTimeMillis();

        try {
            if (includeHeader) {
                checkTimeout(startTime, writeTimeoutMs);
                checkCancelled(cancelled);
                byte[] headerBytes = encodeHeader(columns, charset, delimiter, quote, lineSeparator, maxRowWidthBytes, hadReplacement);
                output.write(headerBytes);
                writtenBytes.addAndGet(headerBytes.length);
                flushCounter.incrementAndGet();
                if (flushCounter.get() >= flushInterval) {
                    output.flush();
                    flushCounter.set(0);
                }
            }

            Iterator<List<String>> rowIterator = rows.get();
            while (rowIterator.hasNext()) {
                checkTimeout(startTime, writeTimeoutMs);
                checkCancelled(cancelled);

                List<String> row = rowIterator.next();
                if (row.size() != columns.size()) {
                    throw new StreamExportException(
                            ERROR_CODE_COLUMN_MISMATCH,
                            "Row column count mismatch: expected " + columns.size() + ", got " + row.size(),
                            writtenRows.get(),
                            null
                    );
                }

                byte[] rowBytes = encodeRow(row, charset, delimiter, quote, lineSeparator, maxRowWidthBytes, hadReplacement);
                output.write(rowBytes);
                writtenRows.incrementAndGet();
                writtenBytes.addAndGet(rowBytes.length);
                flushCounter.incrementAndGet();

                if (flushCounter.get() >= flushInterval) {
                    output.flush();
                    flushCounter.set(0);
                }
            }

            output.flush();

            return new StreamExportResult(
                    "COMPLETED",
                    writtenRows.get(),
                    writtenRows.get(),
                    writtenBytes.get(),
                    hadReplacement.get(),
                    null,
                    null
            );

        } catch (StreamExportException e) {
            try {
                output.flush();
            } catch (IOException ignored) {
            }
            throw e;
        } catch (IOException e) {
            try {
                output.flush();
            } catch (IOException ignored) {
            }
            throw new StreamExportException(ERROR_CODE_WRITE_FAILURE, "Write failed: " + e.getMessage(), e);
        }
    }

    private void validateRequest(StreamExportRequest request) {
        if (request == null) {
            throw new StreamExportException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.columns() == null || request.columns().isEmpty()) {
            throw new StreamExportException(ERROR_CODE_EMPTY_COLUMNS, "Columns cannot be empty");
        }
        int maxColumns = request.maxColumns() != null ? request.maxColumns() : StreamExportRequest.DEFAULT_MAX_COLUMNS;
        if (request.columns().size() > maxColumns) {
            throw new StreamExportException(
                    ERROR_CODE_COLUMN_COUNT_EXCEEDED,
                    "Column count exceeds limit: " + request.columns().size() + " > " + maxColumns
            );
        }
        for (int i = 0; i < request.columns().size(); i++) {
            String col = request.columns().get(i);
            if (col == null) {
                throw new StreamExportException(ERROR_CODE_INVALID_COLUMN, "Column cannot be null at index " + i);
            }
            if (col.isEmpty()) {
                throw new StreamExportException(ERROR_CODE_INVALID_COLUMN, "Column name cannot be empty at index " + i);
            }
        }
    }

    private Charset resolveCharset(String charsetName) {
        if (charsetName == null || charsetName.isEmpty()) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(charsetName);
        } catch (Exception e) {
            throw new StreamExportException(ERROR_CODE_INVALID_CHARSET, "Invalid charset: " + charsetName);
        }
    }

    private void validateDelimiter(String delimiter) {
        if (delimiter == null || delimiter.isEmpty()) {
            throw new StreamExportException(ERROR_CODE_INVALID_DELIMITER, "Delimiter cannot be empty");
        }
        if (delimiter.length() > MAX_DELIMITER_LEN) {
            throw new StreamExportException(ERROR_CODE_INVALID_DELIMITER, "Delimiter too long");
        }
    }

    private void validateQuote(String quote) {
        if (quote == null) {
            throw new StreamExportException(ERROR_CODE_INVALID_QUOTE, "Quote cannot be null");
        }
        if (quote.length() > MAX_QUOTE_LEN) {
            throw new StreamExportException(ERROR_CODE_INVALID_QUOTE, "Quote too long");
        }
    }

    private void validateLineSeparator(String lineSeparator) {
        if (lineSeparator == null || lineSeparator.isEmpty()) {
            throw new StreamExportException(ERROR_CODE_INVALID_LINE_SEPARATOR, "Line separator cannot be empty");
        }
        if (lineSeparator.length() > MAX_LINE_SEPARATOR_LEN) {
            throw new StreamExportException(ERROR_CODE_INVALID_LINE_SEPARATOR, "Line separator too long");
        }
    }

    private void checkTimeout(long startTime, long timeoutMs) {
        if (timeoutMs > 0) {
            long elapsed = System.currentTimeMillis() - startTime;
            if (elapsed > timeoutMs) {
                throw new StreamExportException(ERROR_CODE_WRITE_TIMEOUT, "Write timeout after " + elapsed + "ms");
            }
        }
    }

    private void checkCancelled(AtomicBoolean cancelled) {
        if (cancelled != null && cancelled.get()) {
            throw new StreamExportException(ERROR_CODE_CANCELLED, "Export cancelled");
        }
    }

    /**
     * 编码表头行。
     *
     * <p>缓冲区复用策略：表头一次性编码到新 byte 数组，不复用中间缓冲区。
     * <p>取消可见性：在调用本方法前已检查。
     * <p>最坏情况扩张：同 encodeRow。
     */
    private byte[] encodeHeader(
            List<String> columns,
            Charset charset,
            String delimiter,
            String quote,
            String lineSeparator,
            int maxRowWidthBytes,
            AtomicBoolean hadReplacement
    ) {
        return encodeRow(columns, charset, delimiter, quote, lineSeparator, maxRowWidthBytes, hadReplacement);
    }

    /**
     * 编码数据行。
     *
     * <p>缓冲区复用策略：
     * <ul>
     *   <li>每行使用新的 StringBuilder 拼接文本，然后编码为 byte 数组。</li>
     *   <li>StringBuilder 初始容量根据列数估算，避免频繁扩容。</li>
     * </ul>
     *
     * <p>取消可见性：在调用本方法前已检查。
     *
     * <p>最坏情况扩张：
     * <ul>
     *   <li>每个单元格若全为引号字符，则长度变为 2*原长度 + 2（首尾引号）。</li>
     *   <li>加上列分隔符和行分隔符，总长度可能大幅增加。</li>
     *   <li>编码后检查是否超过 maxRowWidthBytes 配置。</li>
     * </ul>
     *
     * <p>字符集规范化与非法代理对处理：
     * <ul>
     *   <li>先使用 String 替换策略处理已知的非法代理对模式。</li>
     *   <li>标记 hadReplacement 以便调用方感知发生了规范化。</li>
     *   <li>禁止静默替换而不标记。</li>
     * </ul>
     */
    private byte[] encodeRow(
            List<String> values,
            Charset charset,
            String delimiter,
            String quote,
            String lineSeparator,
            int maxRowWidthBytes,
            AtomicBoolean hadReplacement
    ) {
        StringBuilder sb = new StringBuilder(values.size() * 16);

        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(delimiter);
            }
            String value = values.get(i);
            if (value == null) {
                value = "";
            }
            String normalized = normalizeAndCheck(value, hadReplacement);
            sb.append(escapeCell(normalized, delimiter, quote));
        }

        sb.append(lineSeparator);

        String line = sb.toString();
        byte[] bytes = line.getBytes(charset);

        if (bytes.length > maxRowWidthBytes) {
            throw new StreamExportException(
                    ERROR_CODE_ROW_WIDTH_EXCEEDED,
                    "Row width exceeds limit: " + bytes.length + " > " + maxRowWidthBytes
            );
        }

        return bytes;
    }

    /**
     * 规范化字符串并检测非法代理对。
     *
     * <p>字符集规范化契约：
     * <ul>
     *   <li>检测孤立高代理或孤立低代理，若存在则替换为 U+FFFD。</li>
     *   <li>设置 hadReplacement 标记，确保调用方知情。</li>
     *   <li>不进行其他形式的静默替换。</li>
     * </ul>
     */
    private String normalizeAndCheck(String input, AtomicBoolean hadReplacement) {
        int len = input.length();
        boolean foundBad = false;
        StringBuilder sb = null;

        for (int i = 0; i < len; ) {
            char c = input.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (i + 1 < len && Character.isLowSurrogate(input.charAt(i + 1))) {
                    if (sb != null) {
                        sb.append(c);
                        sb.append(input.charAt(i + 1));
                    }
                    i += 2;
                } else {
                    foundBad = true;
                    if (sb == null) {
                        sb = new StringBuilder(input.substring(0, i));
                    }
                    sb.append('\uFFFD');
                    i += 1;
                }
            } else if (Character.isLowSurrogate(c)) {
                foundBad = true;
                if (sb == null) {
                    sb = new StringBuilder(input.substring(0, i));
                }
                sb.append('\uFFFD');
                i += 1;
            } else {
                if (sb != null) {
                    sb.append(c);
                }
                i += 1;
            }
        }

        if (foundBad) {
            hadReplacement.set(true);
            return sb.toString();
        }
        return input;
    }

    /**
     * 转义单元格值。
     *
     * <p>转义规则：
     * <ul>
     *   <li>若单元格包含分隔符、引号、换行符或回车符，则整体加引号。</li>
     *   <li>内部的引号用两个连续引号转义。</li>
     *   <li>quote 为空字符串时不进行转义和加引号。</li>
     * </ul>
     *
     * <p>最坏情况扩张：全为引号字符时为 2*原长度 + 2。
     */
    private String escapeCell(String value, String delimiter, String quote) {
        if (quote.isEmpty()) {
            return value;
        }

        boolean needsQuote = value.contains(delimiter) ||
                value.contains(quote) ||
                value.contains("\n") ||
                value.contains("\r");

        if (!needsQuote) {
            return value;
        }

        StringBuilder sb = new StringBuilder(value.length() + 8);
        sb.append(quote);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == quote.charAt(0)) {
                sb.append(quote).append(quote);
            } else {
                sb.append(c);
            }
        }
        sb.append(quote);
        return sb.toString();
    }

    public static String getErrorCodeNullInput() {
        return ERROR_CODE_NULL_INPUT;
    }

    public static String getErrorCodeEmptyColumns() {
        return ERROR_CODE_EMPTY_COLUMNS;
    }

    public static String getErrorCodeColumnCountExceeded() {
        return ERROR_CODE_COLUMN_COUNT_EXCEEDED;
    }

    public static String getErrorCodeRowWidthExceeded() {
        return ERROR_CODE_ROW_WIDTH_EXCEEDED;
    }

    public static String getErrorCodeInvalidCharset() {
        return ERROR_CODE_INVALID_CHARSET;
    }

    public static String getErrorCodeInvalidColumn() {
        return ERROR_CODE_INVALID_COLUMN;
    }

    public static String getErrorCodeInvalidDelimiter() {
        return ERROR_CODE_INVALID_DELIMITER;
    }

    public static String getErrorCodeInvalidQuote() {
        return ERROR_CODE_INVALID_QUOTE;
    }

    public static String getErrorCodeInvalidLineSeparator() {
        return ERROR_CODE_INVALID_LINE_SEPARATOR;
    }

    public static String getErrorCodeWriteTimeout() {
        return ERROR_CODE_WRITE_TIMEOUT;
    }

    public static String getErrorCodeCancelled() {
        return ERROR_CODE_CANCELLED;
    }

    public static String getErrorCodeWriteFailure() {
        return ERROR_CODE_WRITE_FAILURE;
    }

    public static String getErrorCodeColumnMismatch() {
        return ERROR_CODE_COLUMN_MISMATCH;
    }
}
