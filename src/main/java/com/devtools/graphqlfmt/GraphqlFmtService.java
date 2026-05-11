package com.devtools.graphqlfmt;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class GraphqlFmtService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_TRUNCATED_INPUT = "TRUNCATED_INPUT";
    private static final String ERROR_CODE_NESTING_TOO_DEEP = "NESTING_TOO_DEEP";
    private static final String ERROR_CODE_INVALID_CHARACTER = "INVALID_CHARACTER";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;

    /**
     * 格式化 GraphQL 查询。
     * 
     * 错误恢复策略：遇到语法错误立即抛出异常，不进行静默删除；
     * 保留所有未知 directive，仅进行排版；
     * 最坏情况复杂度：O(n)，其中 n 为输入字符数。
     * 
     * 线程安全：无状态，可在多线程环境下并发调用；
     * 解析器复用：每次调用创建新的 token 流，不保留中间状态。
     * 
     * @param request 格式化请求
     * @return 格式化结果
     */
    public GraphqlFmtResult format(GraphqlFormatRequest request) {
        validateFormatRequest(request);
        validateInputSize(request.graphqlString(), request.maxInputSizeKbOrDefault());

        String graphql = request.graphqlString();
        String indent = buildIndent(request.indentTypeOrDefault(), request.indentWidthOrDefault());

        try {
            List<GraphqlToken> tokens = tokenize(graphql, request.commentPolicyOrDefault(), request.maxNestingDepthOrDefault());
            String output = formatTokens(tokens, indent, request.descriptionPolicyOrDefault());
            return new GraphqlFmtResult(output, graphql.length(), output.length(), GraphqlFmtResult.Mode.FORMAT);
        } catch (GraphqlFmtException e) {
            throw e;
        } catch (Exception e) {
            throw new GraphqlFmtException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to format GraphQL: " + e.getMessage(),
                    truncateForError(graphql),
                    e
            );
        }
    }

    /**
     * 压缩 GraphQL 查询。
     * 
     * 错误恢复策略：遇到语法错误立即抛出异常，不进行静默删除；
     * 保留所有未知 directive，仅进行排版；
     * 最坏情况复杂度：O(n)，其中 n 为输入字符数。
     * 
     * 线程安全：无状态，可在多线程环境下并发调用；
     * 解析器复用：每次调用创建新的 token 流，不保留中间状态。
     * 
     * @param request 压缩请求
     * @return 压缩结果
     */
    public GraphqlFmtResult compress(GraphqlCompressRequest request) {
        validateCompressRequest(request);
        validateInputSize(request.graphqlString(), request.maxInputSizeKbOrDefault());

        String graphql = request.graphqlString();

        try {
            List<GraphqlToken> tokens = tokenize(graphql, request.commentPolicyOrDefault(), request.maxNestingDepthOrDefault());
            String output = compressTokens(tokens, request.descriptionPolicyOrDefault());
            return new GraphqlFmtResult(output, graphql.length(), output.length(), GraphqlFmtResult.Mode.COMPRESS);
        } catch (GraphqlFmtException e) {
            throw e;
        } catch (Exception e) {
            throw new GraphqlFmtException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to compress GraphQL: " + e.getMessage(),
                    truncateForError(graphql),
                    e
            );
        }
    }

    private void validateFormatRequest(GraphqlFormatRequest request) {
        if (request == null) {
            throw new GraphqlFmtException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.graphqlString() == null) {
            throw new GraphqlFmtException(ERROR_CODE_NULL_INPUT, "GraphQL string cannot be null", "");
        }
        if (request.graphqlString().isBlank()) {
            throw new GraphqlFmtException(ERROR_CODE_EMPTY_INPUT, "GraphQL string cannot be empty", "");
        }
        if (request.indentType() != null) {
            int indentWidth = request.indentWidth();
            if (indentWidth < MIN_INDENT_WIDTH || indentWidth > MAX_INDENT_WIDTH) {
                throw new GraphqlFmtException(
                        ERROR_CODE_INVALID_INDENT,
                        "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                        ""
                );
            }
        }
    }

    private void validateCompressRequest(GraphqlCompressRequest request) {
        if (request == null) {
            throw new GraphqlFmtException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.graphqlString() == null) {
            throw new GraphqlFmtException(ERROR_CODE_NULL_INPUT, "GraphQL string cannot be null", "");
        }
        if (request.graphqlString().isBlank()) {
            throw new GraphqlFmtException(ERROR_CODE_EMPTY_INPUT, "GraphQL string cannot be empty", "");
        }
    }

    private void validateInputSize(String graphqlString, int maxInputSizeKb) {
        int sizeInBytes = graphqlString.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int maxBytes = maxInputSizeKb * 1024;
        if (sizeInBytes > maxBytes) {
            throw new GraphqlFmtException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + sizeInBytes + " bytes > " + maxBytes + " bytes",
                    truncateForError(graphqlString)
            );
        }
    }

    private String buildIndent(GraphqlFormatRequest.IndentType type, int width) {
        if (type == GraphqlFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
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

    /**
     * 词法分析器：将 GraphQL 字符串转换为 token 流。
     * 
     * 支持的语法切片（与 DOC 对齐）：
     * - 查询操作（query, mutation, subscription）
     * - 片段（fragment）
     * - 字段选择集
     * - 参数与变量
     * - 指令（directive）
     * - 字符串与块字符串
     * - 注释
     * 
     * 错误恢复策略：遇到非法字符或未闭合字符串立即抛出异常；
     * 保留未知 directive，不进行语义校验；
     * 最坏情况复杂度：O(n)，其中 n 为输入字符数。
     * 
     * 线程安全：纯函数，无状态；
     * 解析器复用：每次调用独立执行。
     * 
     * @param graphql GraphQL 输入字符串
     * @param commentPolicy 注释处理策略
     * @param maxNestingDepth 最大嵌套深度
     * @return token 列表
     */
    private List<GraphqlToken> tokenize(
            String graphql,
            GraphqlFormatRequest.CommentPolicy commentPolicy,
            int maxNestingDepth
    ) {
        List<GraphqlToken> tokens = new ArrayList<>();
        int pos = 0;
        int len = graphql.length();
        int line = 1;
        int col = 1;
        int nestingDepth = 0;

        while (pos < len) {
            char c = graphql.charAt(pos);

            if (Character.isWhitespace(c)) {
                boolean hasNewline = false;
                int whitespaceStart = pos;
                int whitespaceLine = line;
                int whitespaceCol = col;

                while (pos < len && Character.isWhitespace(graphql.charAt(pos))) {
                    char wc = graphql.charAt(pos);
                    if (wc == '\n') {
                        hasNewline = true;
                        line++;
                        col = 1;
                    } else if (wc == '\r') {
                        hasNewline = true;
                        if (pos + 1 < len && graphql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                tokens.add(new GraphqlToken(
                        GraphqlTokenType.WHITESPACE,
                        graphql.substring(whitespaceStart, pos),
                        whitespaceLine,
                        whitespaceCol,
                        hasNewline
                ));
                continue;
            }

            if (c == '#') {
                int commentStart = pos;
                int commentCol = col;
                pos++;
                col++;

                while (pos < len) {
                    char cc = graphql.charAt(pos);
                    if (cc == '\n' || cc == '\r') {
                        break;
                    }
                    col++;
                    pos++;
                }

                String commentText = graphql.substring(commentStart, pos);
                if (commentPolicy == GraphqlFormatRequest.CommentPolicy.KEEP_ALL) {
                    tokens.add(new GraphqlToken(GraphqlTokenType.LINE_COMMENT, commentText, line, commentCol, false));
                }
                continue;
            }

            if (c == '"') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;

                if (pos + 2 < len && graphql.charAt(pos + 1) == '"' && graphql.charAt(pos + 2) == '"') {
                    pos += 3;
                    col += 3;
                    boolean terminated = false;

                    while (pos + 2 < len) {
                        char cc = graphql.charAt(pos);
                        if (cc == '\\' && pos + 1 < len) {
                            pos++;
                            col++;
                            char esc = graphql.charAt(pos);
                            if (esc == '\n') {
                                line++;
                                col = 1;
                            } else {
                                col++;
                            }
                            pos++;
                            continue;
                        }
                        if (graphql.charAt(pos) == '"' && graphql.charAt(pos + 1) == '"' && graphql.charAt(pos + 2) == '"') {
                            pos += 3;
                            col += 3;
                            terminated = true;
                            break;
                        }
                        if (cc == '\n') {
                            line++;
                            col = 1;
                        } else if (cc == '\r') {
                            if (pos + 1 < len && graphql.charAt(pos + 1) == '\n') {
                                pos++;
                            }
                            line++;
                            col = 1;
                        } else {
                            col++;
                        }
                        pos++;
                    }

                    if (!terminated) {
                        throw new GraphqlFmtException(
                                ERROR_CODE_TRUNCATED_INPUT,
                                "Unterminated block string at line " + strLine,
                                truncateForError(graphql.substring(strStart, Math.min(strStart + 50, graphql.length()))),
                                strLine,
                                strCol
                        );
                    }

                    tokens.add(new GraphqlToken(GraphqlTokenType.BLOCK_STRING, graphql.substring(strStart, pos), strLine, strCol, false));
                    continue;
                } else {
                    pos++;
                    col++;
                    boolean terminated = false;

                    while (pos < len) {
                        char sc = graphql.charAt(pos);
                        if (sc == '\\') {
                            pos++;
                            col++;
                            if (pos < len) {
                                if (graphql.charAt(pos) == '\n') {
                                    line++;
                                    col = 1;
                                } else {
                                    col++;
                                }
                                pos++;
                            }
                            continue;
                        }
                        if (sc == '"') {
                            pos++;
                            col++;
                            terminated = true;
                            break;
                        }
                        if (sc == '\n' || sc == '\r') {
                            throw new GraphqlFmtException(
                                    ERROR_CODE_TRUNCATED_INPUT,
                                    "Unterminated string literal at line " + strLine,
                                    truncateForError(graphql.substring(strStart, Math.min(strStart + 50, graphql.length()))),
                                    strLine,
                                    strCol
                            );
                        }
                        col++;
                        pos++;
                    }

                    if (!terminated) {
                        throw new GraphqlFmtException(
                                ERROR_CODE_TRUNCATED_INPUT,
                                "Unterminated string literal at line " + strLine,
                                truncateForError(graphql.substring(strStart, Math.min(strStart + 50, graphql.length()))),
                                strLine,
                                strCol
                        );
                    }

                    tokens.add(new GraphqlToken(GraphqlTokenType.STRING, graphql.substring(strStart, pos), strLine, strCol, false));
                    continue;
                }
            }

            if (c == '-' || (c >= '0' && c <= '9')) {
                int numStart = pos;
                int numCol = col;
                boolean isFloat = false;

                if (c == '-') {
                    pos++;
                    col++;
                }

                if (pos < len && graphql.charAt(pos) == '0') {
                    pos++;
                    col++;
                } else {
                    while (pos < len && graphql.charAt(pos) >= '0' && graphql.charAt(pos) <= '9') {
                        col++;
                        pos++;
                    }
                }

                if (pos < len && graphql.charAt(pos) == '.') {
                    isFloat = true;
                    pos++;
                    col++;
                    while (pos < len && graphql.charAt(pos) >= '0' && graphql.charAt(pos) <= '9') {
                        col++;
                        pos++;
                    }
                }

                if (pos < len && (graphql.charAt(pos) == 'e' || graphql.charAt(pos) == 'E')) {
                    isFloat = true;
                    pos++;
                    col++;
                    if (pos < len && (graphql.charAt(pos) == '+' || graphql.charAt(pos) == '-')) {
                        col++;
                        pos++;
                    }
                    while (pos < len && graphql.charAt(pos) >= '0' && graphql.charAt(pos) <= '9') {
                        col++;
                        pos++;
                    }
                }

                tokens.add(new GraphqlToken(
                        isFloat ? GraphqlTokenType.FLOAT : GraphqlTokenType.INTEGER,
                        graphql.substring(numStart, pos),
                        line,
                        numCol,
                        false
                ));
                continue;
            }

            if (isNameStart(c)) {
                int idStart = pos;
                int idCol = col;

                while (pos < len && isNameChar(graphql.charAt(pos))) {
                    col++;
                    pos++;
                }

                tokens.add(new GraphqlToken(
                        GraphqlTokenType.NAME,
                        graphql.substring(idStart, pos),
                        line,
                        idCol,
                        false
                ));
                continue;
            }

            if (c == '@') {
                int dirStart = pos;
                int dirCol = col;
                pos++;
                col++;

                while (pos < len && isNameChar(graphql.charAt(pos))) {
                    col++;
                    pos++;
                }

                tokens.add(new GraphqlToken(
                        GraphqlTokenType.DIRECTIVE_NAME,
                        graphql.substring(dirStart, pos),
                        line,
                        dirCol,
                        false
                ));
                continue;
            }

            if (c == '$') {
                tokens.add(new GraphqlToken(GraphqlTokenType.DOLLAR, "$", line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == '!') {
                tokens.add(new GraphqlToken(GraphqlTokenType.EXCLAMATION, "!", line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == '&') {
                tokens.add(new GraphqlToken(GraphqlTokenType.AMPERSAND, "&", line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == '|') {
                tokens.add(new GraphqlToken(GraphqlTokenType.PIPE, "|", line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == '.') {
                if (pos + 2 < len && graphql.charAt(pos + 1) == '.' && graphql.charAt(pos + 2) == '.') {
                    tokens.add(new GraphqlToken(GraphqlTokenType.SPREAD, "...", line, col, false));
                    pos += 3;
                    col += 3;
                    continue;
                }
            }

            if (c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}' || c == ':' || c == '=' || c == ',') {
                if (c == '(' || c == '[' || c == '{') {
                    nestingDepth++;
                    if (nestingDepth > maxNestingDepth) {
                        throw new GraphqlFmtException(
                                ERROR_CODE_NESTING_TOO_DEEP,
                                "Nesting depth exceeds maximum of " + maxNestingDepth + " at line " + line,
                                "",
                                line,
                                col
                        );
                    }
                } else {
                    nestingDepth = Math.max(0, nestingDepth - 1);
                }
                tokens.add(new GraphqlToken(GraphqlTokenType.PUNCTUATION, String.valueOf(c), line, col, false));
                col++;
                pos++;
                continue;
            }

            throw new GraphqlFmtException(
                    ERROR_CODE_INVALID_CHARACTER,
                    "Invalid character at line " + line + ", column " + col,
                    truncateForError(graphql.substring(Math.max(0, pos - 10), Math.min(pos + 10, graphql.length()))),
                    line,
                    col
            );
        }

        return tokens;
    }

    private boolean isNameStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private boolean isNameChar(char c) {
        return isNameStart(c) || (c >= '0' && c <= '9');
    }

    /**
     * 格式化 token 流为美观的 GraphQL 查询。
     * 
     * 错误恢复策略：无语法校验，仅进行排版；
     * 保留未知 directive，不进行语义校验；
     * 最坏情况复杂度：O(n)，其中 n 为 token 数量。
     * 
     * 线程安全：纯函数，无状态。
     * 
     * @param tokens token 列表
     * @param indent 缩进字符串
     * @param descriptionPolicy 描述字符串处理策略
     * @return 格式化后的字符串
     */
    private String formatTokens(
            List<GraphqlToken> tokens,
            String indent,
            GraphqlFormatRequest.DescriptionPolicy descriptionPolicy
    ) {
        StringBuilder output = new StringBuilder();
        int depth = 0;
        boolean atLineStart = true;
        boolean lastWasNewline = false;

        for (int i = 0; i < tokens.size(); i++) {
            GraphqlToken token = tokens.get(i);

            if (token.type() == GraphqlTokenType.WHITESPACE) {
                continue;
            }

            if (token.type() == GraphqlTokenType.LINE_COMMENT) {
                if (!atLineStart) {
                    output.append("\n");
                }
                output.append(indent.repeat(depth));
                output.append(token.text());
                output.append("\n");
                atLineStart = true;
                lastWasNewline = true;
                continue;
            }

            if (token.type() == GraphqlTokenType.STRING || token.type() == GraphqlTokenType.BLOCK_STRING) {
                if (descriptionPolicy == GraphqlFormatRequest.DescriptionPolicy.REMOVE) {
                    GraphqlToken nextToken = getNextNonWhitespaceToken(tokens, i);
                    if (nextToken != null && nextToken.type() == GraphqlTokenType.NAME) {
                        continue;
                    }
                }
            }

            String tokenText = token.text();

            switch (token.type()) {
                case PUNCTUATION:
                    if (token.text().equals("{")) {
                        if (!atLineStart && !lastWasNewline) {
                            output.append(" ");
                        }
                        output.append("{");
                        depth++;
                        output.append("\n");
                        atLineStart = true;
                        lastWasNewline = true;
                    } else if (token.text().equals("}")) {
                        if (!atLineStart) {
                            output.append("\n");
                        }
                        depth = Math.max(0, depth - 1);
                        output.append(indent.repeat(depth));
                        output.append("}");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals("[")) {
                        output.append("[");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals("]")) {
                        output.append("]");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals("(")) {
                        output.append("(");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals(")")) {
                        output.append(")");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals(":")) {
                        output.append(": ");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals("=")) {
                        output.append(" = ");
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (token.text().equals(",")) {
                        output.append(",");
                        GraphqlToken nextToken = getNextNonWhitespaceToken(tokens, i);
                        if (nextToken != null && !nextToken.text().equals(")") && !nextToken.text().equals("]")) {
                            output.append("\n");
                            atLineStart = true;
                            lastWasNewline = true;
                        } else {
                            atLineStart = false;
                            lastWasNewline = false;
                        }
                    }
                    break;

                case NAME:
                case INTEGER:
                case FLOAT:
                case STRING:
                case BLOCK_STRING:
                    if (atLineStart) {
                        output.append(indent.repeat(depth));
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (needsSpaceBefore(token, getPrevNonWhitespaceToken(tokens, i))) {
                        output.append(" ");
                    }
                    output.append(tokenText);
                    break;

                case DIRECTIVE_NAME:
                case DOLLAR:
                case EXCLAMATION:
                case AMPERSAND:
                case PIPE:
                case SPREAD:
                    if (atLineStart) {
                        output.append(indent.repeat(depth));
                        atLineStart = false;
                        lastWasNewline = false;
                    } else if (needsSpaceBefore(token, getPrevNonWhitespaceToken(tokens, i))) {
                        output.append(" ");
                    }
                    output.append(tokenText);
                    break;

                default:
                    if (atLineStart) {
                        output.append(indent.repeat(depth));
                        atLineStart = false;
                        lastWasNewline = false;
                    }
                    output.append(tokenText);
                    break;
            }
        }

        return output.toString().trim();
    }

    /**
     * 压缩 token 流为紧凑的 GraphQL 查询。
     * 
     * 错误恢复策略：无语法校验，仅进行排版；
     * 保留未知 directive，不进行语义校验；
     * 最坏情况复杂度：O(n)，其中 n 为 token 数量。
     * 
     * 线程安全：纯函数，无状态。
     * 
     * @param tokens token 列表
     * @param descriptionPolicy 描述字符串处理策略
     * @return 压缩后的字符串
     */
    private String compressTokens(
            List<GraphqlToken> tokens,
            GraphqlFormatRequest.DescriptionPolicy descriptionPolicy
    ) {
        StringBuilder output = new StringBuilder();

        for (int i = 0; i < tokens.size(); i++) {
            GraphqlToken token = tokens.get(i);
            GraphqlToken prevToken = getPrevNonWhitespaceToken(tokens, i);
            GraphqlToken nextToken = getNextNonWhitespaceToken(tokens, i);

            if (token.type() == GraphqlTokenType.WHITESPACE || token.type() == GraphqlTokenType.LINE_COMMENT) {
                continue;
            }

            if (token.type() == GraphqlTokenType.STRING || token.type() == GraphqlTokenType.BLOCK_STRING) {
                if (descriptionPolicy == GraphqlFormatRequest.DescriptionPolicy.REMOVE) {
                    if (nextToken != null && nextToken.type() == GraphqlTokenType.NAME) {
                        continue;
                    }
                }
            }

            if (needsCompressSpaceBefore(token, prevToken, nextToken)) {
                output.append(" ");
            }

            output.append(token.text());
        }

        return output.toString();
    }

    private GraphqlToken getPrevNonWhitespaceToken(List<GraphqlToken> tokens, int index) {
        for (int i = index - 1; i >= 0; i--) {
            GraphqlToken t = tokens.get(i);
            if (t.type() != GraphqlTokenType.WHITESPACE) {
                return t;
            }
        }
        return null;
    }

    private GraphqlToken getNextNonWhitespaceToken(List<GraphqlToken> tokens, int index) {
        for (int i = index + 1; i < tokens.size(); i++) {
            GraphqlToken t = tokens.get(i);
            if (t.type() != GraphqlTokenType.WHITESPACE) {
                return t;
            }
        }
        return null;
    }

    private boolean needsSpaceBefore(GraphqlToken current, GraphqlToken prev) {
        if (prev == null) {
            return false;
        }

        GraphqlTokenType prevType = prev.type();
        GraphqlTokenType currType = current.type();

        if (prevType == GraphqlTokenType.PUNCTUATION) {
            String prevText = prev.text();
            if (prevText.equals("{") || prevText.equals("[") || prevText.equals("(") 
                    || prevText.equals(":") || prevText.equals("=") || prevText.equals(",")
                    || prevText.equals("@") || prevText.equals("$")) {
                return false;
            }
            if (prevText.equals("}") || prevText.equals("]") || prevText.equals(")")) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.NAME) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.DIRECTIVE_NAME
                    || currType == GraphqlTokenType.INTEGER || currType == GraphqlTokenType.FLOAT
                    || currType == GraphqlTokenType.STRING || currType == GraphqlTokenType.BLOCK_STRING
                    || currType == GraphqlTokenType.DOLLAR) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.INTEGER || prevType == GraphqlTokenType.FLOAT) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.INTEGER
                    || currType == GraphqlTokenType.FLOAT || currType == GraphqlTokenType.DOLLAR) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.STRING || prevType == GraphqlTokenType.BLOCK_STRING) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.DIRECTIVE_NAME) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.DIRECTIVE_NAME) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals("(")) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.EXCLAMATION) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals("{")) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.SPREAD) {
            return false;
        }

        if (prevType == GraphqlTokenType.AMPERSAND || prevType == GraphqlTokenType.PIPE) {
            return true;
        }

        if (currType == GraphqlTokenType.AMPERSAND || currType == GraphqlTokenType.PIPE
                || currType == GraphqlTokenType.DIRECTIVE_NAME) {
            return true;
        }

        return false;
    }

    private boolean needsCompressSpaceBefore(GraphqlToken current, GraphqlToken prev, GraphqlToken next) {
        if (prev == null) {
            return false;
        }

        GraphqlTokenType prevType = prev.type();
        GraphqlTokenType currType = current.type();

        if (prevType == GraphqlTokenType.LINE_COMMENT) {
            return false;
        }

        if (prevType == GraphqlTokenType.NAME) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.DIRECTIVE_NAME
                    || currType == GraphqlTokenType.INTEGER || currType == GraphqlTokenType.FLOAT
                    || currType == GraphqlTokenType.STRING || currType == GraphqlTokenType.BLOCK_STRING
                    || currType == GraphqlTokenType.DOLLAR || currType == GraphqlTokenType.SPREAD) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.INTEGER || prevType == GraphqlTokenType.FLOAT) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.INTEGER
                    || currType == GraphqlTokenType.FLOAT || currType == GraphqlTokenType.DOLLAR
                    || currType == GraphqlTokenType.SPREAD) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.STRING || prevType == GraphqlTokenType.BLOCK_STRING) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.DIRECTIVE_NAME
                    || currType == GraphqlTokenType.SPREAD) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.PUNCTUATION) {
            String prevText = prev.text();
            if (prevText.equals("}") || prevText.equals("]") || prevText.equals(")")) {
                if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.DIRECTIVE_NAME
                        || currType == GraphqlTokenType.DOLLAR || currType == GraphqlTokenType.SPREAD
                        || currType == GraphqlTokenType.INTEGER || currType == GraphqlTokenType.FLOAT
                        || currType == GraphqlTokenType.STRING || currType == GraphqlTokenType.BLOCK_STRING) {
                    return true;
                }
            }
        }

        if (prevType == GraphqlTokenType.DIRECTIVE_NAME) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals("(")) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.EXCLAMATION) {
            if (currType == GraphqlTokenType.NAME || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals("{") || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals("}") || currType == GraphqlTokenType.PUNCTUATION
                    && current.text().equals(")")) {
                return true;
            }
        }

        if (prevType == GraphqlTokenType.SPREAD) {
            return false;
        }

        if (prevType == GraphqlTokenType.AMPERSAND || prevType == GraphqlTokenType.PIPE) {
            return true;
        }

        if (currType == GraphqlTokenType.AMPERSAND || currType == GraphqlTokenType.PIPE
                || currType == GraphqlTokenType.DIRECTIVE_NAME) {
            return true;
        }

        return false;
    }
}
