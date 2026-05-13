package com.devtools.csvimport;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * 流式 CSV 扫描器。
 *
 * <p>反压与背压回调契约：扫描器通过回调逐行输出，不累积全量数据。
 * <p>引用字符转义假设：双引号内的双引号按 RFC 4180 转义为两个连续双引号。
 * <p>最坏情况单行长上界：maxColumns * maxCellBytes 字节，但实际按流式处理。
 */
public class StreamingCsvScanner {

    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_ROWS_TOO_MANY = "ROWS_TOO_MANY";
    private static final String ERROR_CODE_COLUMNS_TOO_MANY = "COLUMNS_TOO_MANY";
    private static final String ERROR_CODE_CELL_TOO_LARGE = "CELL_TOO_LARGE";
    private static final String ERROR_CODE_UNTERMINATED_QUOTE = "UNTERMINATED_QUOTE";
    private static final String ERROR_CODE_MALFORMED_CSV = "MALFORMED_CSV";
    private static final String ERROR_CODE_EMPTY_CSV = "EMPTY_CSV";

    private final Charset charset;
    private final char delimiter;
    private final char quoteChar;
    private final int maxRows;
    private final int maxColumns;
    private final int maxCellBytes;
    private final int maxInputBytes;

    /**
     * 创建流式 CSV 扫描器。
     *
     * @param charset 字符编码
     * @param delimiter 分隔符
     * @param quoteChar 引号字符
     * @param maxRows 最大行数
     * @param maxColumns 最大列数
     * @param maxCellBytes 单单元格最大字节数
     * @param maxInputBytes 最大输入字节数
     */
    public StreamingCsvScanner(
            Charset charset,
            char delimiter,
            char quoteChar,
            int maxRows,
            int maxColumns,
            int maxCellBytes,
            int maxInputBytes
    ) {
        this.charset = charset;
        this.delimiter = delimiter;
        this.quoteChar = quoteChar;
        this.maxRows = maxRows;
        this.maxColumns = maxColumns;
        this.maxCellBytes = maxCellBytes;
        this.maxInputBytes = maxInputBytes;
    }

    /**
     * 扫描 CSV 字节数据，逐行回调处理。
     *
     * <p>回调参数：(物理行号从 1 开始, 行数据列表)
     *
     * @param data CSV 字节数组
     * @param rowConsumer 行处理回调
     * @return 扫描统计信息
     */
    public ScanResult scan(byte[] data, BiConsumer<Long, List<String>> rowConsumer) {
        if (data == null) {
            throw new CsvImportException(ERROR_CODE_MALFORMED_CSV, "CSV data cannot be null");
        }

        if (data.length > maxInputBytes) {
            throw new CsvImportException(ERROR_CODE_INPUT_TOO_LARGE,
                    "Input too large: " + data.length + " bytes exceeds limit of " + maxInputBytes);
        }

        String content = new String(data, charset);
        return scanString(content, rowConsumer);
    }

    /**
     * 扫描 CSV 字符串，逐行回调处理。
     *
     * @param content CSV 字符串
     * @param rowConsumer 行处理回调
     * @return 扫描统计信息
     */
    public ScanResult scanString(String content, BiConsumer<Long, List<String>> rowConsumer) {
        if (content == null) {
            throw new CsvImportException(ERROR_CODE_MALFORMED_CSV, "CSV content cannot be null");
        }

        int len = content.length();
        if (len == 0) {
            throw new CsvImportException(ERROR_CODE_EMPTY_CSV, "CSV content is empty");
        }

        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        long physicalRowNumber = 1;
        int colIndex = 0;
        int totalRows = 0;
        int cellStartPos = 0;

        for (int i = 0; i < len; i++) {
            char c = content.charAt(i);

            if (inQuotes) {
                if (c == quoteChar) {
                    if (i + 1 < len && content.charAt(i + 1) == quoteChar) {
                        cell.append(quoteChar);
                        i++;
                        continue;
                    } else {
                        inQuotes = false;
                        continue;
                    }
                }
                if (c == '\r' || c == '\n') {
                    if (c == '\r' && i + 1 < len && content.charAt(i + 1) == '\n') {
                        cell.append("\r\n");
                        i++;
                    } else {
                        cell.append(c);
                    }
                    physicalRowNumber++;
                    continue;
                }
                cell.append(c);
            } else {
                if (c == quoteChar) {
                    if (cell.length() > 0) {
                        throw new CsvImportException(ERROR_CODE_MALFORMED_CSV,
                                "Quote must appear at cell start at row " + physicalRowNumber +
                                        ", column " + colIndex);
                    }
                    inQuotes = true;
                    cellStartPos = i;
                    continue;
                }
                if (c == delimiter) {
                    addCell(currentRow, cell.toString(), colIndex, physicalRowNumber);
                    cell.setLength(0);
                    colIndex++;
                    if (colIndex > maxColumns) {
                        throw new CsvImportException(ERROR_CODE_COLUMNS_TOO_MANY,
                                "Columns exceed limit: " + maxColumns + " at row " + physicalRowNumber);
                    }
                    continue;
                }
                if (c == '\r' || c == '\n') {
                    addCell(currentRow, cell.toString(), colIndex, physicalRowNumber);
                    totalRows++;
                    if (totalRows > maxRows) {
                        throw new CsvImportException(ERROR_CODE_ROWS_TOO_MANY,
                                "Rows exceed limit: " + maxRows + " at physical row " + physicalRowNumber);
                    }
                    rowConsumer.accept(physicalRowNumber, new ArrayList<>(currentRow));
                    currentRow.clear();
                    cell.setLength(0);
                    colIndex = 0;
                    if (c == '\r' && i + 1 < len && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    physicalRowNumber++;
                    continue;
                }
                cell.append(c);
            }
        }

        if (inQuotes) {
            throw new CsvImportException(ERROR_CODE_UNTERMINATED_QUOTE,
                    "Unterminated quoted field at row " + physicalRowNumber);
        }

        if (cell.length() > 0 || !currentRow.isEmpty()) {
            addCell(currentRow, cell.toString(), colIndex, physicalRowNumber);
            totalRows++;
            if (totalRows > maxRows) {
                throw new CsvImportException(ERROR_CODE_ROWS_TOO_MANY,
                        "Rows exceed limit: " + maxRows + " at physical row " + physicalRowNumber);
            }
            rowConsumer.accept(physicalRowNumber, new ArrayList<>(currentRow));
        }

        if (totalRows == 0) {
            throw new CsvImportException(ERROR_CODE_EMPTY_CSV, "No rows found in CSV");
        }

        return new ScanResult(totalRows, physicalRowNumber, len);
    }

    private void addCell(List<String> row, String cell, int colIndex, long physicalRowNumber) {
        byte[] cellBytes = cell.getBytes(charset);
        if (cellBytes.length > maxCellBytes) {
            throw new CsvImportException(ERROR_CODE_CELL_TOO_LARGE,
                    "Cell too large: " + cellBytes.length + " bytes exceeds limit of " + maxCellBytes +
                            " at row " + physicalRowNumber + ", column " + colIndex);
        }
        row.add(cell);
    }

    /**
     * 扫描结果统计。
     *
     * @param totalRows 总逻辑行数
     * @param lastPhysicalRowNumber 最后物理行号
     * @param totalChars 总字符数
     */
    public record ScanResult(long totalRows, long lastPhysicalRowNumber, int totalChars) {}
}
