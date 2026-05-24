package com.devtools.sqlparam;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SQL WHERE 子句解析器。
 * 职责单源：字符串状态机、WHERE 定位、占位符/字面量识别、拼接检测。
 * 禁止在 Service 或 Controller 中复制第二套字符串扫描或相等语义。
 *
 * 与任务 018 SQL 排版职责差异：
 *   - 本解析器仅扫描字符串/注释边界，不做完整 SQL 词法分析；
 *   - 不依赖 018 的任何状态机，禁止跨包复写；
 *   - 仅分析不改写，输出分析结果而非格式化文本。
 *
 * 字符串状态机：
 *   - 状态 NORMAL -> STRING -> NORMAL
 *   - 转义规则：ANSI 风格 '' 表示单引号，不支持反斜杠转义；
 *   - 行注释 -- 到行尾，块注释 /* 到 *\/，注释内的内容均不参与分析；
 *   - 字符串内的 AND/OR/SELECT/WHERE 等关键字静默忽略，不计为谓词边界。
 *
 * 最坏情况字节与深度上界：
 *   - 单语句最多 MAX_STATEMENT_BYTES 字节；
 *   - 括号嵌套最多 MAX_NESTING_DEPTH 层，解析阶段实时计数拒绝。
 *
 * 并发语义：仅对输入字符串构造只读快照，无副作用，线程安全。
 */
public class SqlParamParser {

    private final String sql;
    private final SqlParamDialect dialect;
    private final boolean analyzeSubquery;

    private final List<WhereClause> whereClauses = new ArrayList<>();
    private final List<SqlParamApiResponse.Warning> warnings = new ArrayList<>();

    public SqlParamParser(String sql, SqlParamDialect dialect, boolean analyzeSubquery) {
        this.sql = sql;
        this.dialect = dialect;
        this.analyzeSubquery = analyzeSubquery;
    }

    /**
     * 中文说明：解析主入口。
     * 执行顺序：
     *   1) 字节数校验 -> 2) 全量字符串/注释边界标记 ->
     *   3) WHERE 关键字定位（排除字符串内） -> 4) 对每个 WHERE 扫描谓词内的字面量/占位符。
     * 存储过程 EXEC 动态 SQL 标记：若检测到 EXEC/EXECUTE 后跟字符串拼接，置信度降为 LOW。
     */
    public ParseResult parse() {
        byte[] bytes = sql.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > SqlParamLimits.MAX_STATEMENT_BYTES) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.INPUT_TOO_LARGE,
                    "statement too large",
                    "max=" + SqlParamLimits.MAX_STATEMENT_BYTES + ", actual=" + bytes.length);
        }

        boolean[] inString = new boolean[sql.length()];
        boolean[] inComment = new boolean[sql.length()];
        markStringAndCommentBoundaries(inString, inComment);

        detectExecDynamicSql(inString, inComment);

        List<Integer> wherePositions = findWherePositions(inString, inComment);

        int clauseIndex = 0;
        for (int wherePos : wherePositions) {
            WhereClause clause = parseWhereClause(clauseIndex++, wherePos, inString, inComment);
            if (clause != null) {
                whereClauses.add(clause);
            }
        }

        detectPlaceholderMismatch();

        return new ParseResult(
                Collections.unmodifiableList(whereClauses),
                Collections.unmodifiableList(warnings));
    }

    /**
     * 中文说明：标记字符串与注释边界。
     * 状态机线性扫描 O(n)，不回溯。
     * 字符串转义：ANSI 风格 '' 视为单引号字符，不退出字符串状态。
     * 注释内的所有内容不计入后续分析。
     */
    private void markStringAndCommentBoundaries(boolean[] inString, boolean[] inComment) {
        int i = 0;
        int len = sql.length();
        boolean inStr = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        while (i < len) {
            char c = sql.charAt(i);

            if (inLineComment) {
                inComment[i] = true;
                if (c == '\n') {
                    inLineComment = false;
                }
                i++;
                continue;
            }

            if (inBlockComment) {
                inComment[i] = true;
                if (c == '*' && i + 1 < len && sql.charAt(i + 1) == '/') {
                    inComment[i + 1] = true;
                    inBlockComment = false;
                    i += 2;
                } else {
                    i++;
                }
                continue;
            }

            if (inStr) {
                inString[i] = true;
                if (c == '\'') {
                    if (i + 1 < len && sql.charAt(i + 1) == '\'') {
                        inString[i + 1] = true;
                        i += 2;
                        continue;
                    }
                    inStr = false;
                }
                i++;
                continue;
            }

            if (c == '\'') {
                inStr = true;
                inString[i] = true;
                i++;
                continue;
            }

            if (c == '-' && i + 1 < len && sql.charAt(i + 1) == '-') {
                inLineComment = true;
                inComment[i] = true;
                inComment[i + 1] = true;
                i += 2;
                continue;
            }

            if (c == '/' && i + 1 < len && sql.charAt(i + 1) == '*') {
                inBlockComment = true;
                inComment[i] = true;
                inComment[i + 1] = true;
                i += 2;
                continue;
            }

            i++;
        }

        if (inStr) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.TRUNCATED_STRING,
                    "unterminated string literal",
                    "string not closed at end of input");
        }
    }

    /**
     * 中文说明：检测存储过程 EXEC 动态 SQL 模式。
     * 若检测到 EXEC/EXECUTE 后存在字符串拼接或变量拼接模式，置信度降为 LOW 并发出警告。
     * 禁止将 EXEC 动态 SQL 静默当作静态 WHERE 处理。
     * 支持检测 sp_executesql 等存储过程调用中的动态 SQL。
     */
    private void detectExecDynamicSql(boolean[] inString, boolean[] inComment) {
        int i = 0;
        int len = sql.length();
        while (i < len) {
            if (inString[i] || inComment[i]) {
                i++;
                continue;
            }
            if (startsWithIgnoreCase(i, "EXEC") || startsWithIgnoreCase(i, "EXECUTE")) {
                int execEnd = i + (startsWithIgnoreCase(i, "EXECUTE") ? 7 : 4);
                if (execEnd < len && !Character.isJavaIdentifierPart(sql.charAt(execEnd))) {
                    int j = execEnd;
                    while (j < len && !inString[j] && !inComment[j]
                            && (Character.isWhitespace(sql.charAt(j))
                            || Character.isJavaIdentifierPart(sql.charAt(j))
                            || sql.charAt(j) == '.'
                            || sql.charAt(j) == '@'
                            || sql.charAt(j) == 'N')) {
                        j++;
                    }
                    while (j < len && (inString[j] || inComment[j] || Character.isWhitespace(sql.charAt(j)))) {
                        j++;
                    }
                    if (j < len) {
                        char c = sql.charAt(j);
                        if (c == '+' || c == '|') {
                            warnings.add(new SqlParamApiResponse.Warning(
                                    "DYNAMIC_SQL_EXEC",
                                    "WARNING",
                                    "detected EXEC dynamic SQL pattern; WHERE analysis has LOW confidence",
                                    i));
                        }
                    }
                }
            }
            i++;
        }
    }

    /**
     * 中文说明：定位所有 WHERE 关键字位置（排除字符串和注释内）。
     * 仅识别独立的 WHERE 单词，不识别标识符中的 WHERE 子串。
     * 子查询 WHERE：当 analyzeSubquery=true 时，括号内的 WHERE 也计入。
     */
    private List<Integer> findWherePositions(boolean[] inString, boolean[] inComment) {
        List<Integer> positions = new ArrayList<>();
        int len = sql.length();
        int i = 0;
        int parenDepth = 0;
        while (i < len) {
            if (inString[i] || inComment[i]) {
                i++;
                continue;
            }
            char c = sql.charAt(i);
            if (c == '(') {
                parenDepth++;
                i++;
                continue;
            }
            if (c == ')') {
                parenDepth--;
                i++;
                continue;
            }
            if (!analyzeSubquery && parenDepth > 0) {
                i++;
                continue;
            }
            if (startsWithIgnoreCase(i, "WHERE")) {
                if (i > 0 && Character.isJavaIdentifierPart(sql.charAt(i - 1))) {
                    i++;
                    continue;
                }
                int end = i + 5;
                if (end < len && Character.isJavaIdentifierPart(sql.charAt(end))) {
                    i++;
                    continue;
                }
                positions.add(i);
                i = end;
                continue;
            }
            i++;
        }
        return positions;
    }

    /**
     * 中文说明：解析单个 WHERE 子句中的谓词。
     * 从 WHERE 关键字后开始扫描，直到语句结束（遇到 ; 或字符串末尾）或下一个顶级关键字。
     * 括号嵌套实时计数，超过 MAX_NESTING_DEPTH 时立即抛出 DEPTH_EXCEEDED。
     */
    private WhereClause parseWhereClause(int clauseIndex, int whereStart, boolean[] inString, boolean[] inComment) {
        int len = sql.length();
        int i = whereStart + 5;

        int parenDepth = 0;
        int startPos = i;
        int endPos = len;

        List<Literal> literals = new ArrayList<>();
        List<Placeholder> placeholders = new ArrayList<>();

        while (i < len) {
            if (inString[i]) {
                int strStart = i;
                while (i < len && inString[i]) {
                    i++;
                }
                literals.add(new Literal(strStart, i, "STRING", sql.substring(strStart, i)));
                continue;
            }

            if (inComment[i]) {
                i++;
                continue;
            }

            char c = sql.charAt(i);

            if (c == '(') {
                parenDepth++;
                if (parenDepth > SqlParamLimits.MAX_NESTING_DEPTH) {
                    throw new SqlParamException(
                            SqlParamException.ErrorCode.DEPTH_EXCEEDED,
                            "parenthesis depth exceeded",
                            "max=" + SqlParamLimits.MAX_NESTING_DEPTH + ", at position " + i);
                }
                i++;
                continue;
            }

            if (c == ')') {
                parenDepth--;
                i++;
                continue;
            }

            if (c == ';' && parenDepth == 0) {
                endPos = i;
                break;
            }

            if (!analyzeSubquery && parenDepth > 0) {
                i++;
                continue;
            }

            if (parenDepth == 0) {
                if (startsWithIgnoreCase(i, "ORDER")
                        || startsWithIgnoreCase(i, "GROUP")
                        || startsWithIgnoreCase(i, "HAVING")
                        || startsWithIgnoreCase(i, "LIMIT")
                        || startsWithIgnoreCase(i, "UNION")
                        || startsWithIgnoreCase(i, "INTERSECT")
                        || startsWithIgnoreCase(i, "EXCEPT")) {
                    if (i == 0 || !Character.isJavaIdentifierPart(sql.charAt(i - 1))) {
                        endPos = i;
                        break;
                    }
                }
            }

            if (c == '?') {
                placeholders.add(new Placeholder(i, "QMARK", null));
                i++;
                continue;
            }

            if (c == ':') {
                int nameStart = i + 1;
                int nameEnd = nameStart;
                while (nameEnd < len && Character.isJavaIdentifierPart(sql.charAt(nameEnd))) {
                    nameEnd++;
                }
                String name = nameStart < nameEnd ? sql.substring(nameStart, nameEnd) : "";
                placeholders.add(new Placeholder(i, "COLON", name));
                i = nameEnd;
                continue;
            }

            if (c == '@') {
                int nameStart = i + 1;
                int nameEnd = nameStart;
                while (nameEnd < len && Character.isJavaIdentifierPart(sql.charAt(nameEnd))) {
                    nameEnd++;
                }
                String name = nameStart < nameEnd ? sql.substring(nameStart, nameEnd) : "";
                placeholders.add(new Placeholder(i, "AT_SIGN", name));
                i = nameEnd;
                continue;
            }

            if (Character.isDigit(c) || (c == '-' && i + 1 < len && Character.isDigit(sql.charAt(i + 1)))) {
                int numStart = i;
                while (i < len && (Character.isDigit(sql.charAt(i)) || sql.charAt(i) == '.'
                        || sql.charAt(i) == 'e' || sql.charAt(i) == 'E'
                        || sql.charAt(i) == '+' || sql.charAt(i) == '-')) {
                    i++;
                }
                if (i > numStart) {
                    literals.add(new Literal(numStart, i, "NUMBER", sql.substring(numStart, i)));
                    continue;
                }
            }

            if (c == '+' || c == '|') {
                int j = i - 1;
                while (j >= 0 && (inComment[j] || Character.isWhitespace(sql.charAt(j)))) {
                    j--;
                }
                if (j >= 0) {
                    char prev = sql.charAt(j);
                    if (prev == '\'' || Character.isDigit(prev) || prev == '?' || prev == ')') {
                        warnings.add(new SqlParamApiResponse.Warning(
                                "STRING_CONCAT",
                                "WARNING",
                                "detected possible SQL injection concat pattern near position " + i,
                                i));
                    }
                }
            }

            i++;
        }

        return new WhereClause(
                clauseIndex,
                startPos,
                endPos,
                Collections.unmodifiableList(literals),
                Collections.unmodifiableList(placeholders));
    }

    /**
     * 中文说明：检测占位符风格混用冲突。
     * 若同一 WHERE 子句中出现多种占位符风格（如 ? 与 :name 混用），发出 CONFLICT 警告。
     */
    private void detectPlaceholderMismatch() {
        for (WhereClause clause : whereClauses) {
            boolean hasQmark = false;
            boolean hasColon = false;
            boolean hasAtSign = false;
            for (Placeholder p : clause.placeholders()) {
                switch (p.style()) {
                    case "QMARK" -> hasQmark = true;
                    case "COLON" -> hasColon = true;
                    case "AT_SIGN" -> hasAtSign = true;
                }
            }
            int styleCount = (hasQmark ? 1 : 0) + (hasColon ? 1 : 0) + (hasAtSign ? 1 : 0);
            if (styleCount > 1) {
                warnings.add(new SqlParamApiResponse.Warning(
                        "PLACEHOLDER_MIX",
                        "ERROR",
                        "mixed placeholder styles in WHERE clause " + clause.clauseIndex(),
                        clause.startOffset()));
            }
        }
    }

    private boolean startsWithIgnoreCase(int pos, String prefix) {
        if (pos + prefix.length() > sql.length()) {
            return false;
        }
        for (int k = 0; k < prefix.length(); k++) {
            if (Character.toLowerCase(sql.charAt(pos + k)) != Character.toLowerCase(prefix.charAt(k))) {
                return false;
            }
        }
        return true;
    }

    /** 中文说明：WHERE 子句解析结果（内部使用）。 */
    public record WhereClause(
            int clauseIndex,
            int startOffset,
            int endOffset,
            List<Literal> literals,
            List<Placeholder> placeholders) {
    }

    /** 中文说明：字面量（内部使用）。 */
    public record Literal(
            int startOffset,
            int endOffset,
            String type,
            String rawValue) {
    }

    /** 中文说明：占位符（内部使用）。 */
    public record Placeholder(
            int startOffset,
            String style,
            String name) {
    }

    /** 中文说明：完整解析结果。 */
    public record ParseResult(
            List<WhereClause> whereClauses,
            List<SqlParamApiResponse.Warning> warnings) {
    }
}
