package com.devtools.cypherfmt;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Cypher 查询格式化服务。
 * 职责单源：字节上界检查、解析器调用、排版格式化、诊断聚合、批量部分失败处理。
 * 禁止在 Controller 或适配层复制第二套格式化逻辑或关键字相等语义。
 *
 * 与任务 018 SQL 排版、087 图拓扑排序的差异已在 DOC 与包注释中重申：
 * - 018 格式化 SQL 关键字（SELECT/FROM/JOIN），本任务格式化 Cypher 子句（MATCH/WHERE/RETURN）。
 * - 087 进行图拓扑排序与环检测，本任务进行查询文本排版，语义正交。
 * - 本服务命名空间 com.devtools.cypherfmt，不读取其他任务包内字段。
 *
 * 并发批量排版：不做持久化，不做写操作；仅对输入查询构造只读快照，结果按输入顺序稳定返回。
 */
@Service
public class CypherFmtService {

    /**
     * 中文说明：单条 Cypher 查询格式化入口。
     * 字节上界检查：MAX_QUERY_BYTES，超过即抛 SIZE_REJECTED；
     * 解析委托：CypherFmtParser.parse() 完成词法切分与子句识别；
     * 排版策略：子句关键字独占一行，子句内容缩进，括号嵌套内容缩进；
     * 最坏情况深度上界：MAX_NESTING_DEPTH，解析阶段已拒绝超限；
     * 最坏情况字节上界：MAX_QUERY_BYTES，入口已检查。
     *
     * @param queryId         调用方注入的查询标识
     * @param cypherText      原始 Cypher 查询文本
     * @param preserveComments 是否保留注释，null 时使用默认值
     * @param indentWidth     缩进宽度（空格数），null 时使用默认值 4
     * @return FormatResult 永不为 null
     */
    public FormatResult format(String queryId, String cypherText, Boolean preserveComments, Integer indentWidth) {
        if (cypherText == null) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.INVALID_FORMAT,
                    "null cypher text",
                    "cypherText must not be null");
        }

        byte[] bytes = cypherText.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > CypherFmtLimits.MAX_QUERY_BYTES) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.SIZE_REJECTED,
                    "query too large",
                    "max bytes=" + CypherFmtLimits.MAX_QUERY_BYTES + ", actual=" + bytes.length);
        }

        boolean keepComments = preserveComments != null ? preserveComments : CypherFmtLimits.DEFAULT_PRESERVE_COMMENTS;
        int indent = indentWidth != null ? indentWidth : 4;

        CypherFmtParser.ParseResult parseResult = CypherFmtParser.parse(cypherText);

        String formatted = formatTokens(parseResult.tokens(), parseResult.clauseBoundaries(), keepComments, indent);

        return new FormatResult(
                queryId,
                CypherFmtLimits.CYPHER_DIALECT_VERSION,
                formatted,
                parseResult.clauseBoundaries(),
                parseResult.paramSummaries(),
                parseResult.diagnostics(),
                parseResult.maxNestingDepth(),
                parseResult.success());
    }

    /**
     * 中文说明：批量格式化。
     * 对每个请求独立调用 format；部分失败时记录 (index, errorCode, message, position) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult formatBatch(List<CypherFmtApiRequest> items) {
        if (items == null) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > CypherFmtLimits.MAX_BATCH_ITEMS) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + CypherFmtLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<FormatResult> results = new ArrayList<>(items.size());
        List<CypherFmtBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            CypherFmtApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new CypherFmtBatchApiResponse.BatchFailure(
                        i,
                        CypherFmtException.ErrorCode.INVALID_FORMAT.name(),
                        "null item",
                        -1));
                continue;
            }
            try {
                FormatResult fr = format(r.queryId(), r.cypherText(), r.preserveComments(), r.indentWidth());
                if (!fr.success()) {
                    results.add(null);
                    CypherFmtApiResponse.Diagnostic firstError = fr.diagnostics().stream()
                            .filter(d -> "ERROR".equals(d.severity()))
                            .findFirst()
                            .orElse(null);
                    String code = firstError != null ? firstError.code() : "PARSE_FAILURE";
                    String msg = firstError != null ? firstError.message() : "parse failed";
                    int pos = firstError != null ? firstError.position() : -1;
                    failures.add(new CypherFmtBatchApiResponse.BatchFailure(i, code, msg, pos));
                } else {
                    results.add(fr);
                }
            } catch (CypherFmtException ex) {
                results.add(null);
                failures.add(new CypherFmtBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage(),
                        ex.getPosition()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：基于 token 列表生成格式化文本。
     * 子句关键字处理：CLAUSE_KEYWORD 前插入换行（非首行），关键字后插入换行；
     * 括号嵌套处理：BRACKET_OPEN 后缩进，BRACKET_CLOSE 前取消缩进；
     * 注释处理：preserveComments=false 时跳过 COMMENT token；
     * 空白处理：合并连续空白为单个空格或必要的换行。
     */
    private String formatTokens(
            List<CypherFmtParser.Token> tokens,
            List<CypherFmtApiResponse.ClauseBoundary> clauseBoundaries,
            boolean preserveComments,
            int indentWidth) {

        StringBuilder sb = new StringBuilder();
        int currentIndentLevel = 0;
        boolean atLineStart = true;
        boolean lastWasNewline = false;
        boolean firstToken = true;

        for (CypherFmtParser.Token token : tokens) {
            CypherFmtParser.TokenType type = token.type();
            String value = token.value();

            if (type == CypherFmtParser.TokenType.COMMENT) {
                if (!preserveComments) {
                    continue;
                }
                appendIndent(sb, currentIndentLevel, indentWidth, atLineStart);
                sb.append(value);
                atLineStart = value.contains("\n");
                lastWasNewline = value.endsWith("\n");
                firstToken = false;
                continue;
            }

            if (type == CypherFmtParser.TokenType.WHITESPACE) {
                if (value.contains("\n")) {
                    if (!lastWasNewline) {
                        sb.append("\n");
                        atLineStart = true;
                        lastWasNewline = true;
                    }
                } else if (!atLineStart) {
                    sb.append(" ");
                }
                continue;
            }

            if (type == CypherFmtParser.TokenType.CLAUSE_KEYWORD) {
                if (!firstToken && !lastWasNewline) {
                    sb.append("\n");
                }
                appendIndent(sb, currentIndentLevel, indentWidth, true);
                sb.append(value);
                sb.append("\n");
                atLineStart = true;
                lastWasNewline = true;
                firstToken = false;
                continue;
            }

            if (type == CypherFmtParser.TokenType.BRACKET_OPEN) {
                appendIndent(sb, currentIndentLevel, indentWidth, atLineStart);
                sb.append(value);
                currentIndentLevel++;
                atLineStart = false;
                lastWasNewline = false;
                firstToken = false;
                continue;
            }

            if (type == CypherFmtParser.TokenType.BRACKET_CLOSE) {
                currentIndentLevel = Math.max(0, currentIndentLevel - 1);
                appendIndent(sb, currentIndentLevel, indentWidth, atLineStart);
                sb.append(value);
                atLineStart = false;
                lastWasNewline = false;
                firstToken = false;
                continue;
            }

            appendIndent(sb, currentIndentLevel, indentWidth, atLineStart);
            sb.append(value);
            atLineStart = false;
            lastWasNewline = false;
            firstToken = false;
        }

        if (!sb.isEmpty() && sb.charAt(sb.length() - 1) != '\n') {
            sb.append("\n");
        }

        return sb.toString();
    }

    private void appendIndent(StringBuilder sb, int level, int width, boolean atLineStart) {
        if (!atLineStart) {
            return;
        }
        for (int i = 0; i < level * width; i++) {
            sb.append(" ");
        }
    }

    /**
     * 中文说明：单条查询格式化结果。
     * 与 CypherFmtApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record FormatResult(
            String queryId,
            String dialectVersion,
            String formattedText,
            List<CypherFmtApiResponse.ClauseBoundary> clauseBoundaries,
            List<CypherFmtApiResponse.ParamSummary> paramSummaries,
            List<CypherFmtApiResponse.Diagnostic> diagnostics,
            int maxNestingDepth,
            boolean success) {
    }

    /**
     * 中文说明：批量格式化结果。
     * 与 CypherFmtBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<FormatResult> results,
            List<CypherFmtBatchApiResponse.BatchFailure> partialFailures) {
    }
}
