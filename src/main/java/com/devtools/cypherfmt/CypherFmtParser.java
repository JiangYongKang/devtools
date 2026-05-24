package com.devtools.cypherfmt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cypher 查询词法分析与子句解析器。
 * 职责单源：词法切分、括号栈平衡检查、字符串转义处理、关键字识别、参数摘要、子句边界定位。
 * 禁止在 Service 或 Controller 层复制第二套关键字相等语义或括号匹配逻辑。
 *
 * 与任务 018 SQL 排版、087 图拓扑排序的差异：
 * - 018 解析器识别 SQL 关键字（SELECT/FROM/JOIN），本任务识别 Cypher 子句（MATCH/WHERE/RETURN），关键字集合正交。
 * - 087 解析器处理边/顶点表，本任务处理 pattern 表达式括号栈，语义无重叠。
 * - 本解析器命名空间 com.devtools.cypherfmt，不读取其他任务包内字段。
 *
 * 并发语义：所有 parse 方法均为纯函数，只读输入，无副作用，线程安全。
 */
public final class CypherFmtParser {

    private static final Set<String> CLAUSE_KEYWORD_SET;

    static {
        Set<String> s = new HashSet<>();
        for (String kw : CypherFmtLimits.CLAUSE_KEYWORDS) {
            s.add(kw);
        }
        CLAUSE_KEYWORD_SET = Collections.unmodifiableSet(s);
    }

    private CypherFmtParser() {
    }

    /**
     * 中文说明：Cypher 查询解析入口。
     * pattern 括号栈策略：( ) [ ] { } 三类括号共用同一栈检查平衡，类型不匹配时报错；
     * 字符串转义策略：单引号 ' 与双引号 " 均支持，内部转义符 \' \" 处理；
     * 子句起始关键字集合：CLAUSE_KEYWORD_SET，仅在行首或空白后识别为子句起始；
     * 最坏情况深度上界：MAX_NESTING_DEPTH，超过即抛 DEPTH_REJECTED；
     * 最坏情况字节上界：MAX_QUERY_BYTES，入口已由 Service 检查。
     *
     * @param cypherText 原始 Cypher 查询文本
     * @return ParseResult 包含 token 列表、子句边界、参数摘要、诊断、最大嵌套深度
     */
    public static ParseResult parse(String cypherText) {
        if (cypherText == null || cypherText.isEmpty()) {
            return new ParseResult(
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    0,
                    true);
        }

        List<Token> tokens = new ArrayList<>();
        List<CypherFmtApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        Map<String, List<Integer>> paramPositions = new HashMap<>();
        List<CypherFmtApiResponse.ClauseBoundary> clauseBoundaries = new ArrayList<>();
        Deque<BracketEntry> bracketStack = new LinkedList<>();
        int maxDepth = 0;
        int currentDepth = 0;

        int pos = 0;
        int len = cypherText.length();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean escapeNext = false;
        int clauseStartPos = -1;
        String currentClause = null;
        int currentClauseIndent = 0;

        while (pos < len) {
            char c = cypherText.charAt(pos);

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    tokens.add(new Token(TokenType.COMMENT, pos, pos + 1, "\n"));
                } else {
                    tokens.add(new Token(TokenType.COMMENT, pos, pos + 1, String.valueOf(c)));
                }
                pos++;
                continue;
            }

            if (inBlockComment) {
                if (c == '*' && pos + 1 < len && cypherText.charAt(pos + 1) == '/') {
                    inBlockComment = false;
                    tokens.add(new Token(TokenType.COMMENT, pos, pos + 2, "*/"));
                    pos += 2;
                } else {
                    tokens.add(new Token(TokenType.COMMENT, pos, pos + 1, String.valueOf(c)));
                    pos++;
                }
                continue;
            }

            if (inSingleQuote) {
                if (escapeNext) {
                    escapeNext = false;
                    tokens.add(new Token(TokenType.STRING_CONTENT, pos, pos + 1, String.valueOf(c)));
                    pos++;
                    continue;
                }
                if (c == '\\') {
                    escapeNext = true;
                    tokens.add(new Token(TokenType.STRING_ESCAPE, pos, pos + 1, "\\"));
                    pos++;
                    continue;
                }
                if (c == '\'') {
                    inSingleQuote = false;
                    tokens.add(new Token(TokenType.QUOTE_CLOSE, pos, pos + 1, "'"));
                    pos++;
                    continue;
                }
                tokens.add(new Token(TokenType.STRING_CONTENT, pos, pos + 1, String.valueOf(c)));
                pos++;
                continue;
            }

            if (inDoubleQuote) {
                if (escapeNext) {
                    escapeNext = false;
                    tokens.add(new Token(TokenType.STRING_CONTENT, pos, pos + 1, String.valueOf(c)));
                    pos++;
                    continue;
                }
                if (c == '\\') {
                    escapeNext = true;
                    tokens.add(new Token(TokenType.STRING_ESCAPE, pos, pos + 1, "\\"));
                    pos++;
                    continue;
                }
                if (c == '"') {
                    inDoubleQuote = false;
                    tokens.add(new Token(TokenType.QUOTE_CLOSE, pos, pos + 1, "\""));
                    pos++;
                    continue;
                }
                tokens.add(new Token(TokenType.STRING_CONTENT, pos, pos + 1, String.valueOf(c)));
                pos++;
                continue;
            }

            if (c == '/' && pos + 1 < len && cypherText.charAt(pos + 1) == '/') {
                inLineComment = true;
                tokens.add(new Token(TokenType.COMMENT, pos, pos + 2, "//"));
                pos += 2;
                continue;
            }

            if (c == '/' && pos + 1 < len && cypherText.charAt(pos + 1) == '*') {
                inBlockComment = true;
                tokens.add(new Token(TokenType.COMMENT, pos, pos + 2, "/*"));
                pos += 2;
                continue;
            }

            if (c == '\'') {
                inSingleQuote = true;
                tokens.add(new Token(TokenType.QUOTE_OPEN, pos, pos + 1, "'"));
                pos++;
                continue;
            }

            if (c == '"') {
                inDoubleQuote = true;
                tokens.add(new Token(TokenType.QUOTE_OPEN, pos, pos + 1, "\""));
                pos++;
                continue;
            }

            if (c == '(' || c == '[' || c == '{') {
                bracketStack.push(new BracketEntry(c, pos));
                currentDepth++;
                if (currentDepth > maxDepth) {
                    maxDepth = currentDepth;
                }
                if (currentDepth > CypherFmtLimits.MAX_NESTING_DEPTH) {
                    throw new CypherFmtException(
                            CypherFmtException.ErrorCode.DEPTH_REJECTED,
                            "nesting depth exceeded limit",
                            "max=" + CypherFmtLimits.MAX_NESTING_DEPTH + ", actual=" + currentDepth,
                            pos);
                }
                tokens.add(new Token(TokenType.BRACKET_OPEN, pos, pos + 1, String.valueOf(c)));
                pos++;
                continue;
            }

            if (c == ')' || c == ']' || c == '}') {
                char expectedOpen = switch (c) {
                    case ')' -> '(';
                    case ']' -> '[';
                    case '}' -> '{';
                    default -> ' ';
                };
                if (bracketStack.isEmpty() || bracketStack.peek().bracket != expectedOpen) {
                    diagnostics.add(new CypherFmtApiResponse.Diagnostic(
                            "BRACKET_MISMATCH",
                            "ERROR",
                            "unmatched closing bracket: " + c,
                            pos));
                } else {
                    bracketStack.pop();
                    currentDepth = Math.max(0, currentDepth - 1);
                }
                tokens.add(new Token(TokenType.BRACKET_CLOSE, pos, pos + 1, String.valueOf(c)));
                pos++;
                continue;
            }

            if (c == '$') {
                int nameStart = pos;
                pos++;
                while (pos < len && (Character.isLetterOrDigit(cypherText.charAt(pos))
                        || cypherText.charAt(pos) == '_')) {
                    pos++;
                }
                String paramName = cypherText.substring(nameStart, pos);
                String originalName = paramName.substring(1);
                tokens.add(new Token(TokenType.PARAM, nameStart, pos, paramName));
                paramPositions.computeIfAbsent(originalName, k -> new ArrayList<>()).add(nameStart);
                continue;
            }

            if (Character.isWhitespace(c)) {
                int wsStart = pos;
                while (pos < len && Character.isWhitespace(cypherText.charAt(pos))) {
                    pos++;
                }
                tokens.add(new Token(TokenType.WHITESPACE, wsStart, pos, cypherText.substring(wsStart, pos)));
                continue;
            }

            if (Character.isLetter(c) || c == '_') {
                int wordStart = pos;
                while (pos < len && (Character.isLetterOrDigit(cypherText.charAt(pos))
                        || cypherText.charAt(pos) == '_')) {
                    pos++;
                }
                String word = cypherText.substring(wordStart, pos);
                String upperWord = word.toUpperCase();

                boolean isClauseStart = false;
                if (CLAUSE_KEYWORD_SET.contains(upperWord)) {
                    boolean precededByWhitespace = tokens.isEmpty();
                    if (!precededByWhitespace && !tokens.isEmpty()) {
                        Token last = tokens.get(tokens.size() - 1);
                        precededByWhitespace = last.type == TokenType.WHITESPACE;
                    }
                    isClauseStart = precededByWhitespace;
                }

                if (isClauseStart) {
                    if (currentClause != null) {
                        clauseBoundaries.add(new CypherFmtApiResponse.ClauseBoundary(
                                currentClause,
                                clauseStartPos,
                                wordStart,
                                currentClauseIndent));
                    }
                    currentClause = upperWord;
                    clauseStartPos = wordStart;
                    currentClauseIndent = currentDepth;
                    tokens.add(new Token(TokenType.CLAUSE_KEYWORD, wordStart, pos, upperWord));
                } else {
                    tokens.add(new Token(TokenType.IDENTIFIER, wordStart, pos, word));
                }
                continue;
            }

            tokens.add(new Token(TokenType.OPERATOR, pos, pos + 1, String.valueOf(c)));
            pos++;
        }

        if (currentClause != null) {
            clauseBoundaries.add(new CypherFmtApiResponse.ClauseBoundary(
                    currentClause,
                    clauseStartPos,
                    len,
                    currentClauseIndent));
        }

        if (!bracketStack.isEmpty()) {
            BracketEntry unclosed = bracketStack.peek();
            diagnostics.add(new CypherFmtApiResponse.Diagnostic(
                    "UNCLOSED_BRACKET",
                    "ERROR",
                    "unclosed bracket: " + unclosed.bracket,
                    unclosed.position));
        }

        if (inSingleQuote) {
            diagnostics.add(new CypherFmtApiResponse.Diagnostic(
                    "UNCLOSED_SINGLE_QUOTE",
                    "ERROR",
                    "unclosed single quote string",
                    findLastQuotePos(cypherText, '\'')));
        }

        if (inDoubleQuote) {
            diagnostics.add(new CypherFmtApiResponse.Diagnostic(
                    "UNCLOSED_DOUBLE_QUOTE",
                    "ERROR",
                    "unclosed double quote string",
                    findLastQuotePos(cypherText, '"')));
        }

        if (inBlockComment) {
            diagnostics.add(new CypherFmtApiResponse.Diagnostic(
                    "UNCLOSED_BLOCK_COMMENT",
                    "WARNING",
                    "unclosed block comment",
                    findLastBlockCommentStart(cypherText)));
        }

        List<CypherFmtApiResponse.ParamSummary> paramSummaries = new ArrayList<>();
        for (Map.Entry<String, List<Integer>> entry : paramPositions.entrySet()) {
            String originalName = entry.getKey();
            String maskedName = maskParamName(originalName);
            List<Integer> positions = Collections.unmodifiableList(entry.getValue());
            paramSummaries.add(new CypherFmtApiResponse.ParamSummary(
                    originalName,
                    maskedName,
                    positions,
                    positions.size()));
        }
        paramSummaries.sort((a, b) -> a.positions().get(0) - b.positions().get(0));

        boolean hasError = diagnostics.stream().anyMatch(d -> "ERROR".equals(d.severity()));

        return new ParseResult(
                Collections.unmodifiableList(tokens),
                Collections.unmodifiableList(clauseBoundaries),
                Collections.unmodifiableList(paramSummaries),
                Collections.unmodifiableList(diagnostics),
                maxDepth,
                !hasError);
    }

    /**
     * 中文说明：参数名掩码策略。
     * KEEP_FIRST_CHARS：保留首 N 字符，其余替换为 ***；
     * 若参数名长度 <= N，则全部替换为 ***。
     */
    private static String maskParamName(String originalName) {
        if ("MASK".equals(CypherFmtLimits.PARAM_MASK_STRATEGY)) {
            return "***";
        }
        if (originalName.length() <= CypherFmtLimits.PARAM_MASK_KEEP_CHARS) {
            return "***";
        }
        return originalName.substring(0, CypherFmtLimits.PARAM_MASK_KEEP_CHARS) + "***";
    }

    private static int findLastQuotePos(String text, char quote) {
        for (int i = text.length() - 1; i >= 0; i--) {
            if (text.charAt(i) == quote && (i == 0 || text.charAt(i - 1) != '\\')) {
                return i;
            }
        }
        return -1;
    }

    private static int findLastBlockCommentStart(String text) {
        for (int i = text.length() - 2; i >= 0; i--) {
            if (text.charAt(i) == '/' && text.charAt(i + 1) == '*') {
                return i;
            }
        }
        return -1;
    }

    /**
     * 中文说明：括号栈条目。
     * 记录括号字符与起始位置，用于未闭合括号定位报错。
     */
    private record BracketEntry(char bracket, int position) {
    }

    public enum TokenType {
        WHITESPACE,
        CLAUSE_KEYWORD,
        IDENTIFIER,
        BRACKET_OPEN,
        BRACKET_CLOSE,
        QUOTE_OPEN,
        QUOTE_CLOSE,
        STRING_CONTENT,
        STRING_ESCAPE,
        OPERATOR,
        PARAM,
        COMMENT
    }

    public record Token(
            TokenType type,
            int startOffset,
            int endOffset,
            String value) {
    }

    /**
     * 中文说明：解析结果。
     * tokens 用于排版；clauseBoundaries 用于子句摘要；
     * paramSummaries 用于参数摘要；diagnostics 包含 parse 失败位置；
     * maxNestingDepth 用于深度超限判定。
     */
    public record ParseResult(
            List<Token> tokens,
            List<CypherFmtApiResponse.ClauseBoundary> clauseBoundaries,
            List<CypherFmtApiResponse.ParamSummary> paramSummaries,
            List<CypherFmtApiResponse.Diagnostic> diagnostics,
            int maxNestingDepth,
            boolean success) {
    }
}
