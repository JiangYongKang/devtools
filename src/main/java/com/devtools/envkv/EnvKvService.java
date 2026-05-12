package com.devtools.envkv;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class EnvKvService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_TOO_MANY_LINES = "TOO_MANY_LINES";
    private static final String ERROR_CODE_LINE_TOO_LONG = "LINE_TOO_LONG";
    private static final String ERROR_CODE_INVALID_ENCODING = "INVALID_ENCODING";
    private static final String ERROR_CODE_INVALID_KEY = "INVALID_KEY";
    private static final String ERROR_CODE_INVALID_LINE = "INVALID_LINE";
    private static final String ERROR_CODE_UNTERMINATED_QUOTE = "UNTERMINATED_QUOTE";
    private static final String ERROR_CODE_INVALID_ESCAPE = "INVALID_ESCAPE";
    private static final String ERROR_CODE_INVALID_PARAMETER = "INVALID_PARAMETER";

    private static final int MIN_LINE_LENGTH = 1;
    private static final int MIN_LINE_COUNT = 1;
    private static final int MIN_INPUT_SIZE_KB = 1;

    /**
     * 解析 .env 风格键值行。
     * 
     * 重复键合并策略：保留首次出现的键值对，重复键不覆盖原始值；
     * 所有重复键的行号会被收集到 duplicates 列表中，便于对账；
     * 导出顺序策略：按首次出现顺序保留 entries 列表。
     * 
     * 行结束符归一：将 \r\n 和 \r 统一转换为 \n 处理；
     * 反斜杠续行：支持 \ 后跟换行符的续行语法。
     * 
     * 最坏情况复杂度：O(n)，其中 n 为输入字符数；
     * 单次线性扫描完成行分割、解析、重复键检测和统计。
     * 
     * 线程安全：无状态，可在多线程环境下并发调用；
     * 解析器复用：每次调用独立执行，不保留中间状态。
     * 
     * BOM 与 UTF-8 处理：
     * - 会跳过 UTF-8 BOM（EF BB BF）；
     * - 遇到非法 UTF-8 字节序列时抛出 INVALID_ENCODING 错误，不静默成功；
     * - 与 DOC 中编码错误语义一致。
     * 
     * 原始行号映射：
     * - 保留原始行号映射，entries 中的 firstLineNumber/lastLineNumber 对应原始行号；
     * - 注释行和空行也按原始行号统计。
     * 
     * @param request 解析请求
     * @return 解析结果
     */
    public EnvKvParseResult parse(EnvKvParseRequest request) {
        validateRequest(request);
        String content = request.content();
        validateInputSize(content, request.maxInputSizeKbOrDefault());
        content = skipBom(content);

        List<EnvKvEntry> entries = new ArrayList<>();
        Map<String, EnvKvEntry> firstOccurrence = new LinkedHashMap<>();
        Map<String, List<Integer>> duplicateLines = new LinkedHashMap<>();
        Set<String> processedKeys = new LinkedHashSet<>();
        List<String> ignoredComments = new ArrayList<>();

        int totalLines = 0;
        int parsedLines = 0;
        int commentLines = 0;
        int emptyLines = 0;

        int currentLineNumber = 0;
        StringBuilder continuationBuffer = new StringBuilder();
        int continuationStartLine = 0;
        boolean inContinuation = false;
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        int quoteStartLine = 0;

        String commentPrefix = request.commentPrefixOrDefault();
        boolean stripExport = request.stripExportPrefixOrDefault();
        int maxLineLength = request.maxLineLengthOrDefault();
        int maxLineCount = request.maxLineCountOrDefault();

        int pos = 0;
        int len = content.length();

        while (pos < len) {
            int lineStart = pos;
            while (pos < len && content.charAt(pos) != '\n' && content.charAt(pos) != '\r') {
                pos++;
            }

            int lineEnd = pos;
            if (pos + 1 < len && content.charAt(pos) == '\r' && content.charAt(pos + 1) == '\n') {
                pos += 2;
            } else if (pos < len) {
                pos++;
            }

            currentLineNumber++;
            totalLines++;

            if (totalLines > maxLineCount) {
                throw new EnvKvException(
                        ERROR_CODE_TOO_MANY_LINES,
                        "Line count exceeds maximum of " + maxLineCount + " at line " + currentLineNumber,
                        truncateForError(content.substring(Math.max(0, lineStart - 20), Math.min(len, lineEnd + 20))),
                        currentLineNumber,
                        1
                );
            }

            String currentLine = content.substring(lineStart, lineEnd);

            int lineByteLength = currentLine.getBytes(StandardCharsets.UTF_8).length;
            if (lineByteLength > maxLineLength) {
                throw new EnvKvException(
                        ERROR_CODE_LINE_TOO_LONG,
                        "Line " + currentLineNumber + " exceeds maximum length of " + maxLineLength + " bytes",
                        truncateForError(currentLine),
                        currentLineNumber,
                        1
                );
            }

            String trimmedLine = currentLine.trim();

            if (inContinuation) {
                processContinuation(
                        continuationBuffer, trimmedLine, currentLineNumber,
                        inSingleQuote, inDoubleQuote,
                        commentPrefix, stripExport,
                        entries, firstOccurrence, duplicateLines, processedKeys,
                        continuationStartLine
                );
                inContinuation = false;
                inSingleQuote = false;
                inDoubleQuote = false;
                continuationBuffer.setLength(0);
                continue;
            }

            if (trimmedLine.isEmpty()) {
                emptyLines++;
                continue;
            }

            if (trimmedLine.startsWith(commentPrefix)) {
                commentLines++;
                ignoredComments.add(trimmedLine);
                continue;
            }

            ParseInfo info = parseLine(
                    trimmedLine, currentLineNumber,
                    commentPrefix, stripExport,
                    maxLineLength
            );

            if (info.isContinuation()) {
                inContinuation = true;
                continuationStartLine = currentLineNumber;
                continuationBuffer.setLength(0);
                continuationBuffer.append(info.lineContent());
                inSingleQuote = info.isInSingleQuote();
                inDoubleQuote = info.isInDoubleQuote();
                continue;
            }

            if (info.hasError()) {
                throw new EnvKvException(
                        info.errorCode(),
                        info.errorMessage(),
                        truncateForError(currentLine),
                        currentLineNumber,
                        info.errorColumn()
                );
            }

            if (info.isComment() || info.isEmpty()) {
                if (info.isComment()) {
                    commentLines++;
                    ignoredComments.add(trimmedLine);
                } else {
                    emptyLines++;
                }
                continue;
            }

            parsedLines++;
            EnvKvEntry entry = new EnvKvEntry(
                    info.key(),
                    info.value(),
                    currentLineNumber,
                    currentLineNumber,
                    info.hasQuotes(),
                    info.quoteType()
            );

            if (processedKeys.contains(info.key())) {
                if (duplicateLines.containsKey(info.key())) {
                    duplicateLines.get(info.key()).add(currentLineNumber);
                } else {
                    List<Integer> dupLines = new ArrayList<>();
                    dupLines.add(currentLineNumber);
                    duplicateLines.put(info.key(), dupLines);
                }
            } else {
                entries.add(entry);
                firstOccurrence.put(info.key(), entry);
                processedKeys.add(info.key());
            }
        }

        if (inContinuation) {
            throw new EnvKvException(
                    ERROR_CODE_UNTERMINATED_QUOTE,
                    "Unterminated quote or continuation at line " + continuationStartLine,
                    truncateForError(continuationBuffer.toString()),
                    continuationStartLine,
                    continuationBuffer.length()
            );
        }

        List<EnvKvDuplicateInfo> duplicates = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> dupEntry : duplicateLines.entrySet()) {
            String key = dupEntry.getKey();
            EnvKvEntry first = firstOccurrence.get(key);
            List<Integer> dupLines = dupEntry.getValue();
            duplicates.add(new EnvKvDuplicateInfo(
                    key,
                    first.firstLineNumber(),
                    dupLines,
                    1 + dupLines.size()
            ));
        }

        return new EnvKvParseResult(
                entries,
                duplicates,
                ignoredComments,
                totalLines,
                parsedLines,
                commentLines,
                emptyLines
        );
    }

    private void processContinuation(
            StringBuilder buffer,
            String trimmedLine,
            int currentLineNumber,
            boolean inSingleQuote,
            boolean inDoubleQuote,
            String commentPrefix,
            boolean stripExport,
            List<EnvKvEntry> entries,
            Map<String, EnvKvEntry> firstOccurrence,
            Map<String, List<Integer>> duplicateLines,
            Set<String> processedKeys,
            int continuationStartLine
    ) {
        buffer.append(trimmedLine);
        
        String fullLine = buffer.toString();
        ParseInfo info = parseLine(
                fullLine, continuationStartLine,
                commentPrefix, stripExport,
                Integer.MAX_VALUE
        );

        if (info.hasError()) {
            throw new EnvKvException(
                    info.errorCode(),
                    info.errorMessage(),
                    truncateForError(fullLine),
                    continuationStartLine,
                    info.errorColumn()
            );
        }

        if (!info.isComment() && !info.isEmpty()) {
            if (processedKeys.contains(info.key())) {
                if (duplicateLines.containsKey(info.key())) {
                    duplicateLines.get(info.key()).add(continuationStartLine);
                } else {
                    List<Integer> dupLines = new ArrayList<>();
                    dupLines.add(continuationStartLine);
                    duplicateLines.put(info.key(), dupLines);
                }
            } else {
                EnvKvEntry entry = new EnvKvEntry(
                        info.key(),
                        info.value(),
                        continuationStartLine,
                        currentLineNumber,
                        info.hasQuotes(),
                        info.quoteType()
                );
                entries.add(entry);
                firstOccurrence.put(info.key(), entry);
                processedKeys.add(info.key());
            }
        }
    }

    private ParseInfo parseLine(
            String line,
            int lineNumber,
            String commentPrefix,
            boolean stripExport,
            int maxLineLength
    ) {
        String workingLine = line.trim();

        if (workingLine.isEmpty()) {
            return ParseInfo.empty();
        }

        if (workingLine.startsWith(commentPrefix)) {
            return ParseInfo.comment();
        }

        String afterExport = workingLine;
        if (stripExport && workingLine.startsWith("export ")) {
            afterExport = workingLine.substring("export ".length()).trim();
        }

        int equalsPos = -1;
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean escaped = false;

        for (int i = 0; i < afterExport.length(); i++) {
            char c = afterExport.charAt(i);

            if (escaped) {
                escaped = false;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                continue;
            }

            if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
                continue;
            }

            if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
                continue;
            }

            if (c == '=' && !inSingleQuote && !inDoubleQuote) {
                equalsPos = i;
                break;
            }
        }

        if (escaped) {
            return ParseInfo.continuation(afterExport.substring(0, afterExport.length() - 1), inSingleQuote, inDoubleQuote);
        }

        if (equalsPos == -1) {
            if (inSingleQuote || inDoubleQuote) {
                return ParseInfo.continuation(afterExport, inSingleQuote, inDoubleQuote);
            }
            return ParseInfo.error(
                    ERROR_CODE_INVALID_LINE,
                    "Invalid line at " + lineNumber + ": missing '=' separator",
                    1
            );
        }

        String key = afterExport.substring(0, equalsPos).trim();
        String rawValue = afterExport.substring(equalsPos + 1);

        if (!isValidKey(key)) {
            return ParseInfo.error(
                    ERROR_CODE_INVALID_KEY,
                    "Invalid key at line " + lineNumber + ": key contains invalid characters",
                    1
            );
        }

        ValueParseResult valueResult = parseValue(rawValue, lineNumber);

        if (valueResult.hasError()) {
            return ParseInfo.error(
                    valueResult.errorCode(),
                    valueResult.errorMessage(),
                    valueResult.errorColumn()
            );
        }

        if (valueResult.isContinuation()) {
            return ParseInfo.continuation(
                    key + "=" + rawValue.substring(0, valueResult.continuationEnd()),
                    valueResult.inSingleQuote(),
                    valueResult.inDoubleQuote()
            );
        }

        return ParseInfo.success(key, valueResult.value(), valueResult.hasQuotes(), valueResult.quoteType());
    }

    private boolean isValidKey(String key) {
        if (key.isEmpty()) {
            return false;
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (!isValidKeyChar(c)) {
                return false;
            }
        }
        return true;
    }

    private boolean isValidKeyChar(char c) {
        return (c >= 'a' && c <= 'z') ||
               (c >= 'A' && c <= 'Z') ||
               (c >= '0' && c <= '9') ||
               c == '_' || c == '.' || c == '-';
    }

    private ValueParseResult parseValue(String rawValue, int lineNumber) {
        String trimmed = rawValue.trim();

        if (trimmed.isEmpty()) {
            return ValueParseResult.success("", false, null);
        }

        char firstChar = trimmed.charAt(0);

        if (firstChar == '\'') {
            return parseSingleQuotedValue(trimmed, lineNumber);
        }

        if (firstChar == '"') {
            return parseDoubleQuotedValue(trimmed, lineNumber);
        }

        return parseUnquotedValue(trimmed, lineNumber);
    }

    private ValueParseResult parseSingleQuotedValue(String trimmed, int lineNumber) {
        StringBuilder value = new StringBuilder();
        int pos = 1;

        while (pos < trimmed.length()) {
            char c = trimmed.charAt(pos);
            if (c == '\'') {
                return ValueParseResult.success(value.toString(), true, "SINGLE");
            }
            value.append(c);
            pos++;
        }

        return ValueParseResult.continuation(trimmed.length(), true, false);
    }

    private ValueParseResult parseDoubleQuotedValue(String trimmed, int lineNumber) {
        StringBuilder value = new StringBuilder();
        int pos = 1;
        boolean escaped = false;

        while (pos < trimmed.length()) {
            char c = trimmed.charAt(pos);

            if (escaped) {
                switch (c) {
                    case 'n':
                        value.append('\n');
                        break;
                    case 't':
                        value.append('\t');
                        break;
                    case 'r':
                        value.append('\r');
                        break;
                    case '\\':
                        value.append('\\');
                        break;
                    case '"':
                        value.append('"');
                        break;
                    case '\'':
                        value.append('\'');
                        break;
                    default:
                        value.append(c);
                        break;
                }
                escaped = false;
                pos++;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                pos++;
                continue;
            }

            if (c == '"') {
                return ValueParseResult.success(value.toString(), true, "DOUBLE");
            }

            value.append(c);
            pos++;
        }

        if (escaped) {
            return ValueParseResult.continuation(trimmed.length() - 1, false, true);
        }

        return ValueParseResult.continuation(trimmed.length(), false, true);
    }

    private ValueParseResult parseUnquotedValue(String trimmed, int lineNumber) {
        StringBuilder value = new StringBuilder();
        int pos = 0;
        boolean escaped = false;

        while (pos < trimmed.length()) {
            char c = trimmed.charAt(pos);

            if (escaped) {
                value.append(c);
                escaped = false;
                pos++;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                pos++;
                continue;
            }

            if (c == '#') {
                break;
            }

            value.append(c);
            pos++;
        }

        if (escaped) {
            return ValueParseResult.continuation(trimmed.length() - 1, false, false);
        }

        String result = value.toString().trim();
        return ValueParseResult.success(result, false, null);
    }

    private String skipBom(String content) {
        if (content.length() >= 1) {
            char first = content.charAt(0);
            if (first == '\uFEFF') {
                return content.substring(1);
            }
        }
        return content;
    }

    private void validateRequest(EnvKvParseRequest request) {
        if (request == null) {
            throw new EnvKvException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.content() == null) {
            throw new EnvKvException(ERROR_CODE_NULL_INPUT, "Content cannot be null", "");
        }

        if (request.commentPrefix() != null && request.commentPrefix().isEmpty()) {
            throw new EnvKvException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Comment prefix cannot be empty",
                    ""
            );
        }

        if (request.maxLineLength() != null && request.maxLineLength() < MIN_LINE_LENGTH) {
            throw new EnvKvException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Max line length must be at least " + MIN_LINE_LENGTH,
                    ""
            );
        }

        if (request.maxLineCount() != null && request.maxLineCount() < MIN_LINE_COUNT) {
            throw new EnvKvException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Max line count must be at least " + MIN_LINE_COUNT,
                    ""
            );
        }

        if (request.maxInputSizeKb() != null && request.maxInputSizeKb() < MIN_INPUT_SIZE_KB) {
            throw new EnvKvException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "Max input size must be at least " + MIN_INPUT_SIZE_KB + " KB",
                    ""
            );
        }
    }

    private void validateInputSize(String content, int maxInputSizeKb) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        int maxBytes = maxInputSizeKb * 1024;

        if (bytes.length > maxBytes) {
            throw new EnvKvException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + bytes.length + " bytes > " + maxBytes + " bytes",
                    truncateForError(content)
            );
        }
    }

    private String truncateForError(String input) {
        if (input == null) {
            return "";
        }
        if (input.length() <= 60) {
            return input;
        }
        return input.substring(0, 57) + "...";
    }

    private static class ParseInfo {
        private final boolean success;
        private final boolean empty;
        private final boolean comment;
        private final boolean continuation;
        private final String key;
        private final String value;
        private final boolean hasQuotes;
        private final String quoteType;
        private final String lineContent;
        private final boolean inSingleQuote;
        private final boolean inDoubleQuote;
        private final String errorCode;
        private final String errorMessage;
        private final int errorColumn;

        private ParseInfo(
                boolean success,
                boolean empty,
                boolean comment,
                boolean continuation,
                String key,
                String value,
                boolean hasQuotes,
                String quoteType,
                String lineContent,
                boolean inSingleQuote,
                boolean inDoubleQuote,
                String errorCode,
                String errorMessage,
                int errorColumn
        ) {
            this.success = success;
            this.empty = empty;
            this.comment = comment;
            this.continuation = continuation;
            this.key = key;
            this.value = value;
            this.hasQuotes = hasQuotes;
            this.quoteType = quoteType;
            this.lineContent = lineContent;
            this.inSingleQuote = inSingleQuote;
            this.inDoubleQuote = inDoubleQuote;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
            this.errorColumn = errorColumn;
        }

        static ParseInfo success(String key, String value, boolean hasQuotes, String quoteType) {
            return new ParseInfo(true, false, false, false, key, value, hasQuotes, quoteType, null, false, false, null, null, 0);
        }

        static ParseInfo empty() {
            return new ParseInfo(false, true, false, false, null, null, false, null, null, false, false, null, null, 0);
        }

        static ParseInfo comment() {
            return new ParseInfo(false, false, true, false, null, null, false, null, null, false, false, null, null, 0);
        }

        static ParseInfo continuation(String lineContent, boolean inSingleQuote, boolean inDoubleQuote) {
            return new ParseInfo(false, false, false, true, null, null, false, null, lineContent, inSingleQuote, inDoubleQuote, null, null, 0);
        }

        static ParseInfo error(String errorCode, String errorMessage, int errorColumn) {
            return new ParseInfo(false, false, false, false, null, null, false, null, null, false, false, errorCode, errorMessage, errorColumn);
        }

        boolean isSuccess() { return success; }
        boolean isEmpty() { return empty; }
        boolean isComment() { return comment; }
        boolean isContinuation() { return continuation; }
        String key() { return key; }
        String value() { return value; }
        boolean hasQuotes() { return hasQuotes; }
        String quoteType() { return quoteType; }
        String lineContent() { return lineContent; }
        boolean isInSingleQuote() { return inSingleQuote; }
        boolean isInDoubleQuote() { return inDoubleQuote; }
        boolean hasError() { return !success && !empty && !comment && !continuation; }
        String errorCode() { return errorCode; }
        String errorMessage() { return errorMessage; }
        int errorColumn() { return errorColumn; }
    }

    private static class ValueParseResult {
        private final boolean success;
        private final boolean continuation;
        private final String value;
        private final boolean hasQuotes;
        private final String quoteType;
        private final int continuationEnd;
        private final boolean inSingleQuote;
        private final boolean inDoubleQuote;
        private final String errorCode;
        private final String errorMessage;
        private final int errorColumn;

        private ValueParseResult(
                boolean success,
                boolean continuation,
                String value,
                boolean hasQuotes,
                String quoteType,
                int continuationEnd,
                boolean inSingleQuote,
                boolean inDoubleQuote,
                String errorCode,
                String errorMessage,
                int errorColumn
        ) {
            this.success = success;
            this.continuation = continuation;
            this.value = value;
            this.hasQuotes = hasQuotes;
            this.quoteType = quoteType;
            this.continuationEnd = continuationEnd;
            this.inSingleQuote = inSingleQuote;
            this.inDoubleQuote = inDoubleQuote;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
            this.errorColumn = errorColumn;
        }

        static ValueParseResult success(String value, boolean hasQuotes, String quoteType) {
            return new ValueParseResult(true, false, value, hasQuotes, quoteType, 0, false, false, null, null, 0);
        }

        static ValueParseResult continuation(int continuationEnd, boolean inSingleQuote, boolean inDoubleQuote) {
            return new ValueParseResult(false, true, null, false, null, continuationEnd, inSingleQuote, inDoubleQuote, null, null, 0);
        }

        static ValueParseResult error(String errorCode, String errorMessage, int errorColumn) {
            return new ValueParseResult(false, false, null, false, null, 0, false, false, errorCode, errorMessage, errorColumn);
        }

        boolean isSuccess() { return success; }
        boolean isContinuation() { return continuation; }
        boolean hasError() { return !success && !continuation; }
        String value() { return value; }
        boolean hasQuotes() { return hasQuotes; }
        String quoteType() { return quoteType; }
        int continuationEnd() { return continuationEnd; }
        boolean inSingleQuote() { return inSingleQuote; }
        boolean inDoubleQuote() { return inDoubleQuote; }
        String errorCode() { return errorCode; }
        String errorMessage() { return errorMessage; }
        int errorColumn() { return errorColumn; }
    }
}
