package com.devtools.sqlparam;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * SQL 参数化识别核心服务。
 * 职责单源：WHERE 切分、字面量/占位分类、witness 聚合、置信度判定、批量部分失败处理。
 * 禁止在 Controller 或适配层复制第二套字符串相等语义或掩码规则。
 *
 * 与任务 018 SQL 排版职责差异已在 DOC 与注释中重申：
 *   - 018 负责 SQL 格式化与关键字高亮；
 *   - 本服务负责 WHERE 谓词级参数化分析，不改写语句；
 *   - 两包独立，不互相依赖词法状态机。
 *
 * 并发批量分析：不做持久化，不做写操作；仅对输入 SQL 构造只读快照，结果按输入顺序稳定返回。
 * 相同语句与方言版本下，占位列表与严重级别确定排序，便于安全闸门做 hash 比对。
 */
@Service
public class SqlParamService {

    /**
     * 中文说明：单条 SQL 参数化识别入口。
     * 执行流程：
     *   1) 空值校验 -> 2) 方言解析 -> 3) Parser 解析 -> 4) Service 层聚合（掩码、去重 witness、置信度）。
     * 掩码规则：首尾各 MASK_REVEAL_CHARS 字符可见，中间用 *** 替代；短字符串全掩码。
     * 置信度规则：存在 EXEC 动态 SQL 警告时为 LOW，否则为 HIGH。
     *
     * @param sql            待分析的 SQL 语句
     * @param dialectName    方言名称（ANSI/MYSQL/POSTGRESQL/ORACLE/SQLSERVER）
     * @param analyzeSubquery 是否分析子查询内的 WHERE
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(String sql, String dialectName, Boolean analyzeSubquery) {
        if (sql == null) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.NULL_INPUT,
                    "null SQL input",
                    "sql must not be null");
        }
        if (sql.isBlank()) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.EMPTY_INPUT,
                    "empty SQL input",
                    "sql must not be blank");
        }

        SqlParamDialect dialect = SqlParamDialect.parse(dialectName);
        boolean subq = analyzeSubquery != null ? analyzeSubquery : SqlParamLimits.PARSE_SUBQUERY_WHERE;

        SqlParamParser parser = new SqlParamParser(sql, dialect, subq);
        SqlParamParser.ParseResult parseResult = parser.parse();

        return buildResult(dialect, parseResult);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<SqlParamApiRequest> items) {
        if (items == null) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > SqlParamLimits.MAX_BATCH_ITEMS) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.BATCH_TOO_LARGE,
                    "batch too large",
                    "max=" + SqlParamLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<SqlParamBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            SqlParamApiRequest req = items.get(i);
            if (req == null) {
                results.add(null);
                failures.add(new SqlParamBatchApiResponse.BatchFailure(
                        i,
                        SqlParamException.ErrorCode.NULL_INPUT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(req.sql(), req.dialect(), req.analyzeSubquery()));
            } catch (SqlParamException ex) {
                results.add(null);
                failures.add(new SqlParamBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：构建最终分析结果。
     * 包含：掩码字面量、重复 witness、占位符方言不匹配标记、置信度。
     * 本方法是 Service 层聚合的单源入口，禁止在 Controller 复制逻辑。
     */
    private AnalysisResult buildResult(SqlParamDialect dialect, SqlParamParser.ParseResult parseResult) {
        List<SqlParamApiResponse.WhereClauseResult> clauseResults = new ArrayList<>();
        int totalLiterals = 0;
        int totalPlaceholders = 0;

        for (SqlParamParser.WhereClause clause : parseResult.whereClauses()) {
            List<SqlParamApiResponse.LiteralInfo> literals = new ArrayList<>();
            List<SqlParamApiResponse.PlaceholderInfo> placeholders = new ArrayList<>();
            Map<String, List<Integer>> valueToIndexes = new LinkedHashMap<>();

            int idx = 0;
            for (SqlParamParser.Literal lit : clause.literals()) {
                String masked = maskValue(lit.rawValue());
                literals.add(new SqlParamApiResponse.LiteralInfo(
                        idx,
                        lit.startOffset(),
                        lit.endOffset(),
                        lit.type(),
                        masked,
                        lit.rawValue().length()));

                String key = lit.type() + ":" + lit.rawValue();
                valueToIndexes.computeIfAbsent(key, k -> new ArrayList<>()).add(idx);
                idx++;
            }

            int pidx = 0;
            for (SqlParamParser.Placeholder ph : clause.placeholders()) {
                boolean mismatch = !ph.style().equals(dialect.getDefaultStyle().name());
                placeholders.add(new SqlParamApiResponse.PlaceholderInfo(
                        pidx,
                        ph.startOffset(),
                        ph.style(),
                        ph.name(),
                        mismatch));
                pidx++;
            }

            List<SqlParamApiResponse.DuplicateWitness> duplicates = new ArrayList<>();
            for (Map.Entry<String, List<Integer>> entry : valueToIndexes.entrySet()) {
                if (entry.getValue().size() > 1) {
                    String[] parts = entry.getKey().split(":", 2);
                    String type = parts[0];
                    String raw = parts.length > 1 ? parts[1] : "";
                    duplicates.add(new SqlParamApiResponse.DuplicateWitness(
                            type,
                            maskValue(raw),
                            entry.getValue().size(),
                            Collections.unmodifiableList(entry.getValue())));
                }
            }

            clauseResults.add(new SqlParamApiResponse.WhereClauseResult(
                    clause.clauseIndex(),
                    clause.startOffset(),
                    clause.endOffset(),
                    Collections.unmodifiableList(placeholders),
                    Collections.unmodifiableList(literals),
                    Collections.unmodifiableList(duplicates)));

            totalLiterals += literals.size();
            totalPlaceholders += placeholders.size();
        }

        String confidence = "HIGH";
        for (SqlParamApiResponse.Warning w : parseResult.warnings()) {
            if ("DYNAMIC_SQL_EXEC".equals(w.code())) {
                confidence = "LOW";
                break;
            }
        }

        boolean hasError = parseResult.warnings().stream()
                .anyMatch(w -> "ERROR".equals(w.severity()));

        return new AnalysisResult(
                SqlParamLimits.DIALECT_VERSION,
                SqlParamLimits.ESCAPE_RULE_VERSION,
                !hasError,
                parseResult.whereClauses().size(),
                totalLiterals,
                totalPlaceholders,
                Collections.unmodifiableList(clauseResults),
                Collections.unmodifiableList(parseResult.warnings()),
                confidence);
    }

    /**
     * 中文说明：字面量掩码规则。
     * 长度 <= 4：全掩码；
     * 长度 > 4：首尾各 MASK_REVEAL_CHARS 字符，中间 ***；
     * 字符串字面量的引号包含在掩码范围内。
     * 掩码规则单源定义，禁止在 Controller 或单测中硬编码第二套。
     */
    private String maskValue(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "***";
        }
        int n = raw.length();
        int reveal = SqlParamLimits.MASK_REVEAL_CHARS;
        if (n <= 2 * reveal) {
            return "***";
        }
        return raw.substring(0, reveal) + "***" + raw.substring(n - reveal);
    }

    /**
     * 中文说明：单条分析结果。
     * 与 SqlParamApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     * 字段顺序与响应体一致，确保序列化稳定性。
     */
    public record AnalysisResult(
            String dialectVersion,
            String escapeRuleVersion,
            boolean success,
            int whereClauseCount,
            int totalLiteralCount,
            int totalPlaceholderCount,
            List<SqlParamApiResponse.WhereClauseResult> whereClauses,
            List<SqlParamApiResponse.Warning> warnings,
            String confidence) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 SqlParamBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<SqlParamBatchApiResponse.BatchFailure> partialFailures) {
    }
}
