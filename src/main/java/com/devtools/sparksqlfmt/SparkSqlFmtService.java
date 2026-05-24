package com.devtools.sparksqlfmt;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Spark SQL 格式化服务。
 * 职责单源：体量检查、词法分析、格式化、CTE 摘要聚合、批量部分失败处理。
 * 禁止在 Controller 层复制第二套标识符引用语义或格式化逻辑。
 *
 * 与任务 018 SQL 排版、190 Flink SQL 的差异：
 * - 018 支持多方言关键字集合，本任务固定 Spark SQL 方言切片。
 * - 190 面向 Flink 流处理 SQL，窗口/CTE 规则版本化隔离。
 * - 本任务输出 CTE 链摘要，018/190 不提供。
 * - 本任务显式标记 LATERAL VIEW 等 Spark 扩展子句，018 静默处理。
 *
 * 并发语义：所有状态均为局部变量，方法可安全并发调用。
 * 流式排版说明：采用单遍扫描 + StringBuilder 增量输出，避免整脚本多次拷贝。
 */
@Service
public class SparkSqlFmtService {

    /**
     * 中文说明：单条 SQL 格式化入口。
     * 体量检查：超过 MAX_FRAGMENT_BYTES 直接拒绝，不进入词法分析。
     * 反引号标识符：默认保持原样，uppercasedInBackticks=true 时内部关键字大写。
     * 字符串/注释状态机：由 Lexer 统一处理，本层只做策略选择。
     * CTE 命名边界：WITH 后、AS 前的标识符即为 CTE 名称，由 Formatter 识别。
     * 最坏情况深度与字节上界：深度 O(MAX_NESTING_DEPTH)，内存 O(n)，n 为输入字符数。
     *
     * @param sql  SQL 片段
     * @param opts 格式化选项
     * @return 格式化结果（永不为 null）
     * @throws SparkSqlFmtException 当输入无效、体量超限、嵌套过深、词法错误时
     */
    public FormatResult format(String sql, FormatOptions opts) {
        if (sql == null) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.NULL_INPUT,
                    "SQL input is null",
                    "sql must not be null");
        }
        if (sql.isBlank()) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.EMPTY_INPUT,
                    "SQL input is empty",
                    "sql must not be empty or whitespace-only");
        }

        int fragmentSize = sql.getBytes(StandardCharsets.UTF_8).length;
        if (fragmentSize > SparkSqlFmtLimits.MAX_FRAGMENT_BYTES) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.FRAGMENT_TOO_LARGE,
                    "SQL fragment too large: " + fragmentSize + " bytes",
                    "max=" + SparkSqlFmtLimits.MAX_FRAGMENT_BYTES + ", actual=" + fragmentSize);
        }

        SparkSqlFmtApiRequest.KeywordCase keywordCase = opts.keywordCase() != null
                ? opts.keywordCase()
                : SparkSqlFmtApiRequest.KeywordCase.UPPER;

        int indentWidth = opts.indentWidth() != null
                ? opts.indentWidth()
                : SparkSqlFmtLimits.DEFAULT_INDENT_WIDTH;

        if (indentWidth < 1 || indentWidth > 8) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.INVALID_INDENT_WIDTH,
                    "Invalid indent width: " + indentWidth,
                    "must be between 1 and 8");
        }

        SparkSqlFmtApiRequest.CommentPolicy commentPolicy = opts.commentPolicy() != null
                ? opts.commentPolicy()
                : SparkSqlFmtApiRequest.CommentPolicy.KEEP;

        boolean uppercasedInBackticks = opts.uppercasedInBackticks() != null
                ? opts.uppercasedInBackticks()
                : false;

        SparkSqlLexer lexer = new SparkSqlLexer(sql, SparkSqlFmtLimits.MAX_NESTING_DEPTH);
        lexer.scan();

        SparkSqlFormatter formatter = new SparkSqlFormatter(
                lexer.getTokens(),
                keywordCase,
                indentWidth,
                commentPolicy,
                uppercasedInBackticks);

        String formatted = formatter.format();

        return new FormatResult(
                formatted,
                SparkSqlFmtLimits.DIALECT_VERSION,
                lexer.getMaxNestingDepth(),
                fragmentSize,
                Collections.unmodifiableList(formatter.getCteChain()),
                Collections.unmodifiableList(lexer.getUnsupportedClauses()),
                Collections.unmodifiableList(formatter.getDiagnostics()),
                true);
    }

    /**
     * 中文说明：批量格式化。
     * 对每个请求独立调用 format；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     *
     * @param items 批量请求项
     * @return 批量结果，包含成功项与部分失败记录
     */
    public BatchResult formatBatch(List<BatchItem> items) {
        if (items == null) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.NULL_INPUT,
                    "Batch items is null",
                    "items must not be null");
        }
        if (items.size() > SparkSqlFmtLimits.MAX_BATCH_ITEMS) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.BATCH_TOO_LARGE,
                    "Batch size exceeds limit",
                    "max=" + SparkSqlFmtLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<FormatResult> results = new ArrayList<>(items.size());
        List<BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            BatchItem item = items.get(i);
            if (item == null) {
                results.add(null);
                failures.add(new BatchFailure(i, "NULL_INPUT", "null item"));
                continue;
            }
            try {
                results.add(format(item.sql(), item.opts()));
            } catch (SparkSqlFmtException ex) {
                results.add(null);
                failures.add(new BatchFailure(i, ex.getErrorCode().name(), ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：单条格式化选项。
     * 与 HTTP 请求体一一对应，Service 层内部使用。
     */
    public record FormatOptions(
            SparkSqlFmtApiRequest.KeywordCase keywordCase,
            Integer indentWidth,
            SparkSqlFmtApiRequest.CommentPolicy commentPolicy,
            Boolean uppercasedInBackticks) {
    }

    /**
     * 中文说明：批量请求项。
     */
    public record BatchItem(
            String sql,
            FormatOptions opts) {
    }

    /**
     * 中文说明：单条格式化结果。
     * 与 SparkSqlFmtApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record FormatResult(
            String formattedSql,
            String dialectVersion,
            int nestingDepth,
            int fragmentSizeBytes,
            List<SparkSqlFmtApiResponse.CteSummary> cteChain,
            List<SparkSqlFmtApiResponse.UnsupportedClause> unsupportedClauses,
            List<SparkSqlFmtApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量部分失败记录。
     * 与 SparkSqlFmtBatchApiResponse.BatchFailure 一一对应。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }

    /**
     * 中文说明：批量格式化结果。
     */
    public record BatchResult(
            List<FormatResult> results,
            List<BatchFailure> partialFailures) {
    }
}
