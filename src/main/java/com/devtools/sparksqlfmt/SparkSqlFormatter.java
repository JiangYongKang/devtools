package com.devtools.sparksqlfmt;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Spark SQL 核心格式化器。
 * 职责单源：CTE 链识别与摘要、缩进排版、关键字大小写转换、子查询缩进。
 * 基于 SparkSqlLexer 的 token 流进行格式化，禁止在本层复制第二套词法扫描逻辑。
 *
 * 缩进规则：
 * - CTE WITH 后每个 CTE 定义缩进一层
 * - CTE AS 后括号内的 SELECT 缩进一层
 * - 主 SELECT 的 FROM/WHERE/GROUP BY/ORDER BY 子句换行并缩进
 * - 子查询（括号内的 SELECT）缩进一层
 *
 * 与任务 018/190 差异：
 * - 018 支持多方言关键字集合，本任务固定 Spark SQL 关键字切片。
 * - 190 Flink SQL 的窗口函数有特殊缩进规则，本任务不支持。
 * - 本任务输出 CTE 链摘要，018/190 不提供。
 *
 * 流式排版说明：基于 token 流单次遍历，用 StringBuilder 增量输出，避免整脚本多次拷贝。
 * 最坏情况深度与字节上界：深度 O(maxNestingDepth)，内存 O(n)，n 为输入字符数。
 */
public class SparkSqlFormatter {

    private static final Set<String> TOP_LEVEL_KEYWORDS = Set.of(
            "SELECT", "FROM", "WHERE", "GROUP", "HAVING", "ORDER",
            "LIMIT", "OFFSET", "UNION", "EXCEPT", "INTERSECT"
    );

    private final List<SparkSqlLexer.Token> tokens;
    private final SparkSqlFmtApiRequest.KeywordCase keywordCase;
    private final int indentWidth;
    private final SparkSqlFmtApiRequest.CommentPolicy commentPolicy;
    private final boolean uppercasedInBackticks;

    private final StringBuilder output = new StringBuilder();
    private final List<SparkSqlFmtApiResponse.CteSummary> cteChain = new ArrayList<>();
    private final List<SparkSqlFmtApiResponse.Diagnostic> diagnostics = new ArrayList<>();
    private int currentIndent = 0;
    private int parenLevel = 0;

    /**
     * 中文说明：构造格式化器。
     * 反引号标识符处理：默认不修改内部内容，除非 uppercasedInBackticks=true。
     * 字符串/注释状态机：完全由 Lexer 处理，本层只根据 token 类型决定输出策略。
     * CTE 命名边界：WITH 后的标识符即为 CTE 名称，直到 AS ( 结束定义。
     *
     * @param tokens               词法分析后的 token 列表
     * @param keywordCase          关键字大小写策略
     * @param indentWidth          缩进宽度（空格数）
     * @param commentPolicy        注释保留策略
     * @param uppercasedInBackticks 反引号内关键字是否大写
     */
    public SparkSqlFormatter(
            List<SparkSqlLexer.Token> tokens,
            SparkSqlFmtApiRequest.KeywordCase keywordCase,
            int indentWidth,
            SparkSqlFmtApiRequest.CommentPolicy commentPolicy,
            boolean uppercasedInBackticks) {
        this.tokens = tokens;
        this.keywordCase = keywordCase;
        this.indentWidth = indentWidth;
        this.commentPolicy = commentPolicy;
        this.uppercasedInBackticks = uppercasedInBackticks;
    }

    /**
     * 中文说明：执行格式化。
     * 单遍 token 流处理，O(n) 时间复杂度。
     * CTE 识别逻辑：WITH 关键字后，收集逗号分隔的 CTE 定义。
     *
     * @return 格式化后的 SQL 文本
     */
    public String format() {
        Map<String, CteInfo> cteMap = detectCteChain();

        int i = 0;
        boolean afterNewline = false;
        boolean inCteDefinition = false;

        Set<String> cteNames = cteMap.keySet();

        while (i < tokens.size()) {
            SparkSqlLexer.Token token = tokens.get(i);

            switch (token.type()) {
                case KEYWORD:
                    String keywordText = applyCase(token.text());
                    String upperKeyword = keywordText.toUpperCase();

                    if ("WITH".equals(upperKeyword) && parenLevel == 0) {
                        appendIndent();
                        output.append(keywordText);
                        output.append('\n');
                        afterNewline = true;
                        currentIndent++;
                        inCteDefinition = true;
                    } else if (inCteDefinition && parenLevel == 0 && "AS".equals(upperKeyword)) {
                        output.append(' ');
                        output.append(keywordText);
                        output.append(' ');
                    } else if (TOP_LEVEL_KEYWORDS.contains(upperKeyword) && parenLevel <= 1) {
                        if (!afterNewline && parenLevel == 0) {
                            output.append('\n');
                            afterNewline = true;
                        }
                        if (parenLevel == 0) {
                            currentIndent = 0;
                        }
                        if (afterNewline) {
                            appendIndent();
                        }
                        output.append(keywordText);

                        if (parenLevel <= 1) {
                            output.append('\n');
                            afterNewline = true;
                            currentIndent++;
                        } else {
                            output.append(' ');
                            afterNewline = false;
                        }
                    } else if ("BY".equals(upperKeyword)) {
                        output.append(' ');
                        output.append(keywordText);
                        output.append('\n');
                        afterNewline = true;
                        currentIndent++;
                    } else if ("END".equals(upperKeyword)) {
                        output.append(' ');
                        output.append(keywordText);
                        afterNewline = false;
                    } else {
                        if (afterNewline) {
                            appendIndent();
                        } else {
                            output.append(' ');
                        }
                        output.append(keywordText);
                        afterNewline = false;
                    }
                    break;

                case IDENTIFIER:
                    String identText = token.text();
                    if (afterNewline) {
                        appendIndent();
                    } else {
                        output.append(' ');
                    }
                    output.append(identText);
                    afterNewline = false;
                    break;

                case BACKTICK_IDENTIFIER:
                    String backtickText = token.text();
                    if (uppercasedInBackticks) {
                        String content = backtickText.substring(1, backtickText.length() - 1);
                        backtickText = "`" + content.toUpperCase() + "`";
                    }
                    if (afterNewline) {
                        appendIndent();
                    } else {
                        output.append(' ');
                    }
                    output.append(backtickText);
                    afterNewline = false;
                    break;

                case STRING:
                case NUMBER:
                    if (afterNewline) {
                        appendIndent();
                    } else {
                        output.append(' ');
                    }
                    output.append(token.text());
                    afterNewline = false;
                    break;

                case OPERATOR:
                    output.append(' ');
                    output.append(token.text());
                    output.append(' ');
                    afterNewline = false;
                    break;

                case PUNCTUATION:
                    if (",".equals(token.text())) {
                        output.append(token.text());
                        output.append('\n');
                        afterNewline = true;
                    } else if (";".equals(token.text())) {
                        output.append(token.text());
                        output.append('\n');
                        afterNewline = true;
                        currentIndent = 0;
                        inCteDefinition = false;
                    } else {
                        output.append(token.text());
                        afterNewline = false;
                    }
                    break;

                case L_PAREN:
                    output.append(token.text());
                    parenLevel++;
                    currentIndent++;
                    output.append('\n');
                    afterNewline = true;
                    break;

                case R_PAREN:
                    parenLevel--;
                    if (currentIndent > 0) {
                        currentIndent--;
                    }
                    if (!afterNewline) {
                        output.append('\n');
                        afterNewline = true;
                    }
                    appendIndent();
                    output.append(token.text());
                    afterNewline = false;
                    if (parenLevel == 0 && inCteDefinition) {
                        output.append(',');
                        output.append('\n');
                        afterNewline = true;
                    }
                    break;

                case LINE_COMMENT:
                    if (commentPolicy != SparkSqlFmtApiRequest.CommentPolicy.REMOVE
                            && commentPolicy != SparkSqlFmtApiRequest.CommentPolicy.REMOVE_LINE) {
                        if (!afterNewline) {
                            output.append('\n');
                        }
                        appendIndent();
                        output.append(token.text());
                        afterNewline = token.text().endsWith("\n");
                    }
                    break;

                case BLOCK_COMMENT:
                    if (commentPolicy != SparkSqlFmtApiRequest.CommentPolicy.REMOVE) {
                        if (!afterNewline) {
                            output.append('\n');
                        }
                        appendIndent();
                        output.append(token.text());
                        if (!token.text().endsWith("\n")) {
                            output.append('\n');
                        }
                        afterNewline = true;
                    }
                    break;

                case WHITESPACE:
                    break;

                default:
                    output.append(token.text());
                    afterNewline = false;
            }

            i++;
        }

        for (Map.Entry<String, CteInfo> entry : cteMap.entrySet()) {
            cteChain.add(new SparkSqlFmtApiResponse.CteSummary(
                    entry.getKey(),
                    entry.getValue().line(),
                    entry.getValue().column(),
                    entry.getValue().references()));
        }

        if (cteChain.size() > SparkSqlFmtLimits.MAX_CTE_CHAIN_LENGTH) {
            diagnostics.add(new SparkSqlFmtApiResponse.Diagnostic(
                    "CTE_CHAIN_TOO_LONG",
                    "WARNING",
                    "CTE chain length " + cteChain.size() + " exceeds recommended maximum of "
                            + SparkSqlFmtLimits.MAX_CTE_CHAIN_LENGTH));
        }

        return output.toString().trim();
    }

    /**
     * 中文说明：检测 CTE 链并构建摘要。
     * 预扫描 token 流识别所有 CTE 名称与引用关系，返回 Map 供 format 方法使用。
     * CTE 命名边界：WITH 后、AS 前的标识符即为 CTE 名称。
     */
    private Map<String, CteInfo> detectCteChain() {
        Map<String, CteInfo> cteMap = new LinkedHashMap<>();
        int localParenLevel = 0;
        boolean afterWith = false;
        String currentName = null;

        for (int i = 0; i < tokens.size(); i++) {
            SparkSqlLexer.Token t = tokens.get(i);
            if (t.type() == SparkSqlLexer.TokenType.L_PAREN) {
                localParenLevel++;
            } else if (t.type() == SparkSqlLexer.TokenType.R_PAREN) {
                localParenLevel--;
            }

            if (localParenLevel == 0) {
                if (t.type() == SparkSqlLexer.TokenType.KEYWORD
                        && "WITH".equalsIgnoreCase(t.text())) {
                    afterWith = true;
                } else if (afterWith && t.type() == SparkSqlLexer.TokenType.IDENTIFIER) {
                    currentName = t.text();
                    cteMap.put(currentName, new CteInfo(t.startLine(), t.startColumn(), new ArrayList<>()));
                } else if (afterWith && t.type() == SparkSqlLexer.TokenType.BACKTICK_IDENTIFIER) {
                    String content = t.text().substring(1, t.text().length() - 1);
                    currentName = content;
                    cteMap.put(currentName, new CteInfo(t.startLine(), t.startColumn(), new ArrayList<>()));
                } else if (afterWith && t.type() == SparkSqlLexer.TokenType.KEYWORD
                        && "AS".equalsIgnoreCase(t.text())) {
                    currentName = null;
                } else if (t.type() == SparkSqlLexer.TokenType.PUNCTUATION
                        && ";".equals(t.text())) {
                    afterWith = false;
                }
            }
        }

        for (int i = 0; i < tokens.size(); i++) {
            SparkSqlLexer.Token t = tokens.get(i);
            if ((t.type() == SparkSqlLexer.TokenType.IDENTIFIER
                    || t.type() == SparkSqlLexer.TokenType.BACKTICK_IDENTIFIER)) {
                String name = t.type() == SparkSqlLexer.TokenType.BACKTICK_IDENTIFIER
                        ? t.text().substring(1, t.text().length() - 1)
                        : t.text();
                if (cteMap.containsKey(name)) {
                    String activeCte = findActiveCte(tokens, i, cteMap.keySet());
                    if (activeCte != null && !activeCte.equals(name)) {
                        CteInfo info = cteMap.get(activeCte);
                        if (!info.references().contains(name)) {
                            info.references().add(name);
                        }
                    }
                }
            }
        }

        return cteMap;
    }

    private String findActiveCte(List<SparkSqlLexer.Token> tokenList, int pos, Set<String> cteNames) {
        int localParenLevel = 0;
        String lastCte = null;
        for (int i = 0; i < pos; i++) {
            SparkSqlLexer.Token t = tokenList.get(i);
            if (t.type() == SparkSqlLexer.TokenType.L_PAREN) {
                localParenLevel++;
            } else if (t.type() == SparkSqlLexer.TokenType.R_PAREN) {
                localParenLevel--;
                if (localParenLevel == 0) {
                    lastCte = null;
                }
            }
            if (localParenLevel == 1) {
                if ((t.type() == SparkSqlLexer.TokenType.IDENTIFIER
                        || t.type() == SparkSqlLexer.TokenType.BACKTICK_IDENTIFIER)) {
                    String name = t.type() == SparkSqlLexer.TokenType.BACKTICK_IDENTIFIER
                            ? t.text().substring(1, t.text().length() - 1)
                            : t.text();
                    if (cteNames.contains(name) && i < pos - 3) {
                        lastCte = name;
                    }
                }
            }
        }
        return lastCte;
    }

    private String applyCase(String text) {
        return switch (keywordCase) {
            case UPPER -> text.toUpperCase();
            case LOWER -> text.toLowerCase();
            case PRESERVE -> text;
        };
    }

    private void appendIndent() {
        output.append(" ".repeat(currentIndent * indentWidth));
    }

    public List<SparkSqlFmtApiResponse.CteSummary> getCteChain() {
        return cteChain;
    }

    public List<SparkSqlFmtApiResponse.Diagnostic> getDiagnostics() {
        return diagnostics;
    }

    private record CteInfo(int line, int column, List<String> references) {
    }
}
