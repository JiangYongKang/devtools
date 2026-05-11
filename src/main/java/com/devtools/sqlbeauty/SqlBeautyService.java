package com.devtools.sqlbeauty;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * SQL 格式化与关键字高亮服务。
 * 
 * 核心设计原则：
 * 1. 仅做缩进排版与关键字高亮，不重写语义（不插入隐式联接、不改写标识符大小写除非显式要求）
 * 2. 使用单次扫描词法分析，避免无界递归导致栈溢出
 * 3. 支持多种 SQL 方言切片（ANSI、MySQL、PostgreSQL、Oracle、SQL Server）
 * 4. 线程安全：所有状态均为局部变量，无共享可变状态
 */
@Service
public class SqlBeautyService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_NESTING_TOO_DEEP = "NESTING_TOO_DEEP";
    private static final String ERROR_CODE_TRUNCATED_INPUT = "TRUNCATED_INPUT";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;

    private static final Set<String> ANSI_KEYWORDS;
    private static final Set<String> MYSQL_EXTENSIONS;
    private static final Set<String> PG_EXTENSIONS;
    private static final Set<String> ORACLE_EXTENSIONS;
    private static final Set<String> MSSQL_EXTENSIONS;
    private static final Set<String> ANSI_DATATYPES;
    private static final Set<String> ANSI_FUNCTIONS;
    private static final Set<String> INDENT_START_KEYWORDS;
    private static final Set<String> INDENT_END_KEYWORDS;

    static {
        ANSI_KEYWORDS = new HashSet<>();
        ANSI_KEYWORDS.addAll(Arrays.asList(
                "SELECT", "FROM", "WHERE", "GROUP", "BY", "ORDER", "HAVING",
                "LIMIT", "OFFSET", "JOIN", "INNER", "LEFT", "RIGHT", "OUTER", "FULL",
                "CROSS", "ON", "USING", "UNION", "ALL", "EXCEPT", "INTERSECT",
                "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "TRUNCATE",
                "CREATE", "ALTER", "DROP", "TABLE", "VIEW", "INDEX", "SEQUENCE",
                "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "UNIQUE", "NOT", "NULL",
                "AS", "AND", "OR", "IN", "EXISTS", "BETWEEN", "LIKE", "IS",
                "DISTINCT", "COUNT", "SUM", "AVG", "MIN", "MAX", "CASE", "WHEN",
                "THEN", "ELSE", "END", "ASC", "DESC", "FETCH",
                "FIRST", "NEXT", "ONLY", "WITH", "RECURSIVE", "CTE",
                "BEGIN", "COMMIT", "ROLLBACK", "SAVEPOINT", "TRANSACTION",
                "GRANT", "REVOKE", "SCHEMA", "DATABASE", "COLUMN", "CONSTRAINT",
                "DEFAULT", "CHECK", "CASCADE", "RESTRICT", "NO", "ACTION",
                "CONFLICT", "DO", "REPLACE", "RETURNING"
        ));

        MYSQL_EXTENSIONS = new HashSet<>();
        MYSQL_EXTENSIONS.addAll(Arrays.asList(
                "LIMIT", "OFFSET", "ENGINE", "CHARSET", "COLLATE", "AUTO_INCREMENT",
                "UNSIGNED", "ZEROFILL", "BOOLEAN", "TEXT", "BLOB", "ENUM", "SET",
                "REPLACE", "IGNORE", "DUPLICATE", "SHOW", "DESCRIBE", "EXPLAIN",
                "ANALYZE", "OPTIMIZE", "REPAIR", "USE", "DATABASES", "TABLES"
        ));

        PG_EXTENSIONS = new HashSet<>();
        PG_EXTENSIONS.addAll(Arrays.asList(
                "RETURNING", "ILIKE", "OVER", "PARTITION", "WINDOW",
                "SERIAL", "BIGSERIAL", "UUID", "JSON", "JSONB", "ARRAY",
                "UNNEST", "ANY", "SOME", "ALL", "DISTINCT", "ON",
                "CTID", "OID", "TABLESPACE", "CLUSTER", "VACUUM", "ANALYZE",
                "EXPLAIN", "ANALYSE", "PLPGSQL", "PROCEDURE", "LANGUAGE",
                "SCHEMAS", "TABLES", "USERS", "ROLES", "GRANTED"
        ));

        ORACLE_EXTENSIONS = new HashSet<>();
        ORACLE_EXTENSIONS.addAll(Arrays.asList(
                "ROWNUM", "ROWID", "CONNECT", "START", "WITH", "CONNECT_BY",
                "NOCYCLE", "PRIOR", "CONNECT_BY_ROOT", "SIBLINGS",
                "MERGE", "PIVOT", "UNPIVOT", "CUBE", "ROLLUP", "GROUPING",
                "SETS", "MODEL", "VARCHAR2", "NUMBER", "DATE",
                "RAW", "CLOB", "BLOB", "NCLOB", "PLSQL", "SYSDATE",
                "SYSTIMESTAMP", "CURRENT_SCHEMA", "DATABASE", "LINK"
        ));

        MSSQL_EXTENSIONS = new HashSet<>();
        MSSQL_EXTENSIONS.addAll(Arrays.asList(
                "TOP", "WITH", "TIES", "OFFSET", "FETCH",
                "IDENTITY", "IDENTITY_INSERT", "ROW_NUMBER", "OVER",
                "PARTITION", "NTILE", "RANK", "DENSE_RANK",
                "CAST", "CONVERT", "ISNULL", "COALESCE", "NULLIF",
                "QUOTENAME", "OBJECT_ID", "SCHEMA_ID",
                "TEMPDB", "MSDB", "MASTER", "MODEL"
        ));

        ANSI_DATATYPES = new HashSet<>();
        ANSI_DATATYPES.addAll(Arrays.asList(
                "INTEGER", "INT", "SMALLINT", "BIGINT", "TINYINT",
                "DECIMAL", "NUMERIC", "FLOAT", "REAL", "DOUBLE", "PRECISION",
                "CHAR", "VARCHAR", "CHARACTER", "VARYING",
                "DATE", "TIME", "TIMESTAMP", "INTERVAL",
                "BOOLEAN", "BINARY", "VARBINARY", "BLOB", "CLOB",
                "TEXT", "NCHAR", "NVARCHAR", "NTEXT"
        ));

        ANSI_FUNCTIONS = new HashSet<>();
        ANSI_FUNCTIONS.addAll(Arrays.asList(
                "COUNT", "SUM", "AVG", "MIN", "MAX",
                "ROW_NUMBER", "RANK", "DENSE_RANK", "NTILE",
                "COALESCE", "NULLIF", "ISNULL", "NVL", "NVL2",
                "DECODE", "CASE", "CAST", "CONVERT",
                "SUBSTRING", "SUBSTR", "LEFT", "RIGHT",
                "CONCAT", "UPPER", "LOWER", "INITCAP",
                "TRIM", "LTRIM", "RTRIM", "REPLACE",
                "LENGTH", "CHAR_LENGTH", "POSITION", "INSTR",
                "ABS", "CEIL", "FLOOR", "ROUND", "TRUNC",
                "MOD", "POWER", "SQRT", "EXP", "LOG", "LN",
                "SIN", "COS", "TAN", "ASIN", "ACOS", "ATAN",
                "TO_CHAR", "TO_DATE", "TO_NUMBER",
                "CURRENT_DATE", "CURRENT_TIME", "CURRENT_TIMESTAMP",
                "NOW", "SYSDATE", "GETDATE", "GETUTCDATE"
        ));

        INDENT_START_KEYWORDS = new HashSet<>();
        INDENT_START_KEYWORDS.addAll(Arrays.asList(
                "SELECT", "FROM", "WHERE", "GROUP", "ORDER", "HAVING",
                "JOIN", "INNER", "LEFT", "RIGHT", "OUTER", "FULL", "CROSS",
                "UNION", "INTERSECT", "EXCEPT", "INSERT", "UPDATE", "DELETE",
                "CREATE", "ALTER", "DROP", "WITH", "CASE", "WHEN"
        ));

        INDENT_END_KEYWORDS = new HashSet<>();
        INDENT_END_KEYWORDS.addAll(Arrays.asList(
                "END", "ELSE"
        ));
    }

    /**
     * 格式化 SQL 并可选生成高亮元数据。
     * 
     * 保留 token 策略：
     * - 所有 token 均保留，不删除或合并
     * - 仅调整空白字符（空格、换行、缩进）
     * - 字符串字面量完全保留，包括转义序列
     * - 注释保留策略由 commentPolicy 控制
     * 
     * 方言对齐策略：
     * - ANSI：使用标准关键字集合
     * - MySQL：在 ANSI 基础上叠加 MYSQL_EXTENSIONS
     * - PostgreSQL：在 ANSI 基础上叠加 PG_EXTENSIONS
     * - Oracle：在 ANSI 基础上叠加 ORACLE_EXTENSIONS
     * - SQL Server：在 ANSI 基础上叠加 MSSQL_EXTENSIONS
     * 
     * 线程安全说明：无共享可变状态，方法可安全并发调用。
     * 
     * @param request 格式化请求参数
     * @return 格式化结果，包含排版后文本和可选的高亮元数据
     * @throws SqlBeautyException 当输入非法或格式化失败时
     */
    public SqlBeautyResult format(SqlBeautyRequest request) {
        validateRequest(request);

        String sql = request.sql();
        int originalLineCount = countLines(sql);

        Set<String> keywords = buildKeywordSet(request.dialectOrDefault());
        Set<String> functions = buildFunctionSet(request.dialectOrDefault());
        Set<String> datatypes = buildDatatypeSet(request.dialectOrDefault());

        String indent = buildIndent(request.indentTypeOrDefault(), request.indentWidthOrDefault());
        String lineBreak = resolveLineBreak(request.lineBreakStyleOrDefault(), sql);

        List<SqlToken> tokens;
        try {
            tokens = tokenize(sql, request.maxNestingDepthOrDefault(), request.commentPolicyOrDefault());
        } catch (SqlBeautyException e) {
            throw e;
        } catch (Exception e) {
            throw new SqlBeautyException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to tokenize SQL: " + e.getMessage(),
                    truncateForError(sql),
                    e
            );
        }

        int statementCount = countStatements(tokens);

        StringBuilder formatted = new StringBuilder(sql.length() + 1024);
        List<SqlBeautyResult.HighlightSpan> highlights = request.includeHighlightOrDefault()
                ? new ArrayList<>()
                : null;

        formatTokens(
                tokens,
                formatted,
                highlights,
                keywords,
                functions,
                datatypes,
                indent,
                lineBreak,
                request.keywordCaseOrDefault(),
                request.commentPolicyOrDefault()
        );

        int formattedLineCount = countLines(formatted.toString());

        return new SqlBeautyResult(
                formatted.toString(),
                highlights,
                statementCount,
                originalLineCount,
                formattedLineCount
        );
    }

    /**
     * 构建指定方言的关键字集合。
     * 所有方言均以 ANSI 为基础，按需叠加扩展关键字。
     */
    private Set<String> buildKeywordSet(SqlBeautyRequest.Dialect dialect) {
        Set<String> result = new HashSet<>(ANSI_KEYWORDS);
        switch (dialect) {
            case MYSQL:
                result.addAll(MYSQL_EXTENSIONS);
                break;
            case POSTGRESQL:
                result.addAll(PG_EXTENSIONS);
                break;
            case ORACLE:
                result.addAll(ORACLE_EXTENSIONS);
                break;
            case SQLSERVER:
                result.addAll(MSSQL_EXTENSIONS);
                break;
            case ANSI:
            default:
                break;
        }
        return result;
    }

    /**
     * 构建函数白名单集合。
     * 函数识别不分方言，使用统一的 ANSI_FUNCTIONS 集合。
     */
    private Set<String> buildFunctionSet(SqlBeautyRequest.Dialect dialect) {
        return new HashSet<>(ANSI_FUNCTIONS);
    }

    /**
     * 构建数据类型集合。
     * 所有方言使用统一的 ANSI_DATATYPES 集合。
     */
    private Set<String> buildDatatypeSet(SqlBeautyRequest.Dialect dialect) {
        return new HashSet<>(ANSI_DATATYPES);
    }

    /**
     * 验证请求参数合法性。
     */
    private void validateRequest(SqlBeautyRequest request) {
        if (request == null) {
            throw new SqlBeautyException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.sql() == null) {
            throw new SqlBeautyException(ERROR_CODE_NULL_INPUT, "SQL string cannot be null", "");
        }
        if (request.sql().isBlank()) {
            throw new SqlBeautyException(ERROR_CODE_EMPTY_INPUT, "SQL string cannot be empty", "");
        }

        int sizeInBytes = request.sql().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int maxBytes = request.maxInputSizeKbOrDefault() * 1024;
        if (sizeInBytes > maxBytes) {
            throw new SqlBeautyException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + sizeInBytes + " bytes > " + maxBytes + " bytes",
                    ""
            );
        }

        int indentWidth = request.indentWidthOrDefault();
        if (indentWidth < MIN_INDENT_WIDTH || indentWidth > MAX_INDENT_WIDTH) {
            throw new SqlBeautyException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                    ""
            );
        }

        int maxNesting = request.maxNestingDepthOrDefault();
        if (maxNesting <= 0 || maxNesting > 100) {
            throw new SqlBeautyException(
                    ERROR_CODE_INVALID_INDENT,
                    "Max nesting depth must be between 1 and 100",
                    ""
            );
        }
    }

    /**
     * 构建缩进字符串。
     * TAB 类型使用单个制表符；SPACE 类型使用指定宽度的空格。
     */
    private String buildIndent(SqlBeautyRequest.IndentType type, int width) {
        if (type == SqlBeautyRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    /**
     * 解析换行符风格。
     * PRESERVE 模式下自动检测输入中最常用的换行符。
     */
    private String resolveLineBreak(SqlBeautyRequest.LineBreakStyle style, String sql) {
        switch (style) {
            case CR:
                return "\r";
            case LF:
                return "\n";
            case CRLF:
                return "\r\n";
            case PRESERVE:
            default:
                int crlfCount = 0;
                int lfCount = 0;
                int crCount = 0;
                int i = 0;
                while (i < sql.length()) {
                    char c = sql.charAt(i);
                    if (c == '\r') {
                        if (i + 1 < sql.length() && sql.charAt(i + 1) == '\n') {
                            crlfCount++;
                            i += 2;
                            continue;
                        }
                        crCount++;
                    } else if (c == '\n') {
                        lfCount++;
                    }
                    i++;
                }
                if (crlfCount >= lfCount && crlfCount >= crCount) {
                    return "\r\n";
                } else if (lfCount >= crCount) {
                    return "\n";
                } else {
                    return "\r";
                }
        }
    }

    /**
     * 词法分析：将 SQL 文本拆分为 token 列表。
     * 
     * 性能敏感路径说明：
     * - 使用单次线性扫描，时间复杂度 O(n)
     * - 字符缓冲直接在循环中访问，不创建额外的中间字符串
     * - 仅在确定 token 边界时才通过 substring 创建字符串
     * - 不使用正则表达式，避免回溯和状态机开销
     * 
     * 嵌套深度控制：
     * - 使用显式深度计数器而非递归
     * - 超过最大嵌套深度时立即拒绝，避免无界栈增长
     * - 最大深度可配置，默认 32 层
     */
    private List<SqlToken> tokenize(
            String sql,
            int maxNestingDepth,
            SqlBeautyRequest.CommentPolicy commentPolicy
    ) {
        List<SqlToken> tokens = new ArrayList<>();
        int pos = 0;
        int len = sql.length();
        int line = 1;
        int col = 1;
        int nestingDepth = 0;

        while (pos < len) {
            char c = sql.charAt(pos);

            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                int wsStart = pos;
                int wsLine = line;
                int wsCol = col;
                boolean hasNewline = false;

                while (pos < len) {
                    char wc = sql.charAt(pos);
                    if (wc == '\n') {
                        hasNewline = true;
                        line++;
                        col = 1;
                        pos++;
                    } else if (wc == '\r') {
                        hasNewline = true;
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                        pos++;
                    } else if (wc == ' ' || wc == '\t') {
                        col++;
                        pos++;
                    } else {
                        break;
                    }
                }

                tokens.add(new SqlToken(
                        SqlTokenType.WHITESPACE,
                        sql.substring(wsStart, pos),
                        wsLine,
                        wsCol,
                        hasNewline
                ));
                continue;
            }

            if (c == '-' && pos + 1 < len && sql.charAt(pos + 1) == '-') {
                int commentStart = pos;
                int commentLine = line;
                int commentCol = col;
                pos += 2;
                col += 2;

                while (pos < len) {
                    char cc = sql.charAt(pos);
                    if (cc == '\n') {
                        break;
                    } else if (cc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        break;
                    } else {
                        col++;
                        pos++;
                    }
                }

                String commentText = sql.substring(commentStart, pos);
                if (shouldKeepComment(commentPolicy, true, commentText)) {
                    tokens.add(new SqlToken(
                            SqlTokenType.LINE_COMMENT,
                            commentText,
                            commentLine,
                            commentCol,
                            false
                    ));
                }
                continue;
            }

            if (c == '/' && pos + 1 < len && sql.charAt(pos + 1) == '*') {
                int commentStart = pos;
                int commentLine = line;
                int commentCol = col;
                pos += 2;
                col += 2;
                boolean terminated = false;

                while (pos < len) {
                    char cc = sql.charAt(pos);
                    if (cc == '*' && pos + 1 < len && sql.charAt(pos + 1) == '/') {
                        pos += 2;
                        col += 2;
                        terminated = true;
                        break;
                    }
                    if (cc == '\n') {
                        line++;
                        col = 1;
                    } else if (cc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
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
                    throw new SqlBeautyException(
                            ERROR_CODE_TRUNCATED_INPUT,
                            "Unterminated block comment at line " + commentLine,
                            truncateForError(sql.substring(commentStart, Math.min(commentStart + 50, sql.length())))
                    );
                }

                String commentText = sql.substring(commentStart, pos);
                if (shouldKeepComment(commentPolicy, false, commentText)) {
                    tokens.add(new SqlToken(
                            SqlTokenType.BLOCK_COMMENT,
                            commentText,
                            commentLine,
                            commentCol,
                            false
                    ));
                }
                continue;
            }

            if (c == '"') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;

                while (pos < len) {
                    char sc = sql.charAt(pos);
                    if (sc == '"') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '"') {
                            pos += 2;
                            col += 2;
                            continue;
                        }
                        pos++;
                        col++;
                        break;
                    }
                    if (sc == '\n') {
                        line++;
                        col = 1;
                    } else if (sc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                tokens.add(new SqlToken(
                        SqlTokenType.IDENTIFIER_QUOTED,
                        sql.substring(strStart, pos),
                        strLine,
                        strCol,
                        false
                ));
                continue;
            }

            if (c == '\'') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;

                while (pos < len) {
                    char sc = sql.charAt(pos);
                    if (sc == '\'') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\'') {
                            pos += 2;
                            col += 2;
                            continue;
                        }
                        pos++;
                        col++;
                        break;
                    }
                    if (sc == '\n') {
                        line++;
                        col = 1;
                    } else if (sc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                tokens.add(new SqlToken(
                        SqlTokenType.STRING,
                        sql.substring(strStart, pos),
                        strLine,
                        strCol,
                        false
                ));
                continue;
            }

            if (c == '`') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;

                while (pos < len) {
                    char sc = sql.charAt(pos);
                    if (sc == '`') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '`') {
                            pos += 2;
                            col += 2;
                            continue;
                        }
                        pos++;
                        col++;
                        break;
                    }
                    if (sc == '\n') {
                        line++;
                        col = 1;
                    } else if (sc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                tokens.add(new SqlToken(
                        SqlTokenType.IDENTIFIER_QUOTED,
                        sql.substring(strStart, pos),
                        strLine,
                        strCol,
                        false
                ));
                continue;
            }

            if (c == '$' && pos + 1 < len && (sql.charAt(pos + 1) == '$' || isIdentifierStart(sql.charAt(pos + 1)))) {
                int dollarStart = pos;
                int dollarLine = line;
                int dollarCol = col;
                pos++;
                col++;

                while (pos < len) {
                    char dc = sql.charAt(pos);
                    if (dc == '$') {
                        pos++;
                        col++;
                        break;
                    }
                    if (!isIdentifierChar(dc)) {
                        break;
                    }
                    col++;
                    pos++;
                }

                String tag = sql.substring(dollarStart, pos);
                String expectedClose = tag;
                int contentStart = pos;

                while (pos < len) {
                    char dc = sql.charAt(pos);
                    if (dc == '$') {
                        int possibleCloseStart = pos;
                        int checkPos = pos + 1;
                        int tagLen = expectedClose.length();

                        if (possibleCloseStart + tagLen <= len) {
                            boolean matches = true;
                            for (int t = 0; t < tagLen; t++) {
                                if (sql.charAt(possibleCloseStart + t) != expectedClose.charAt(t)) {
                                    matches = false;
                                    break;
                                }
                            }
                            if (matches) {
                                pos += tagLen;
                                tokens.add(new SqlToken(
                                        SqlTokenType.STRING,
                                        sql.substring(dollarStart, pos),
                                        dollarLine,
                                        dollarCol,
                                        false
                                ));
                                break;
                            }
                        }
                    }
                    if (dc == '\n') {
                        line++;
                        col = 1;
                    } else if (dc == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                continue;
            }

            boolean isNegativeNumber = false;
            if (c == '-' && pos + 1 < len) {
                char nextChar = sql.charAt(pos + 1);
                if (nextChar >= '0' && nextChar <= '9' || nextChar == '.') {
                    int checkPos = pos - 1;
                    while (checkPos >= 0) {
                        char ch = sql.charAt(checkPos);
                        if (ch != ' ' && ch != '\t' && ch != '\n' && ch != '\r') {
                            break;
                        }
                        checkPos--;
                    }
                    char prevChar = checkPos >= 0 ? sql.charAt(checkPos) : ' ';
                    isNegativeNumber = prevChar == '(' || prevChar == ',' || prevChar == '='
                            || prevChar == '<' || prevChar == '>' || prevChar == '+' || prevChar == '-'
                            || prevChar == '*' || prevChar == '/' || prevChar == '%'
                            || prevChar == ':' || prevChar == '^'
                            || checkPos < 0;
                }
            }

            if (isNegativeNumber
                    || (c >= '0' && c <= '9')
                    || (c == '.' && pos + 1 < len && sql.charAt(pos + 1) >= '0' && sql.charAt(pos + 1) <= '9')) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;

                if (isNegativeNumber) {
                    pos++;
                    col++;
                }

                while (pos < len) {
                    char nc = sql.charAt(pos);
                    if (nc >= '0' && nc <= '9') {
                        col++;
                        pos++;
                    } else if (nc == '.') {
                        col++;
                        pos++;
                    } else if ((nc == 'e' || nc == 'E') && pos > numStart) {
                        col++;
                        pos++;
                        if (pos < len && (sql.charAt(pos) == '+' || sql.charAt(pos) == '-')) {
                            col++;
                            pos++;
                        }
                    } else if ((nc == 'x' || nc == 'X') && pos == numStart + 1 && sql.charAt(numStart) == '0') {
                        col++;
                        pos++;
                        while (pos < len && isHexDigit(sql.charAt(pos))) {
                            col++;
                            pos++;
                        }
                        break;
                    } else if ((nc == 'b' || nc == 'B') && pos == numStart + 1 && sql.charAt(numStart) == '0') {
                        col++;
                        pos++;
                        while (pos < len && (sql.charAt(pos) == '0' || sql.charAt(pos) == '1')) {
                            col++;
                            pos++;
                        }
                        break;
                    } else {
                        break;
                    }
                }

                tokens.add(new SqlToken(
                        SqlTokenType.NUMBER,
                        sql.substring(numStart, pos),
                        numLine,
                        numCol,
                        false
                ));
                continue;
            }

            if (isIdentifierStart(c)) {
                int idStart = pos;
                int idLine = line;
                int idCol = col;

                while (pos < len && isIdentifierChar(sql.charAt(pos))) {
                    char ic = sql.charAt(pos);
                    if (ic == '\n') {
                        line++;
                        col = 1;
                    } else if (ic == '\r') {
                        if (pos + 1 < len && sql.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                tokens.add(new SqlToken(
                        SqlTokenType.IDENTIFIER,
                        sql.substring(idStart, pos),
                        idLine,
                        idCol,
                        false
                ));
                continue;
            }

            if (c == '(' || c == ')') {
                if (c == '(') {
                    nestingDepth++;
                    if (nestingDepth > maxNestingDepth) {
                        throw new SqlBeautyException(
                                ERROR_CODE_NESTING_TOO_DEEP,
                                "Nesting depth exceeds maximum of " + maxNestingDepth + " at line " + line,
                                ""
                        );
                    }
                } else {
                    nestingDepth = Math.max(0, nestingDepth - 1);
                }

                tokens.add(new SqlToken(
                        SqlTokenType.PUNCTUATION,
                        String.valueOf(c),
                        line,
                        col,
                        false
                ));
                col++;
                pos++;
                continue;
            }

            if (c == '[' || c == ']') {
                tokens.add(new SqlToken(
                        SqlTokenType.PUNCTUATION,
                        String.valueOf(c),
                        line,
                        col,
                        false
                ));
                col++;
                pos++;
                continue;
            }

            if (c == ';') {
                tokens.add(new SqlToken(
                        SqlTokenType.STATEMENT_TERMINATOR,
                        String.valueOf(c),
                        line,
                        col,
                        false
                ));
                col++;
                pos++;
                continue;
            }

            if (c == ',' || c == '.') {
                tokens.add(new SqlToken(
                        SqlTokenType.PUNCTUATION,
                        String.valueOf(c),
                        line,
                        col,
                        false
                ));
                col++;
                pos++;
                continue;
            }

            if (c == '=') {
                if (pos + 1 < len && sql.charAt(pos + 1) == '=') {
                    tokens.add(new SqlToken(
                            SqlTokenType.OPERATOR,
                            "==",
                            line,
                            col,
                            false
                    ));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "=",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '<') {
                if (pos + 1 < len) {
                    char next = sql.charAt(pos + 1);
                    if (next == '=') {
                        tokens.add(new SqlToken(
                                SqlTokenType.OPERATOR,
                                "<=",
                                line,
                                col,
                                false
                        ));
                        pos += 2;
                        col += 2;
                        continue;
                    }
                    if (next == '>') {
                        tokens.add(new SqlToken(
                                SqlTokenType.OPERATOR,
                                "<>",
                                line,
                                col,
                                false
                        ));
                        pos += 2;
                        col += 2;
                        continue;
                    }
                    if (next == '<') {
                        tokens.add(new SqlToken(
                                SqlTokenType.OPERATOR,
                                "<<",
                                line,
                                col,
                                false
                        ));
                        pos += 2;
                        col += 2;
                        continue;
                    }
                }
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "<",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '>') {
                if (pos + 1 < len) {
                    char next = sql.charAt(pos + 1);
                    if (next == '=') {
                        tokens.add(new SqlToken(
                                SqlTokenType.OPERATOR,
                                ">=",
                                line,
                                col,
                                false
                        ));
                        pos += 2;
                        col += 2;
                        continue;
                    }
                    if (next == '>') {
                        tokens.add(new SqlToken(
                                SqlTokenType.OPERATOR,
                                ">>",
                                line,
                                col,
                                false
                        ));
                        pos += 2;
                        col += 2;
                        continue;
                    }
                }
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        ">",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '!' && pos + 1 < len && sql.charAt(pos + 1) == '=') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "!=",
                        line,
                        col,
                        false
                ));
                pos += 2;
                col += 2;
                continue;
            }

            if (c == '+') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "+",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '-') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "-",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '*') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "*",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '/') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "/",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '%') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "%",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '&') {
                if (pos + 1 < len && sql.charAt(pos + 1) == '&') {
                    tokens.add(new SqlToken(
                            SqlTokenType.OPERATOR,
                            "&&",
                            line,
                            col,
                            false
                    ));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "&",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '|') {
                if (pos + 1 < len && sql.charAt(pos + 1) == '|') {
                    tokens.add(new SqlToken(
                            SqlTokenType.OPERATOR,
                            "||",
                            line,
                            col,
                            false
                    ));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "|",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '^') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "^",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == '~') {
                tokens.add(new SqlToken(
                        SqlTokenType.OPERATOR,
                        "~",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            if (c == ':') {
                if (pos + 1 < len && sql.charAt(pos + 1) == '=') {
                    tokens.add(new SqlToken(
                            SqlTokenType.OPERATOR,
                            ":=",
                            line,
                            col,
                            false
                    ));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new SqlToken(
                        SqlTokenType.PUNCTUATION,
                        ":",
                        line,
                        col,
                        false
                ));
                pos++;
                col++;
                continue;
            }

            tokens.add(new SqlToken(
                    SqlTokenType.PUNCTUATION,
                    String.valueOf(c),
                    line,
                    col,
                    false
            ));
            col++;
            pos++;
        }

        return tokens;
    }

    /**
     * 根据注释策略判断是否保留注释。
     */
    private boolean shouldKeepComment(
            SqlBeautyRequest.CommentPolicy policy,
            boolean isLineComment,
            String commentText
    ) {
        switch (policy) {
            case KEEP:
                return true;
            case REMOVE:
                return false;
            case REMOVE_LINE:
                return !isLineComment;
            case REMOVE_BLOCK:
                return isLineComment;
            default:
                return true;
        }
    }

    /**
     * 统计语句数量（以分号分隔）。
     */
    private int countStatements(List<SqlToken> tokens) {
        int count = 0;
        for (SqlToken token : tokens) {
            if (token.type() == SqlTokenType.STATEMENT_TERMINATOR) {
                count++;
            }
        }
        if (count == 0 && hasNonWhitespaceTokens(tokens)) {
            count = 1;
        }
        return count;
    }

    private boolean hasNonWhitespaceTokens(List<SqlToken> tokens) {
        for (SqlToken token : tokens) {
            if (token.type() != SqlTokenType.WHITESPACE) {
                return true;
            }
        }
        return false;
    }

    /**
     * 核心格式化逻辑。
     * 
     * 缩进策略：
     * - 遇到括号时根据嵌套层级调整缩进
     * - 语句关键字（SELECT、FROM、WHERE 等）后换行并缩进
     * - 逗号后换行
     * - CASE/WHEN/THEN/ELSE/END 特殊处理
     * 
     * 关键字大小写策略：
     * - PRESERVE：保持原样
     * - UPPER：转换为大写
     * - LOWER：转换为小写
     */
    private void formatTokens(
            List<SqlToken> tokens,
            StringBuilder output,
            List<SqlBeautyResult.HighlightSpan> highlights,
            Set<String> keywords,
            Set<String> functions,
            Set<String> datatypes,
            String indent,
            String lineBreak,
            SqlBeautyRequest.KeywordCase keywordCase,
            SqlBeautyRequest.CommentPolicy commentPolicy
    ) {
        int depth = 0;
        int caseDepth = 0;
        boolean atLineStart = true;
        int outputLine = 1;
        int outputCol = 1;

        for (int i = 0; i < tokens.size(); i++) {
            SqlToken token = tokens.get(i);
            SqlToken prevToken = i > 0 ? tokens.get(i - 1) : null;
            SqlToken nextToken = i + 1 < tokens.size() ? tokens.get(i + 1) : null;

            switch (token.type()) {
                case WHITESPACE:
                    if (token.hasNewline()) {
                        atLineStart = true;
                    }
                    continue;

                case LINE_COMMENT:
                case BLOCK_COMMENT:
                    if (!atLineStart) {
                        output.append(" ");
                        outputCol++;
                    }
                    int commentStartLine = outputLine;
                    int commentStartCol = outputCol;
                    output.append(token.text());
                    int commentEndLine = outputLine;
                    int commentEndCol = outputCol + token.text().length();

                    int newlinesInComment = 0;
                    for (char cc : token.text().toCharArray()) {
                        if (cc == '\n') {
                            newlinesInComment++;
                        }
                    }
                    if (newlinesInComment > 0) {
                        outputLine += newlinesInComment;
                        int lastNewline = token.text().lastIndexOf('\n');
                        outputCol = token.text().length() - lastNewline;
                    } else {
                        outputCol += token.text().length();
                    }

                    if (highlights != null) {
                        highlights.add(new SqlBeautyResult.HighlightSpan(
                                SqlBeautyResult.TokenType.COMMENT,
                                commentStartLine,
                                commentStartCol,
                                commentEndLine,
                                commentEndCol,
                                token.text(),
                                token.text()
                        ));
                    }

                    output.append(lineBreak);
                    outputLine++;
                    outputCol = 1;
                    atLineStart = true;
                    continue;

                case STRING:
                case IDENTIFIER_QUOTED:
                    if (atLineStart) {
                        String currentIndent = indent.repeat(depth);
                        output.append(currentIndent);
                        outputCol += currentIndent.length();
                        atLineStart = false;
                    } else if (needsSpaceBefore(token, prevToken, nextToken)) {
                        output.append(" ");
                        outputCol++;
                    }

                    int strStartLine = outputLine;
                    int strStartCol = outputCol;
                    output.append(token.text());
                    int strEndLine = outputLine;
                    int strEndCol = outputCol + token.text().length();

                    int newlinesInStr = 0;
                    for (char sc : token.text().toCharArray()) {
                        if (sc == '\n') {
                            newlinesInStr++;
                        }
                    }
                    if (newlinesInStr > 0) {
                        outputLine += newlinesInStr;
                        int lastNewline = token.text().lastIndexOf('\n');
                        outputCol = token.text().length() - lastNewline;
                    } else {
                        outputCol += token.text().length();
                    }

                    if (highlights != null) {
                        highlights.add(new SqlBeautyResult.HighlightSpan(
                                SqlBeautyResult.TokenType.STRING,
                                strStartLine,
                                strStartCol,
                                strEndLine,
                                strEndCol,
                                token.text(),
                                token.text()
                        ));
                    }
                    continue;

                case NUMBER:
                    if (atLineStart) {
                        String currentIndent = indent.repeat(depth);
                        output.append(currentIndent);
                        outputCol += currentIndent.length();
                        atLineStart = false;
                    } else if (needsSpaceBefore(token, prevToken, nextToken)) {
                        output.append(" ");
                        outputCol++;
                    }
                    output.append(token.text());
                    outputCol += token.text().length();
                    if (highlights != null) {
                        highlights.add(new SqlBeautyResult.HighlightSpan(
                                SqlBeautyResult.TokenType.NUMBER,
                                outputLine,
                                outputCol - token.text().length(),
                                outputLine,
                                outputCol,
                                token.text(),
                                token.text()
                        ));
                    }
                    continue;

                case IDENTIFIER:
                    String textUpper = token.text().toUpperCase(Locale.ROOT);
                    boolean isKeyword = keywords.contains(textUpper);
                    boolean isDatatype = datatypes.contains(textUpper);
                    boolean isFunction = functions.contains(textUpper);

                    String formattedText;
                    if (isKeyword || isDatatype || isFunction) {
                        switch (keywordCase) {
                            case UPPER:
                                formattedText = textUpper;
                                break;
                            case LOWER:
                                formattedText = token.text().toLowerCase(Locale.ROOT);
                                break;
                            case PRESERVE:
                            default:
                                formattedText = token.text();
                                break;
                        }
                    } else {
                        formattedText = token.text();
                    }

                    boolean needsIndentBeforeKeyword = isKeyword
                            && INDENT_START_KEYWORDS.contains(textUpper)
                            && prevToken != null
                            && prevToken.type() != SqlTokenType.STATEMENT_TERMINATOR
                            && !atLineStart;

                    if (needsIndentBeforeKeyword) {
                        output.append(lineBreak);
                        outputLine++;
                        outputCol = 1;
                        atLineStart = true;
                    }

                    if (atLineStart) {
                        String currentIndent = indent.repeat(depth);
                        output.append(currentIndent);
                        outputCol += currentIndent.length();
                        atLineStart = false;
                    } else if (needsSpaceBefore(token, prevToken, nextToken)) {
                        output.append(" ");
                        outputCol++;
                    }

                    int identStartCol = outputCol;
                    output.append(formattedText);
                    int identEndCol = outputCol + formattedText.length();
                    outputCol = identEndCol;

                    if (highlights != null) {
                        SqlBeautyResult.TokenType highlightType = SqlBeautyResult.TokenType.IDENTIFIER;
                        if (isKeyword) {
                            highlightType = SqlBeautyResult.TokenType.KEYWORD;
                        } else if (isDatatype) {
                            highlightType = SqlBeautyResult.TokenType.DATATYPE;
                        } else if (isFunction) {
                            highlightType = SqlBeautyResult.TokenType.FUNCTION;
                        }
                        highlights.add(new SqlBeautyResult.HighlightSpan(
                                highlightType,
                                outputLine,
                                identStartCol,
                                outputLine,
                                identEndCol,
                                token.text(),
                                formattedText
                        ));
                    }

                    if (textUpper.equals("CASE")) {
                        caseDepth++;
                    }
                    if (textUpper.equals("END")) {
                        caseDepth = Math.max(0, caseDepth - 1);
                    }

                    continue;

                case PUNCTUATION:
                    String punctText = token.text();

                    if ("(".equals(punctText)) {
                        if (atLineStart) {
                            String currentIndent = indent.repeat(depth);
                            output.append(currentIndent);
                            outputCol += currentIndent.length();
                            atLineStart = false;
                        } else if (needsSpaceBefore(token, prevToken, nextToken)) {
                            output.append(" ");
                            outputCol++;
                        }
                        output.append("(");
                        outputCol++;

                        if (nextToken != null && !")".equals(nextToken.text())) {
                            depth++;
                            if (nextToken.type() != SqlTokenType.WHITESPACE) {
                                boolean shouldBreakAfterParen = shouldBreakAfterOpenParen(prevToken, nextToken);
                                if (shouldBreakAfterParen) {
                                    output.append(lineBreak);
                                    outputLine++;
                                    outputCol = 1;
                                    atLineStart = true;
                                }
                            }
                        }
                        continue;
                    }

                    if (")".equals(punctText)) {
                        depth = Math.max(0, depth - 1);
                        if (!atLineStart && shouldBreakBeforeCloseParen(prevToken)) {
                            output.append(lineBreak);
                            outputLine++;
                            outputCol = 1;
                            atLineStart = true;
                        }
                        if (atLineStart) {
                            String currentIndent = indent.repeat(depth);
                            output.append(currentIndent);
                            outputCol += currentIndent.length();
                            atLineStart = false;
                        }
                        output.append(")");
                        outputCol++;
                        continue;
                    }

                    if (",".equals(punctText)) {
                        output.append(",");
                        outputCol++;
                        if (nextToken != null && nextToken.type() != SqlTokenType.WHITESPACE
                                && nextToken.type() != SqlTokenType.LINE_COMMENT
                                && nextToken.type() != SqlTokenType.BLOCK_COMMENT) {
                            output.append(lineBreak);
                            outputLine++;
                            outputCol = 1;
                            atLineStart = true;
                        }
                        continue;
                    }

                    if (".".equals(punctText)) {
                        output.append(".");
                        outputCol++;
                        continue;
                    }

                    if (atLineStart) {
                        String currentIndent = indent.repeat(depth);
                        output.append(currentIndent);
                        outputCol += currentIndent.length();
                        atLineStart = false;
                    } else if (needsSpaceBefore(token, prevToken, nextToken)) {
                        output.append(" ");
                        outputCol++;
                    }
                    output.append(punctText);
                    outputCol += punctText.length();
                    continue;

                case OPERATOR:
                    String opText = token.text();
                    if (atLineStart) {
                        String currentIndent = indent.repeat(depth);
                        output.append(currentIndent);
                        outputCol += currentIndent.length();
                        atLineStart = false;
                    } else {
                        output.append(" ");
                        outputCol++;
                    }
                    output.append(opText);
                    outputCol += opText.length();
                    if (nextToken != null
                            && nextToken.type() != SqlTokenType.WHITESPACE
                            && nextToken.type() != SqlTokenType.PUNCTUATION
                            && !")".equals(nextToken.text())) {
                        output.append(" ");
                        outputCol++;
                    }
                    continue;

                case STATEMENT_TERMINATOR:
                    output.append(";");
                    outputCol++;
                    if (nextToken != null && nextToken.type() != SqlTokenType.WHITESPACE
                            && !isStatementClosingToken(nextToken)) {
                        output.append(lineBreak);
                        output.append(lineBreak);
                        outputLine += 2;
                        outputCol = 1;
                        atLineStart = true;
                    } else {
                        output.append(lineBreak);
                        outputLine++;
                        outputCol = 1;
                        atLineStart = true;
                    }
                    depth = 0;
                    caseDepth = 0;
                    continue;
            }
        }

        while (output.length() > 0 && (output.charAt(output.length() - 1) == '\n' || output.charAt(output.length() - 1) == '\r')) {
            output.setLength(output.length() - 1);
        }
    }

    private boolean needsSpaceBefore(SqlToken token, SqlToken prevToken, SqlToken nextToken) {
        if (prevToken == null) {
            return false;
        }

        SqlTokenType prevType = prevToken.type();
        String prevText = prevToken.text();
        String currText = token.text();
        SqlTokenType currType = token.type();

        if (prevType == SqlTokenType.WHITESPACE) {
            return false;
        }

        if (prevType == SqlTokenType.PUNCTUATION) {
            if (".".equals(prevText) || "(".equals(prevText)) {
                return false;
            }
            if ("[".equals(prevText)) {
                return false;
            }
        }

        if (currType == SqlTokenType.PUNCTUATION) {
            if (".".equals(currText) || ")".equals(currText) || ",".equals(currText)) {
                return false;
            }
            if ("]".equals(currText)) {
                return false;
            }
        }

        if (prevType == SqlTokenType.IDENTIFIER && currType == SqlTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == SqlTokenType.IDENTIFIER || currType == SqlTokenType.IDENTIFIER) {
            if (prevType == SqlTokenType.PUNCTUATION && ("(".equals(prevText) || "[".equals(prevText))) {
                return false;
            }
            if (currType == SqlTokenType.PUNCTUATION && (")".equals(currText) || ",".equals(currText) || "]".equals(currText))) {
                return false;
            }
            return true;
        }

        if (prevType == SqlTokenType.NUMBER || currType == SqlTokenType.NUMBER) {
            if (prevType == SqlTokenType.PUNCTUATION && ("(".equals(prevText) || ",".equals(prevText))) {
                return false;
            }
            return true;
        }

        if (prevType == SqlTokenType.STRING || currType == SqlTokenType.STRING) {
            if (prevType == SqlTokenType.PUNCTUATION && ("(".equals(prevText) || ",".equals(prevText))) {
                return false;
            }
            if (currType == SqlTokenType.PUNCTUATION && (")".equals(currText) || ",".equals(currText))) {
                return false;
            }
            return true;
        }

        return false;
    }

    private boolean shouldBreakAfterOpenParen(SqlToken prevToken, SqlToken nextToken) {
        if (prevToken == null) {
            return false;
        }

        String prevText = prevToken.text() != null ? prevToken.text().toUpperCase(Locale.ROOT) : "";

        if (prevText.equals("SELECT")) {
            return true;
        }
        if (prevText.equals("VALUES")) {
            return true;
        }
        if (prevText.equals("SET")) {
            return true;
        }
        if (nextToken != null) {
            String nextText = nextToken.text() != null ? nextToken.text().toUpperCase(Locale.ROOT) : "";
            if (INDENT_START_KEYWORDS.contains(nextText)) {
                return true;
            }
        }
        return false;
    }

    private boolean shouldBreakBeforeCloseParen(SqlToken prevToken) {
        if (prevToken == null) {
            return false;
        }
        String prevText = prevToken.text() != null ? prevToken.text().toUpperCase(Locale.ROOT) : "";
        if (INDENT_START_KEYWORDS.contains(prevText)) {
            return true;
        }
        return false;
    }

    private boolean isStatementClosingToken(SqlToken token) {
        if (token == null) {
            return true;
        }
        if (token.type() == SqlTokenType.STATEMENT_TERMINATOR) {
            return true;
        }
        String textUpper = token.text() != null ? token.text().toUpperCase(Locale.ROOT) : "";
        return "END".equals(textUpper) || ";".equals(textUpper);
    }

    private boolean isIdentifierStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c == '@' || c == '#' || c == '$';
    }

    private boolean isIdentifierChar(char c) {
        return isIdentifierStart(c) || (c >= '0' && c <= '9');
    }

    private boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    private int countLines(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        int count = 1;
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '\n') {
                count++;
                i++;
            } else if (c == '\r') {
                count++;
                if (i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    i++;
                }
                i++;
            } else {
                i++;
            }
        }
        return count;
    }

    private String truncateForError(String s) {
        if (s == null) {
            return "";
        }
        if (s.length() <= 100) {
            return s;
        }
        return s.substring(0, 100) + "...";
    }

    private enum SqlTokenType {
        WHITESPACE,
        IDENTIFIER,
        IDENTIFIER_QUOTED,
        STRING,
        NUMBER,
        OPERATOR,
        PUNCTUATION,
        LINE_COMMENT,
        BLOCK_COMMENT,
        STATEMENT_TERMINATOR
    }

    private record SqlToken(
            SqlTokenType type,
            String text,
            int line,
            int column,
            boolean hasNewline
    ) {
    }
}
