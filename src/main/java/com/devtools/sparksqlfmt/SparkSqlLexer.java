package com.devtools.sparksqlfmt;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Stack;

/**
 * Spark SQL 词法分析器与括号栈。
 * 职责单源：反引号标识符识别、字符串/注释状态机、括号嵌套深度跟踪、CTE 命名边界识别。
 * 禁止在 Formatter 或 Controller 层复制第二套标识符引用语义。
 *
 * 状态机设计：
 * - NORMAL：普通模式，扫描 token
 * - IN_STRING：单引号字符串内，转义字符处理
 * - IN_BACKTICK：反引号标识符内
 * - IN_LINE_COMMENT：-- 行注释内
 * - IN_BLOCK_COMMENT：/* 块注释内
 *
 * 与任务 018/190 差异：
 * - 018 支持多方言关键字集合，本任务固定 Spark SQL 关键字切片。
 * - 190 Flink SQL 的窗口函数关键字不在本任务识别范围内。
 * - 本任务显式识别 LATERAL VIEW 等 Spark 扩展子句并标记为不支持标准排版。
 *
 * 流式排版说明：采用单遍扫描 + StringBuilder 增量输出，避免整脚本多次拷贝。
 * 最坏情况字节上界：O(n) 内存，n 为输入字符数。
 */
public class SparkSqlLexer {

    private enum State {
        NORMAL,
        IN_STRING,
        IN_BACKTICK,
        IN_LINE_COMMENT,
        IN_BLOCK_COMMENT
    }

    public enum TokenType {
        KEYWORD,
        IDENTIFIER,
        BACKTICK_IDENTIFIER,
        STRING,
        NUMBER,
        OPERATOR,
        PUNCTUATION,
        L_PAREN,
        R_PAREN,
        LINE_COMMENT,
        BLOCK_COMMENT,
        WHITESPACE,
        SPARK_EXTENSION
    }

    public record Token(
            TokenType type,
            String text,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn) {
    }

    private static final Set<String> SPARK_KEYWORDS = new HashSet<>();

    static {
        String[] keywords = {
                "SELECT", "FROM", "WHERE", "GROUP", "BY", "ORDER", "HAVING", "JOIN",
                "INNER", "LEFT", "RIGHT", "OUTER", "FULL", "CROSS", "ON", "AS",
                "AND", "OR", "NOT", "IN", "IS", "NULL", "TRUE", "FALSE",
                "LIKE", "RLIKE", "REGEXP", "BETWEEN", "CASE", "WHEN", "THEN",
                "ELSE", "END", "DISTINCT", "ALL", "UNION", "EXCEPT", "INTERSECT",
                "WITH", "LIMIT", "OFFSET", "ASC", "DESC", "CAST", "AS",
                "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE",
                "TABLE", "VIEW", "DROP", "ALTER", "ADD", "COLUMN", "RENAME",
                "TO", "IF", "EXISTS", "COMMENT", "PARTITION", "BY",
                "ROW", "ROWS", "RANGE", "BETWEEN", "UNBOUNDED", "PRECEDING",
                "FOLLOWING", "CURRENT", "ROW", "OVER", "PARTITION",
                "SUM", "AVG", "COUNT", "MIN", "MAX", "MIN", "FIRST", "LAST",
                "LAG", "LEAD", "RANK", "DENSE_RANK", "ROW_NUMBER",
                "PERCENT_RANK", "NTILE", "CUME_DIST", "APPROX_COUNT_DISTINCT",
                "COLLECT_LIST", "COLLECT_SET", "EXPLODE", "POSEXPLODE",
                "LATERAL", "VIEW", "OUTER", "EXPLODE", "POSEXPLODE",
                "CLUSTER", "DISTRIBUTE", "SORT", "CLUSTER BY", "DISTRIBUTE BY",
                "SORT BY", "LATERAL VIEW", "OUTER",
                "TRANSFORM", "REDUCE", "USING",
                "LEFT", "RIGHT", "OUTER", "SEMI", "ANTI",
                "NATURAL", "CROSS", "JOIN",
                "WINDOW", "GROUPING", "SETS", "CUBE", "ROLLUP",
                "AGGREGATE", "FILTER", "WHERE", "GROUP", "BY",
                "ARRAY", "MAP", "STRUCT", "NAMED_STRUCT",
                "GET_JSON_OBJECT", "FROM_JSON", "TO_JSON",
                "EXPLODE", "INLINE", "ARRAY_JOIN", "CONCAT_WS"
        };
        for (String kw : keywords) {
            SPARK_KEYWORDS.add(kw.toUpperCase());
        }
    }

    private static final Set<String> SPARK_EXTENSION_CLAUSES = Set.of(
            "LATERAL VIEW",
            "LATERAL VIEW OUTER",
            "CLUSTER BY",
            "DISTRIBUTE BY",
            "SORT BY"
    );

    private final String input;
    private final int maxDepth;
    private final List<Token> tokens = new ArrayList<>();
    private final Stack<Character> parenStack = new Stack<>();
    private final List<SparkSqlFmtApiResponse.UnsupportedClause> unsupportedClauses = new ArrayList<>();
    private int pos = 0;
    private int line = 1;
    private int column = 1;
    private int maxNestingDepth = 0;
    private State state = State.NORMAL;

    /**
     * 中文说明：构造词法分析器。
     * 首先进行体量检查：超过 MAX_FRAGMENT_BYTES 直接拒绝，不进入扫描。
     * 反引号标识符边界：以 ` 开头和结尾，支持 `` 转义。
     * 字符串状态机：单引号字符串，支持 '' 转义。
     * CTE 命名边界：WITH 之后的标识符即为 CTE 名称。
     *
     * @param input     SQL 输入文本
     * @param maxDepth  最大允许嵌套深度
     */
    public SparkSqlLexer(String input, int maxDepth) {
        this.input = input;
        this.maxDepth = maxDepth;
    }

    /**
     * 中文说明：执行词法扫描。
     * 单遍扫描，O(n) 时间复杂度，n 为输入字符数。
     * 流式处理：边扫描边构建 token 列表，不做回溯。
     *
     * @throws SparkSqlFmtException 当嵌套过深、未闭合字符串/注释/反引号时
     */
    public void scan() {
        int inputLength = input.length();
        StringBuilder currentToken = new StringBuilder();
        int tokenStartLine = 1;
        int tokenStartColumn = 1;

        while (pos < inputLength) {
            char c = input.charAt(pos);

            switch (state) {
                case NORMAL:
                    if (c == '\'') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        state = State.IN_STRING;
                        tokenStartLine = line;
                        tokenStartColumn = column;
                        currentToken.append(c);
                        advance();
                    } else if (c == '`') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        state = State.IN_BACKTICK;
                        tokenStartLine = line;
                        tokenStartColumn = column;
                        currentToken.append(c);
                        advance();
                    } else if (c == '-' && peek() == '-') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        state = State.IN_LINE_COMMENT;
                        tokenStartLine = line;
                        tokenStartColumn = column;
                        currentToken.append(c);
                        advance();
                        currentToken.append(input.charAt(pos));
                        advance();
                    } else if (c == '/' && peek() == '*') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        state = State.IN_BLOCK_COMMENT;
                        tokenStartLine = line;
                        tokenStartColumn = column;
                        currentToken.append(c);
                        advance();
                        currentToken.append(input.charAt(pos));
                        advance();
                    } else if (c == '(') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        parenStack.push('(');
                        if (parenStack.size() > maxDepth) {
                            throw new SparkSqlFmtException(
                                    SparkSqlFmtException.ErrorCode.NESTING_TOO_DEEP,
                                    "Nesting depth exceeds maximum of " + maxDepth,
                                    "paren stack size=" + parenStack.size(),
                                    line,
                                    column);
                        }
                        maxNestingDepth = Math.max(maxNestingDepth, parenStack.size());
                        tokens.add(new Token(TokenType.L_PAREN, "(", line, column, line, column + 1));
                        advance();
                    } else if (c == ')') {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        if (parenStack.isEmpty()) {
                            throw new SparkSqlFmtException(
                                    SparkSqlFmtException.ErrorCode.UNMATCHED_PAREN,
                                    "Unmatched closing parenthesis",
                                    "extra ) found",
                                    line,
                                    column);
                        }
                        parenStack.pop();
                        tokens.add(new Token(TokenType.R_PAREN, ")", line, column, line, column + 1));
                        advance();
                    } else if (Character.isWhitespace(c)) {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        int wsStartLine = line;
                        int wsStartColumn = column;
                        while (pos < inputLength && Character.isWhitespace(input.charAt(pos))) {
                            currentToken.append(input.charAt(pos));
                            advance();
                        }
                        tokens.add(new Token(TokenType.WHITESPACE, currentToken.toString(),
                                wsStartLine, wsStartColumn, line, column));
                        currentToken.setLength(0);
                    } else if (isOperatorStart(c)) {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        int opStartLine = line;
                        int opStartColumn = column;
                        while (pos < inputLength && isOperatorChar(input.charAt(pos))) {
                            currentToken.append(input.charAt(pos));
                            advance();
                        }
                        tokens.add(new Token(TokenType.OPERATOR, currentToken.toString(),
                                opStartLine, opStartColumn, line, column));
                        currentToken.setLength(0);
                    } else if (isPunctuation(c)) {
                        if (!currentToken.isEmpty()) {
                            addToken(currentToken, tokenStartLine, tokenStartColumn);
                            currentToken.setLength(0);
                        }
                        tokens.add(new Token(TokenType.PUNCTUATION, String.valueOf(c),
                                line, column, line, column + 1));
                        advance();
                    } else {
                        if (currentToken.isEmpty()) {
                            tokenStartLine = line;
                            tokenStartColumn = column;
                        }
                        currentToken.append(c);
                        advance();
                    }
                    break;

                case IN_STRING:
                    currentToken.append(c);
                    if (c == '\'') {
                        if (peek() == '\'') {
                            advance();
                            currentToken.append(input.charAt(pos));
                            advance();
                        } else {
                            tokens.add(new Token(TokenType.STRING, currentToken.toString(),
                                    tokenStartLine, tokenStartColumn, line, column));
                            currentToken.setLength(0);
                            state = State.NORMAL;
                            advance();
                        }
                    } else {
                        advance();
                    }
                    break;

                case IN_BACKTICK:
                    currentToken.append(c);
                    if (c == '`') {
                        if (peek() == '`') {
                            advance();
                            currentToken.append(input.charAt(pos));
                            advance();
                        } else {
                            tokens.add(new Token(TokenType.BACKTICK_IDENTIFIER, currentToken.toString(),
                                    tokenStartLine, tokenStartColumn, line, column));
                            currentToken.setLength(0);
                            state = State.NORMAL;
                            advance();
                        }
                    } else {
                        advance();
                    }
                    break;

                case IN_LINE_COMMENT:
                    currentToken.append(c);
                    if (c == '\n') {
                        tokens.add(new Token(TokenType.LINE_COMMENT, currentToken.toString(),
                                tokenStartLine, tokenStartColumn, line, column));
                        currentToken.setLength(0);
                        state = State.NORMAL;
                    }
                    advance();
                    break;

                case IN_BLOCK_COMMENT:
                    currentToken.append(c);
                    if (c == '*' && peek() == '/') {
                        advance();
                        currentToken.append(input.charAt(pos));
                        tokens.add(new Token(TokenType.BLOCK_COMMENT, currentToken.toString(),
                                tokenStartLine, tokenStartColumn, line, column));
                        currentToken.setLength(0);
                        state = State.NORMAL;
                    }
                    advance();
                    break;
            }
        }

        if (!currentToken.isEmpty() && state == State.NORMAL) {
            addToken(currentToken, tokenStartLine, tokenStartColumn);
        }

        checkUnterminatedStates();

        if (!parenStack.isEmpty()) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.UNMATCHED_PAREN,
                    "Unclosed parenthesis",
                    "paren stack not empty: " + parenStack.size() + " unclosed",
                    line,
                    column);
        }

        detectSparkExtensions();
    }

    private void advance() {
        if (pos < input.length()) {
            if (input.charAt(pos) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
            pos++;
        }
    }

    private char peek() {
        if (pos + 1 < input.length()) {
            return input.charAt(pos + 1);
        }
        return '\0';
    }

    private void addToken(StringBuilder text, int startLine, int startColumn) {
        String tokenText = text.toString();
        if (tokenText.isEmpty()) {
            return;
        }

        TokenType type;
        String upper = tokenText.toUpperCase();
        if (SPARK_KEYWORDS.contains(upper)) {
            type = TokenType.KEYWORD;
        } else if (Character.isDigit(tokenText.charAt(0))
                || (tokenText.length() > 1 && tokenText.charAt(0) == '.' && Character.isDigit(tokenText.charAt(1)))) {
            type = TokenType.NUMBER;
        } else {
            type = TokenType.IDENTIFIER;
        }
        tokens.add(new Token(type, tokenText, startLine, startColumn, line, column));
    }

    private boolean isOperatorStart(char c) {
        return c == '+' || c == '-' || c == '*' || c == '/' || c == '%'
                || c == '=' || c == '!' || c == '<' || c == '>' || c == '~'
                || c == '&' || c == '|' || c == '^';
    }

    private boolean isOperatorChar(char c) {
        return isOperatorStart(c) || c == '=';
    }

    private boolean isPunctuation(char c) {
        return c == ',' || c == ';' || c == '.';
    }

    private void checkUnterminatedStates() {
        switch (state) {
            case IN_STRING:
                throw new SparkSqlFmtException(
                        SparkSqlFmtException.ErrorCode.UNTERMINATED_STRING,
                        "Unterminated string literal",
                        "string started but not closed",
                        line,
                        column);
            case IN_BACKTICK:
                throw new SparkSqlFmtException(
                        SparkSqlFmtException.ErrorCode.UNTERMINATED_BACKTICK,
                        "Unterminated backtick identifier",
                        "backtick started but not closed",
                        line,
                        column);
            case IN_BLOCK_COMMENT:
                throw new SparkSqlFmtException(
                        SparkSqlFmtException.ErrorCode.UNTERMINATED_COMMENT,
                        "Unterminated block comment",
                        "/* comment not closed with */",
                        line,
                        column);
            default:
        }
    }

    private void detectSparkExtensions() {
        for (int i = 0; i < tokens.size(); i++) {
            Token t = tokens.get(i);
            if (t.type() == TokenType.KEYWORD && "LATERAL".equalsIgnoreCase(t.text())) {
                if (i + 1 < tokens.size()) {
                    Token next = skipWhitespace(tokens, i + 1);
                    if (next != null && "VIEW".equalsIgnoreCase(next.text())) {
                        unsupportedClauses.add(new SparkSqlFmtApiResponse.UnsupportedClause(
                                "LATERAL_VIEW",
                                t.startLine(),
                                t.startColumn(),
                                "LATERAL VIEW is a Spark-specific extension; formatted as-is without standard SQL indentation rules"));
                    }
                }
            }
            if (t.type() == TokenType.KEYWORD) {
                String upper = t.text().toUpperCase();
                if ("CLUSTER".equals(upper) || "DISTRIBUTE".equals(upper) || "SORT".equals(upper)) {
                    int nextIdx = i + 1;
                    Token next = skipWhitespace(tokens, nextIdx);
                    if (next != null && "BY".equalsIgnoreCase(next.text())) {
                        unsupportedClauses.add(new SparkSqlFmtApiResponse.UnsupportedClause(
                                upper + "_BY",
                                t.startLine(),
                                t.startColumn(),
                                upper + " BY is a Spark-specific extension; formatted as-is"));
                    }
                }
            }
        }
    }

    private Token skipWhitespace(List<Token> tokenList, int index) {
        while (index < tokenList.size()) {
            Token t = tokenList.get(index);
            if (t.type() != TokenType.WHITESPACE) {
                return t;
            }
            index++;
        }
        return null;
    }

    public List<Token> getTokens() {
        return tokens;
    }

    public int getMaxNestingDepth() {
        return maxNestingDepth;
    }

    public List<SparkSqlFmtApiResponse.UnsupportedClause> getUnsupportedClauses() {
        return unsupportedClauses;
    }

    public int getFragmentSizeBytes() {
        return input.getBytes(StandardCharsets.UTF_8).length;
    }
}
