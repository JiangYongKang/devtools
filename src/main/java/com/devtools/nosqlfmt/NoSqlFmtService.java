package com.devtools.nosqlfmt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * NoSQL 查询 DSL 格式化服务。
 * 职责单源：调用 Parser 执行格式化，处理批量请求与部分失败聚合。
 * 禁止在 Controller 或适配层复制第二套键路径相等语义。
 *
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的差异：
 * - 019 做双向格式转换；本任务做 NoSQL 查询 DSL 排版与诊断。
 * - 185 做 pipeline 语义摘要；本任务做 JSON 文本格式化。
 * - 三包禁止跨包复写 Service 层逻辑。
 *
 * 并发批量排版：不做持久化，不做写操作；仅对输入文本构造只读快照，结果按输入顺序稳定返回。
 */
@Service
public class NoSqlFmtService {

    /**
     * 中文说明：单条查询格式化入口。
     * 数组/对象排版规则：由请求参数 sortKeys 与 preserveArrayOrder 控制。
     * 扩展运算符识别边界：以 "$" 开头的键与 NoSqlOperatorTable 白名单比对。
     * 深度守卫：Parser 递归中实时检查，超过 MAX_NESTING_DEPTH 立即抛 DEPTH_EXCEEDED。
     * 最坏情况节点上界：MAX_KEYS_PER_DOCUMENT，Parser 遍历中计数，超过即拒绝。
     *
     * @param queryId   查询标识
     * @param queryText JSON 格式的查询文本
     * @param options   格式化选项
     * @return 格式化结果（永不为 null）
     */
    public FormatResult format(String queryId, String queryText, FormatOptions options) {
        int indent = options.indentSpaces() != null
                ? options.indentSpaces()
                : NoSqlFmtLimits.DEFAULT_INDENT_SPACES;
        boolean sort = options.sortKeys() != null ? options.sortKeys() : true;
        boolean preserveArray = options.preserveArrayOrder() != null ? options.preserveArrayOrder() : true;
        boolean warnTrailing = options.warnOnTrailingComma() != null ? options.warnOnTrailingComma() : true;

        NoSqlFmtParser.FormatResult pr = NoSqlFmtParser.format(
                queryId, queryText, indent, sort, preserveArray, warnTrailing);
        return new FormatResult(
                pr.queryId(),
                pr.maxNestingDepth(),
                pr.totalKeyCount(),
                pr.formattedText(),
                pr.diagnostics(),
                pr.success());
    }

    /**
     * 中文说明：批量格式化。
     * 对每个请求独立调用 format；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     *
     * @param items 批量请求项列表
     * @return 批量结果（永不为 null）
     */
    public BatchResult formatBatch(List<BatchItem> items) {
        if (items == null) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > NoSqlFmtLimits.MAX_BATCH_ITEMS) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + NoSqlFmtLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<FormatResult> results = new ArrayList<>(items.size());
        List<NoSqlFmtBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            BatchItem item = items.get(i);
            if (item == null) {
                results.add(null);
                failures.add(new NoSqlFmtBatchApiResponse.BatchFailure(
                        i,
                        NoSqlFmtException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                FormatOptions options = new FormatOptions(
                        item.indentSpaces(),
                        item.sortKeys(),
                        item.preserveArrayOrder(),
                        item.warnOnTrailingComma());
                results.add(format(item.queryId(), item.queryText(), options));
            } catch (NoSqlFmtException ex) {
                results.add(null);
                failures.add(new NoSqlFmtBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getUserMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：格式化选项。
     * 与请求体字段一一对应，用于 Service 层内部传递。
     */
    public record FormatOptions(
            Integer indentSpaces,
            Boolean sortKeys,
            Boolean preserveArrayOrder,
            Boolean warnOnTrailingComma) {
    }

    /**
     * 中文说明：批量请求项。
     * 与 NoSqlFmtApiRequest 一一对应，用于批量处理。
     */
    public record BatchItem(
            String queryId,
            String queryText,
            Integer indentSpaces,
            Boolean sortKeys,
            Boolean preserveArrayOrder,
            Boolean warnOnTrailingComma) {
    }

    /**
     * 中文说明：单条格式化结果。
     * 与 NoSqlFmtParser.FormatResult 一一对应；Service 层包装，便于后续扩展。
     */
    public record FormatResult(
            String queryId,
            int maxNestingDepth,
            int totalKeyCount,
            String formattedText,
            List<NoSqlFmtApiResponse.Diagnostic> diagnostics,
            boolean success) {

        /**
         * 中文说明：从 Parser 结果构造 Service 结果。
         */
        public static FormatResult fromParser(NoSqlFmtParser.FormatResult pr) {
            return new FormatResult(
                    pr.queryId(),
                    pr.maxNestingDepth(),
                    pr.totalKeyCount(),
                    pr.formattedText(),
                    pr.diagnostics(),
                    pr.success());
        }
    }

    /**
     * 中文说明：批量格式化结果。
     * 与 NoSqlFmtBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<FormatResult> results,
            List<NoSqlFmtBatchApiResponse.BatchFailure> partialFailures) {
    }
}
