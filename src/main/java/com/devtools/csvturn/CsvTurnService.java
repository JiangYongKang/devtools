package com.devtools.csvturn;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Service
public class CsvTurnService {

    private static final int DEFAULT_MAX_INPUT_BYTES = 512 * 1024;
    private static final int DEFAULT_MAX_CELL_BYTES = 64 * 1024;
    private static final int DEFAULT_MAX_ROWS = 10000;
    private static final int DEFAULT_MAX_COLUMNS = 500;

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_ROWS_TOO_MANY = "ROWS_TOO_MANY";
    private static final String ERROR_CODE_COLUMNS_TOO_MANY = "COLUMNS_TOO_MANY";
    private static final String ERROR_CODE_CELL_TOO_LARGE = "CELL_TOO_LARGE";
    private static final String ERROR_CODE_UNTERMINATED_QUOTE = "UNTERMINATED_QUOTE";
    private static final String ERROR_CODE_COLUMN_MISMATCH = "COLUMN_MISMATCH";
    private static final String ERROR_CODE_INVALID_QUOTE_CHAR = "INVALID_QUOTE_CHAR";
    private static final String ERROR_CODE_INVALID_DELIMITER = "INVALID_DELIMITER";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";

    private static final int SNIPPET_LIMIT = 80;

    /**
     * 执行表格格式转换。
     *
     * <p>引号内换行处理：
     * <ul>
     *   <li>在带引号的字段内，换行符（\r、\n、\r\n）作为单元格内容的一部分保留。</li>
     *   <li>RFC 4180 约定：引号字段内的换行不触发行结束。</li>
     * </ul>
     *
     * <p>行列不齐时策略：
     * <ul>
     *   <li>ERROR：各行列数必须一致，否则抛出 COLUMN_MISMATCH。</li>
     *   <li>PAD_WITH_EMPTY：短行用空字符串补全。</li>
     *   <li>TRUNCATE_TO_SHORTEST：所有行截断到最短行长度。</li>
     * </ul>
     *
     * <p>最坏情况扫描复杂度：O(n)，其中 n 为输入字符数。
     * <p>线程安全：服务对象无状态，可安全并发调用。
     * <p>流式处理假设：单次全量解析，不支持增量流式输入。
     *
     * @param request 转换请求
     * @return 转换结果
     * @throws CsvTurnException 解析或校验失败时
     */
    public CsvTurnResult transform(CsvTurnRequest request) {
        validateNotNull(request);

        String input = request.inputText();
        validateInputNotEmpty(input);

        InputFormat inputFormat = request.inputFormat() != null ? request.inputFormat() : InputFormat.CSV;
        OutputFormat outputFormat = request.outputFormat() != null ? request.outputFormat() : OutputFormat.MARKDOWN_TABLE;
        boolean transpose = request.transpose() != null && request.transpose();
        boolean hasHeaderRow = request.hasHeaderRow() == null || request.hasHeaderRow();

        char quote = resolveQuoteChar(request.quoteChar(), inputFormat);
        char delimiter = resolveDelimiterChar(request.delimiterChar(), inputFormat);

        int maxInputBytes = request.maxInputBytes() != null ? request.maxInputBytes() : DEFAULT_MAX_INPUT_BYTES;
        int maxCellBytes = request.maxCellBytes() != null ? request.maxCellBytes() : DEFAULT_MAX_CELL_BYTES;
        int maxRows = request.maxRows() != null ? request.maxRows() : DEFAULT_MAX_ROWS;
        int maxColumns = request.maxColumns() != null ? request.maxColumns() : DEFAULT_MAX_COLUMNS;

        IrregularColumnPolicy irregularPolicy = request.irregularColumnPolicy() != null
                ? request.irregularColumnPolicy()
                : IrregularColumnPolicy.ERROR;

        validateInputSize(input, maxInputBytes);

        List<List<String>> table = parseInput(input, inputFormat, quote, delimiter,
                maxRows, maxColumns, maxCellBytes, irregularPolicy);

        if (transpose) {
            table = transposeTable(table);
        }

        String output = renderOutput(table, outputFormat, delimiter, quote, hasHeaderRow && !transpose);

        byte[] inputBytes = input.getBytes(StandardCharsets.UTF_8);
        byte[] outputBytes = output.getBytes(StandardCharsets.UTF_8);

        return new CsvTurnResult(
                output,
                (long) inputBytes.length,
                (long) outputBytes.length,
                (long) table.size(),
                table.isEmpty() ? 0L : (long) table.get(0).size(),
                transpose,
                hasHeaderRow,
                inputFormat,
                outputFormat
        );
    }

    private char resolveQuoteChar(Character explicit, InputFormat format) {
        if (explicit != null) {
            if (explicit == '\r' || explicit == '\n') {
                throw new CsvTurnException(ERROR_CODE_INVALID_QUOTE_CHAR,
                        "Quote character cannot be a line separator");
            }
            return explicit;
        }
        if (format == InputFormat.FIXED_WIDTH_ALIGNED || format == InputFormat.WHITESPACE_SEPARATED) {
            return '\0';
        }
        return '"';
    }

    private char resolveDelimiterChar(Character explicit, InputFormat format) {
        if (explicit != null) {
            if (explicit == '\r' || explicit == '\n' || explicit == '"') {
                throw new CsvTurnException(ERROR_CODE_INVALID_DELIMITER,
                        "Delimiter cannot be a line separator or quote character");
            }
            return explicit;
        }
        return switch (format) {
            case CSV -> ',';
            case TSV -> '\t';
            case FIXED_WIDTH_ALIGNED, WHITESPACE_SEPARATED -> ' ';
        };
    }

    private void validateNotNull(CsvTurnRequest request) {
        if (request == null) {
            throw new CsvTurnException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.inputText() == null) {
            throw new CsvTurnException(ERROR_CODE_NULL_INPUT, "inputText cannot be null");
        }
    }

    private void validateInputNotEmpty(String input) {
        if (input.isEmpty()) {
            throw new CsvTurnException(ERROR_CODE_EMPTY_INPUT, "Input text cannot be empty");
        }
    }

    private void validateInputSize(String input, int maxInputBytes) {
        byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxInputBytes) {
            throw new CsvTurnException(ERROR_CODE_INPUT_TOO_LARGE,
                    "Input too large: " + bytes.length + " bytes exceeds limit of " + maxInputBytes);
        }
    }

    /**
     * 解析输入文本为二维表格。
     *
     * <p>引号内换行处理：
     * <ul>
     *   <li>CSV/TSV 模式：使用带引号的状态机解析，引号字段内换行保留为内容。</li>
     *   <li>FIXED_WIDTH_ALIGNED：按列对齐位置切分，不识别引号。</li>
     *   <li>WHITESPACE_SEPARATED：按一个或多个空白分隔，不识别引号。</li>
     * </ul>
     *
     * <p>行列不齐时策略：根据 irregularPolicy 参数处理。
     * <p>最坏情况扫描复杂度：O(n)。
     *
     * @param input 输入文本
     * @param format 输入格式
     * @param quote 引号字符
     * @param delimiter 分隔符
     * @param maxRows 最大行数
     * @param maxColumns 最大列数
     * @param maxCellBytes 单个单元格最大字节数
     * @param irregularPolicy 不规则列策略
     * @return 二维表格
     */
    private List<List<String>> parseInput(
            String input,
            InputFormat format,
            char quote,
            char delimiter,
            int maxRows,
            int maxColumns,
            int maxCellBytes,
            IrregularColumnPolicy irregularPolicy
    ) {
        List<List<String>> table = switch (format) {
            case CSV, TSV -> parseDelimited(input, quote, delimiter, maxRows, maxColumns, maxCellBytes);
            case FIXED_WIDTH_ALIGNED -> parseFixedWidthAligned(input, maxRows, maxColumns, maxCellBytes);
            case WHITESPACE_SEPARATED -> parseWhitespaceSeparated(input, maxRows, maxColumns, maxCellBytes);
        };

        if (table.isEmpty()) {
            return table;
        }

        normalizeColumnCount(table, irregularPolicy);
        return table;
    }

    /**
     * 解析分隔符格式（CSV/TSV）。
     *
     * <p>引号内换行处理：
     * <ul>
     *   <li>进入引号模式后，遇到 \r 或 \n 不会结束单元格，而是收集到单元格内容中。</li>
     *   <li>连续两个引号转义为单个引号。</li>
     *   <li>RFC 4180 扩展：支持 \r、\n、\r\n 作为行分隔符。</li>
     * </ul>
     *
     * <p>最坏情况扫描复杂度：O(n)，单遍线性扫描。
     */
    private List<List<String>> parseDelimited(
            String input,
            char quote,
            char delimiter,
            int maxRows,
            int maxColumns,
            int maxCellBytes
    ) {
        List<List<String>> table = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int len = input.length();
        int i = 0;
        boolean inQuotes = false;
        int rowIndex = 0;
        int colIndex = 0;
        int cellStartPos = 0;

        while (i < len) {
            char c = input.charAt(i);

            if (inQuotes) {
                if (c == quote) {
                    if (i + 1 < len && input.charAt(i + 1) == quote) {
                        cell.append(quote);
                        i += 2;
                        continue;
                    } else {
                        inQuotes = false;
                        i++;
                        continue;
                    }
                }
                if (c == '\r' || c == '\n') {
                    if (c == '\r' && i + 1 < len && input.charAt(i + 1) == '\n') {
                        cell.append("\r\n");
                        i += 2;
                    } else {
                        cell.append(c);
                        i++;
                    }
                    continue;
                }
                cell.append(c);
                i++;
            } else {
                if (c == quote) {
                    if (cell.length() > 0) {
                        throw new CsvTurnException(ERROR_CODE_INVALID_FORMAT,
                                "Quote must appear at cell start", (long) rowIndex, (long) colIndex,
                                snippet(input, cellStartPos));
                    }
                    inQuotes = true;
                    cellStartPos = i;
                    i++;
                    continue;
                }
                if (c == delimiter) {
                    addCell(currentRow, cell.toString(), maxCellBytes, rowIndex, colIndex, input, cellStartPos);
                    cell.setLength(0);
                    colIndex++;
                    if (currentRow.size() > maxColumns) {
                        throw new CsvTurnException(ERROR_CODE_COLUMNS_TOO_MANY,
                                "Columns exceed limit: " + maxColumns, (long) rowIndex, (long) colIndex, null);
                    }
                    cellStartPos = i + 1;
                    i++;
                    continue;
                }
                if (c == '\r' || c == '\n') {
                    addCell(currentRow, cell.toString(), maxCellBytes, rowIndex, colIndex, input, cellStartPos);
                    table.add(currentRow);
                    rowIndex++;
                    if (rowIndex > maxRows) {
                        throw new CsvTurnException(ERROR_CODE_ROWS_TOO_MANY,
                                "Rows exceed limit: " + maxRows, (long) rowIndex, 0L, null);
                    }
                    currentRow = new ArrayList<>();
                    cell.setLength(0);
                    colIndex = 0;
                    if (c == '\r' && i + 1 < len && input.charAt(i + 1) == '\n') {
                        i += 2;
                    } else {
                        i++;
                    }
                    cellStartPos = i;
                    continue;
                }
                cell.append(c);
                i++;
            }
        }

        if (inQuotes) {
            throw new CsvTurnException(ERROR_CODE_UNTERMINATED_QUOTE,
                    "Unterminated quoted field", (long) rowIndex, (long) colIndex,
                    snippet(input, cellStartPos));
        }

        if (cell.length() > 0 || table.isEmpty() ||
                (input.charAt(len - 1) != '\r' && input.charAt(len - 1) != '\n')) {
            addCell(currentRow, cell.toString(), maxCellBytes, rowIndex, colIndex, input, cellStartPos);
            table.add(currentRow);
            rowIndex++;
            if (rowIndex > maxRows) {
                throw new CsvTurnException(ERROR_CODE_ROWS_TOO_MANY,
                        "Rows exceed limit: " + maxRows, (long) rowIndex, 0L, null);
            }
        }

        return table;
    }

    /**
     * 解析固定宽度对齐格式。
     *
     * <p>策略：
     * <ul>
     *   <li>检测第一行非空行的边界（管道符或列对齐位置）。</li>
     *   <li>按检测到的列宽切分所有行。</li>
     *   <li>去除单元格首尾空白。</li>
     * </ul>
     *
     * <p>最坏情况扫描复杂度：O(n)。
     */
    private List<List<String>> parseFixedWidthAligned(
            String input,
            int maxRows,
            int maxColumns,
            int maxCellBytes
    ) {
        List<String> lines = splitLogicalLines(input);
        List<List<String>> table = new ArrayList<>();

        if (lines.isEmpty()) {
            return table;
        }

        int[] colStarts = null;

        for (int rowIndex = 0; rowIndex < lines.size(); rowIndex++) {
            String line = lines.get(rowIndex);

            if (rowIndex >= maxRows) {
                throw new CsvTurnException(ERROR_CODE_ROWS_TOO_MANY,
                        "Rows exceed limit: " + maxRows, (long) rowIndex, 0L, null);
            }

            if (line.trim().startsWith("|")) {
                String[] parts = line.trim().split("\\|", -1);
                List<String> row = new ArrayList<>();
                for (int j = 0; j < parts.length; j++) {
                    String cell = parts[j].trim();
                    if (j == 0 && cell.isEmpty()) continue;
                    if (j == parts.length - 1 && cell.isEmpty()) continue;
                    validateCellBytes(cell, maxCellBytes, rowIndex, row.size());
                    row.add(cell);
                }
                if (row.size() > maxColumns) {
                    throw new CsvTurnException(ERROR_CODE_COLUMNS_TOO_MANY,
                            "Columns exceed limit: " + maxColumns, (long) rowIndex, (long) row.size(), null);
                }
                table.add(row);
            } else if (line.trim().matches("^[\\-:=\\|\\s]+$")) {
                continue;
            } else if (!line.trim().isEmpty()) {
                if (colStarts == null) {
                    colStarts = detectColumnStarts(lines);
                }
                List<String> row = splitByColumns(line, colStarts, maxCellBytes, rowIndex, maxColumns);
                table.add(row);
            }
        }

        return table;
    }

    private int[] detectColumnStarts(List<String> lines) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        if (lines.isEmpty()) return new int[]{0};

        String firstNonEmpty = null;
        for (String line : lines) {
            if (!line.trim().isEmpty() && !line.trim().matches("^[\\-:=\\|\\s]+$")) {
                firstNonEmpty = line;
                break;
            }
        }
        if (firstNonEmpty == null) return new int[]{0};

        boolean inWhitespace = false;
        for (int i = 0; i < firstNonEmpty.length(); i++) {
            char c = firstNonEmpty.charAt(i);
            if (Character.isWhitespace(c)) {
                if (!inWhitespace) {
                    inWhitespace = true;
                }
            } else {
                if (inWhitespace && i > 0) {
                    starts.add(i);
                }
                inWhitespace = false;
            }
        }

        return starts.stream().mapToInt(Integer::intValue).toArray();
    }

    private List<String> splitByColumns(
            String line,
            int[] colStarts,
            int maxCellBytes,
            int rowIndex,
            int maxColumns
    ) {
        List<String> row = new ArrayList<>();
        for (int j = 0; j < colStarts.length; j++) {
            int start = colStarts[j];
            int end = (j + 1 < colStarts.length) ? colStarts[j + 1] : line.length();
            if (start >= line.length()) {
                row.add("");
            } else {
                String cell = line.substring(start, Math.min(end, line.length())).trim();
                validateCellBytes(cell, maxCellBytes, rowIndex, row.size());
                row.add(cell);
            }
            if (row.size() > maxColumns) {
                throw new CsvTurnException(ERROR_CODE_COLUMNS_TOO_MANY,
                        "Columns exceed limit: " + maxColumns, (long) rowIndex, (long) row.size(), null);
            }
        }
        return row;
    }

    /**
     * 解析空白分隔格式。
     *
     * <p>策略：按一个或多个空白字符（空格、制表符）切分单元格。
     * <p>最坏情况扫描复杂度：O(n)。
     */
    private List<List<String>> parseWhitespaceSeparated(
            String input,
            int maxRows,
            int maxColumns,
            int maxCellBytes
    ) {
        List<String> lines = splitLogicalLines(input);
        List<List<String>> table = new ArrayList<>();

        for (int rowIndex = 0; rowIndex < lines.size(); rowIndex++) {
            String line = lines.get(rowIndex).trim();
            if (line.isEmpty()) continue;

            if (rowIndex >= maxRows) {
                throw new CsvTurnException(ERROR_CODE_ROWS_TOO_MANY,
                        "Rows exceed limit: " + maxRows, (long) rowIndex, 0L, null);
            }

            String[] parts = line.split("\\s+", -1);
            List<String> row = new ArrayList<>();
            for (int j = 0; j < parts.length; j++) {
                validateCellBytes(parts[j], maxCellBytes, rowIndex, j);
                row.add(parts[j]);
            }
            if (row.size() > maxColumns) {
                throw new CsvTurnException(ERROR_CODE_COLUMNS_TOO_MANY,
                        "Columns exceed limit: " + maxColumns, (long) rowIndex, (long) row.size(), null);
            }
            table.add(row);
        }

        return table;
    }

    private List<String> splitLogicalLines(String input) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int len = input.length();
        int i = 0;

        while (i < len) {
            char c = input.charAt(i);
            if (c == '\r') {
                if (i + 1 < len && input.charAt(i + 1) == '\n') {
                    i++;
                }
                lines.add(current.toString());
                current.setLength(0);
            } else if (c == '\n') {
                lines.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
            i++;
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }

        return lines;
    }

    private void addCell(
            List<String> row,
            String cell,
            int maxCellBytes,
            int rowIndex,
            int colIndex,
            String input,
            int cellStartPos
    ) {
        validateCellBytes(cell, maxCellBytes, rowIndex, colIndex);
        row.add(cell);
    }

    private void validateCellBytes(String cell, int maxCellBytes, int rowIndex, int colIndex) {
        byte[] bytes = cell.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > maxCellBytes) {
            throw new CsvTurnException(ERROR_CODE_CELL_TOO_LARGE,
                    "Cell too large: " + bytes.length + " bytes exceeds limit of " + maxCellBytes,
                    (long) rowIndex, (long) colIndex, snippet(cell, 0));
        }
    }

    /**
     * 规范化列数。
     *
     * <p>行列不齐时策略：
     * <ul>
     *   <li>ERROR：列数不一致时抛出 COLUMN_MISMATCH。</li>
     *   <li>PAD_WITH_EMPTY：用空字符串补全短行。</li>
     *   <li>TRUNCATE_TO_SHORTEST：截断到最短行长度。</li>
     * </ul>
     *
     * <p>最坏情况扫描复杂度：O(rows)。
     */
    private void normalizeColumnCount(List<List<String>> table, IrregularColumnPolicy policy) {
        if (table.isEmpty()) return;

        int expectedColumns = table.get(0).size();
        int minColumns = expectedColumns;
        int maxColumns = expectedColumns;

        for (List<String> row : table) {
            if (row.size() < minColumns) minColumns = row.size();
            if (row.size() > maxColumns) maxColumns = row.size();
        }

        if (minColumns == maxColumns) {
            return;
        }

        switch (policy) {
            case ERROR -> {
                int firstMismatchRow = -1;
                for (int i = 0; i < table.size(); i++) {
                    if (table.get(i).size() != expectedColumns) {
                        firstMismatchRow = i;
                        break;
                    }
                }
                throw new CsvTurnException(ERROR_CODE_COLUMN_MISMATCH,
                        "Column count mismatch: expected " + expectedColumns + " columns, " +
                                "but row " + firstMismatchRow + " has " + table.get(firstMismatchRow).size(),
                        (long) firstMismatchRow, null, null);
            }
            case PAD_WITH_EMPTY -> {
                for (List<String> row : table) {
                    while (row.size() < maxColumns) {
                        row.add("");
                    }
                }
            }
            case TRUNCATE_TO_SHORTEST -> {
                for (List<String> row : table) {
                    while (row.size() > minColumns) {
                        row.remove(row.size() - 1);
                    }
                }
            }
        }
    }

    /**
     * 转置表格。
     *
     * <p>形状约束：输入必须是矩形表（行列数已规范化）。
     * <p>最坏情况扫描复杂度：O(rows*columns)。
     */
    private List<List<String>> transposeTable(List<List<String>> original) {
        if (original.isEmpty()) {
            return original;
        }

        int rows = original.size();
        int cols = original.get(0).size();

        List<List<String>> transposed = new ArrayList<>(cols);
        for (int j = 0; j < cols; j++) {
            List<String> newRow = new ArrayList<>(rows);
            for (int i = 0; i < rows; i++) {
                newRow.add(original.get(i).get(j));
            }
            transposed.add(newRow);
        }

        return transposed;
    }

    /**
     * 渲染输出格式。
     *
     * <p>最坏情况扫描复杂度：O(rows*columns)。
     */
    private String renderOutput(
            List<List<String>> table,
            OutputFormat format,
            char delimiter,
            char quote,
            boolean hasHeaderRow
    ) {
        return switch (format) {
            case CSV -> renderDelimited(table, ',', '"');
            case TSV -> renderDelimited(table, '\t', '"');
            case MARKDOWN_TABLE -> renderMarkdownTable(table, hasHeaderRow);
            case FIXED_WIDTH_ALIGNED -> renderFixedWidthAligned(table, hasHeaderRow);
        };
    }

    /**
     * 渲染分隔符格式。
     *
     * <p>RFC 4180 对齐约定：
     * <ul>
     *   <li>字段包含分隔符、引号或换行时必须加引号。</li>
     *   <li>字段内的引号用两个连续引号转义。</li>
     *   <li>行结束符使用 \r\n。</li>
     * </ul>
     *
     * <p>最坏情况扫描复杂度：O(totalCellChars)。
     */
    private String renderDelimited(List<List<String>> table, char delimiter, char quote) {
        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < table.size(); i++) {
            List<String> row = table.get(i);
            for (int j = 0; j < row.size(); j++) {
                if (j > 0) sb.append(delimiter);
                sb.append(quoteCell(row.get(j), quote, delimiter));
            }
            sb.append("\r\n");
        }

        return sb.toString();
    }

    private String quoteCell(String cell, char quote, char delimiter) {
        if (quote == '\0') {
            return cell;
        }

        boolean needsQuoting = cell.indexOf(delimiter) >= 0 ||
                cell.indexOf(quote) >= 0 ||
                cell.indexOf('\r') >= 0 ||
                cell.indexOf('\n') >= 0;

        if (!needsQuoting) {
            return cell;
        }

        StringBuilder sb = new StringBuilder(cell.length() + 8);
        sb.append(quote);
        for (int i = 0; i < cell.length(); i++) {
            char c = cell.charAt(i);
            if (c == quote) {
                sb.append(quote).append(quote);
            } else {
                sb.append(c);
            }
        }
        sb.append(quote);
        return sb.toString();
    }

    /**
     * 渲染 Markdown 表格格式。
     *
     * <p>最坏情况扫描复杂度：O(totalCellChars)。
     */
    private String renderMarkdownTable(List<List<String>> table, boolean hasHeaderRow) {
        if (table.isEmpty()) return "";

        int cols = table.get(0).size();
        int[] colWidths = new int[cols];

        for (List<String> row : table) {
            for (int j = 0; j < cols; j++) {
                int len = displayWidth(row.get(j));
                if (len > colWidths[j]) colWidths[j] = len;
            }
        }

        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < table.size(); i++) {
            List<String> row = table.get(i);
            sb.append('|');
            for (int j = 0; j < cols; j++) {
                sb.append(' ');
                String cell = row.get(j);
                sb.append(padRight(cell, colWidths[j]));
                sb.append(" |");
            }
            sb.append("\n");

            if (i == 0 && hasHeaderRow) {
                sb.append('|');
                for (int j = 0; j < cols; j++) {
                    sb.append(' ');
                    sb.append("-".repeat(Math.max(1, colWidths[j])));
                    sb.append(" |");
                }
                sb.append("\n");
            }
        }

        return sb.toString();
    }

    /**
     * 渲染固定宽度对齐格式。
     *
     * <p>最坏情况扫描复杂度：O(totalCellChars)。
     */
    private String renderFixedWidthAligned(List<List<String>> table, boolean hasHeaderRow) {
        if (table.isEmpty()) return "";

        int cols = table.get(0).size();
        int[] colWidths = new int[cols];

        for (List<String> row : table) {
            for (int j = 0; j < cols; j++) {
                int len = displayWidth(row.get(j));
                if (len > colWidths[j]) colWidths[j] = len;
            }
        }

        StringBuilder sb = new StringBuilder();

        for (int i = 0; i < table.size(); i++) {
            List<String> row = table.get(i);
            for (int j = 0; j < cols; j++) {
                if (j > 0) sb.append("  ");
                String cell = row.get(j);
                sb.append(padRight(cell, colWidths[j]));
            }
            sb.append("\n");

            if (i == 0 && hasHeaderRow) {
                for (int j = 0; j < cols; j++) {
                    if (j > 0) sb.append("  ");
                    sb.append("-".repeat(colWidths[j]));
                }
                sb.append("\n");
            }
        }

        return sb.toString();
    }

    private int displayWidth(String s) {
        if (s == null) return 0;
        int width = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\t' || c == '\n' || c == '\r') {
                width += 1;
            } else if (Character.codePointAt(s, i) > 0x7F) {
                width += 2;
            } else {
                width += 1;
            }
        }
        return width;
    }

    private String padRight(String s, int width) {
        if (s == null) s = "";
        int displayW = displayWidth(s);
        if (displayW >= width) return s;
        return s + " ".repeat(width - displayW);
    }

    private String snippet(String input, int startPos) {
        if (input == null) return "";
        int effectiveStart = Math.max(0, startPos);
        int end = Math.min(input.length(), effectiveStart + SNIPPET_LIMIT);
        String s = input.substring(effectiveStart, end);
        if (end < input.length()) {
            s = s + "...";
        }
        return s;
    }

    public static int getDefaultMaxInputBytes() {
        return DEFAULT_MAX_INPUT_BYTES;
    }

    public static int getDefaultMaxCellBytes() {
        return DEFAULT_MAX_CELL_BYTES;
    }

    public static int getDefaultMaxRows() {
        return DEFAULT_MAX_ROWS;
    }

    public static int getDefaultMaxColumns() {
        return DEFAULT_MAX_COLUMNS;
    }
}
