package com.devtools.flinksql;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Flink SQL 窗口语义注释核心服务。
 * 职责单源：窗口注释骨架生成、时间属性占位、水线摘要、诊断聚合、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套窗口参数相等语义。
 *
 * 与任务 018 SQL 排版、189 Spark SQL 的差异已在 DOC 与包注释中重申：
 * - 018 侧重关键字大小写与缩进，无窗口语义识别。
 * - 189 侧重 CTE/子查询缩进与 Spark 方言，不处理 Flink 窗口函数。
 * - 本服务命名空间 com.devtools.flinksql，不读取其他任务包内字段。
 * - 本任务侧重窗口语义注释而非通用排版，禁止跨包复写对方 CTE/缩进规则。
 *
 * 并发批量分析：不做持久化，不做写操作；仅对输入 SQL 构造只读规则快照，
 * 相同 SQL 与规则版本下窗口注释块与诊断列表确定，结果按输入顺序稳定返回。
 */
@Service
public class FlinkSqlService {

    /**
     * 中文说明：单条 SQL 窗口语义注释入口。
     * GROUP WINDOW 与 OVER 窗口识别边界：
     * - GROUP WINDOW：识别 TUMBLE/HOP/SESSION/CUMULATE 四种函数，生成注释骨架。
     * - OVER WINDOW：仅识别 OVER 关键字位置，做占位标记不深入解析窗口帧。
     * WATERMARK 占位级别：仅提取 WATERMARK FOR 声明位置，真实语义不连接 JobManager 不推断。
     * 规则表版本切换：当前仅 v1.0.0，切换版本须在本方法注释中更新说明。
     * 最坏情况字节上界：MAX_SQL_BYTES，超过后在 Parser 阶段已拒绝。
     *
     * 禁止对未声明时间属性的窗口静默生成看似完整的语义注释。
     *
     * @param sqlId   调用方注入的 SQL 标识
     * @param sqlText Flink SQL 片段文本
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(String sqlId, String sqlText) {
        FlinkSqlParser.ParsedResult parsed = FlinkSqlParser.parse(sqlId, sqlText);
        return analyzeParsed(parsed);
    }

    /**
     * 中文说明：基于已解析的 ParsedResult 执行注释生成与诊断。
     * 用于单测直接构造 ParsedResult 对象时复用。
     */
    public AnalysisResult analyzeParsed(FlinkSqlParser.ParsedResult parsed) {
        if (parsed == null) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.INVALID_FORMAT,
                    "null parsed result",
                    "parsed must not be null");
        }

        List<FlinkSqlApiResponse.WindowAnnotationSkeleton> annotations = new ArrayList<>();
        List<FlinkSqlApiResponse.TimeAttributePlaceholder> timePlaceholders = new ArrayList<>();
        List<FlinkSqlApiResponse.WatermarkPlaceholder> watermarkPlaceholders = new ArrayList<>();
        List<FlinkSqlApiResponse.Diagnostic> diagnostics = new ArrayList<>();

        boolean truncated = false;
        int totalWindows = parsed.groupWindows().size() + parsed.overWindows().size();

        if (totalWindows > FlinkSqlLimits.MAX_WINDOWS_PER_SQL) {
            truncated = true;
            diagnostics.add(new FlinkSqlApiResponse.Diagnostic(
                    "WINDOW_COUNT_TRUNCATED",
                    "WARNING",
                    "window count exceeds limit, truncated to " + FlinkSqlLimits.MAX_WINDOWS_PER_SQL,
                    1, 1));
        }

        for (FlinkSqlParser.TimeAttributeCandidate tac : parsed.timeAttributes()) {
            timePlaceholders.add(new FlinkSqlApiResponse.TimeAttributePlaceholder(
                    tac.attributeName(),
                    tac.attributeType(),
                    "line=" + tac.line() + ",col=" + tac.column(),
                    tac.attributeType().equals("PROC_TIME")
                            ? "processing time attribute, no watermark required"
                            : "event time attribute, watermark strategy placeholder follows"));
        }

        for (FlinkSqlParser.WatermarkCandidate wc : parsed.watermarks()) {
            watermarkPlaceholders.add(new FlinkSqlApiResponse.WatermarkPlaceholder(
                    wc.attributeName(),
                    "<WATERMARK_STRATEGY_PLACEHOLDER>",
                    "<ALLOWED_LATENESS_PLACEHOLDER>",
                    "real watermark semantics require JobManager connection"));
        }

        int windowIndex = 0;
        for (FlinkSqlParser.WindowCandidate wc : parsed.groupWindows()) {
            if (windowIndex >= FlinkSqlLimits.MAX_WINDOWS_PER_SQL) {
                break;
            }
            String timeAttrName = findTimeAttributeForWindow(wc, parsed.timeAttributes());
            String[] params = parseWindowParams(wc.functionName(), wc.paramsText());

            if (timeAttrName == null) {
                diagnostics.add(new FlinkSqlApiResponse.Diagnostic(
                        "MISSING_TIME_ATTRIBUTE",
                        "WARNING",
                        "window " + wc.functionName() + " has no declared time attribute",
                        wc.startLine(), wc.startColumn()));
            }

            if (!FlinkSqlLimits.SUPPORTED_GROUP_WINDOWS.contains(wc.functionName())) {
                diagnostics.add(new FlinkSqlApiResponse.Diagnostic(
                        "UNKNOWN_WINDOW_FUNCTION",
                        "WARNING",
                        "unknown window function: " + wc.functionName(),
                        wc.startLine(), wc.startColumn()));
            }

            annotations.add(new FlinkSqlApiResponse.WindowAnnotationSkeleton(
                    wc.startLine(), wc.endLine(),
                    wc.startColumn(), wc.endColumn(),
                    "GROUP_WINDOW",
                    wc.functionName(),
                    timeAttrName != null ? timeAttrName : "<TIME_ATTRIBUTE_PLACEHOLDER>",
                    params[0],
                    params[1],
                    params[2],
                    buildAnnotationText(wc.functionName(), params, timeAttrName)));
            windowIndex++;
        }

        for (FlinkSqlParser.WindowCandidate wc : parsed.overWindows()) {
            if (windowIndex >= FlinkSqlLimits.MAX_WINDOWS_PER_SQL) {
                break;
            }
            annotations.add(new FlinkSqlApiResponse.WindowAnnotationSkeleton(
                    wc.startLine(), wc.endLine(),
                    wc.startColumn(), wc.endColumn(),
                    "OVER_WINDOW",
                    "OVER",
                    "<TIME_ATTRIBUTE_PLACEHOLDER>",
                    null, null, null,
                    "-- OVER WINDOW PLACEHOLDER: requires PARTITION BY / ORDER BY / frame specification"));
            windowIndex++;
        }

        boolean hasError = diagnostics.stream().anyMatch(d -> "ERROR".equals(d.severity()));

        return new AnalysisResult(
                parsed.sqlId(),
                FlinkSqlLimits.FLINK_VERSION,
                FlinkSqlLimits.WINDOW_RULES_VERSION,
                FlinkSqlLimits.TIME_ATTRIBUTE_RULES_VERSION,
                annotations.size(),
                Collections.unmodifiableList(annotations),
                Collections.unmodifiableList(timePlaceholders),
                Collections.unmodifiableList(watermarkPlaceholders),
                Collections.unmodifiableList(diagnostics),
                truncated,
                !hasError);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读规则快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<FlinkSqlApiRequest> items) {
        if (items == null) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > FlinkSqlLimits.MAX_BATCH_ITEMS) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + FlinkSqlLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            FlinkSqlApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new BatchFailure(
                        i,
                        FlinkSqlException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.sqlId(), r.sqlText()));
            } catch (FlinkSqlException ex) {
                results.add(null);
                failures.add(new BatchFailure(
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
     * 中文说明：为窗口查找匹配的时间属性。
     * 当前实现为简单占位：若存在时间属性则取第一个，真实语义应按参数位置匹配。
     */
    private String findTimeAttributeForWindow(
            FlinkSqlParser.WindowCandidate wc,
            List<FlinkSqlParser.TimeAttributeCandidate> timeAttributes) {
        if (timeAttributes.isEmpty()) {
            return null;
        }
        for (FlinkSqlParser.TimeAttributeCandidate tac : timeAttributes) {
            String params = wc.paramsText();
            if (params != null && params.contains(tac.attributeName())) {
                return tac.attributeName();
            }
        }
        return timeAttributes.get(0).attributeName();
    }

    /**
     * 中文说明：解析窗口参数的占位值。
     * 不做深入语义解析，仅按逗号分割取前三个参数作为 size/slide/gap 的占位。
     */
    private String[] parseWindowParams(String function, String paramsText) {
        String[] result = new String[]{null, null, null};
        if (paramsText == null || paramsText.isEmpty()) {
            return result;
        }
        String[] parts = paramsText.split(",");
        if (parts.length > 1) {
            result[0] = parts[1].trim();
        }
        if ("HOP".equals(function) && parts.length > 2) {
            result[1] = parts[2].trim();
        }
        if ("SESSION".equals(function) && parts.length > 1) {
            result[2] = parts[1].trim();
        }
        return result;
    }

    /**
     * 中文说明：构建窗口注释骨架文本。
     * 未声明时间属性时明确标记为 PLACEHOLDER，禁止静默生成看似完整的注释。
     */
    private String buildAnnotationText(String function, String[] params, String timeAttr) {
        StringBuilder sb = new StringBuilder();
        sb.append("-- Flink ").append(function).append(" WINDOW ANNOTATION (v1.0.0)\n");
        if (timeAttr != null) {
            sb.append("--   Time Attribute: ").append(timeAttr).append("\n");
        } else {
            sb.append("--   Time Attribute: <PLACEHOLDER - MISSING DECLARATION>\n");
        }
        if (params[0] != null) {
            sb.append("--   Window Size: ").append(params[0]).append("\n");
        }
        if (params[1] != null) {
            sb.append("--   Slide Interval: ").append(params[1]).append("\n");
        }
        if (params[2] != null) {
            sb.append("--   Session Gap: ").append(params[2]).append("\n");
        }
        sb.append("--   Watermark Strategy: <REQUIRES_JOBMANAGER>");
        return sb.toString();
    }

    /**
     * 中文说明：单条 SQL 分析结果。
     * 与 FlinkSqlApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String sqlId,
            String flinkVersion,
            String windowRulesVersion,
            String timeAttributeRulesVersion,
            int windowCount,
            List<FlinkSqlApiResponse.WindowAnnotationSkeleton> windowAnnotations,
            List<FlinkSqlApiResponse.TimeAttributePlaceholder> timeAttributePlaceholders,
            List<FlinkSqlApiResponse.WatermarkPlaceholder> watermarkPlaceholders,
            List<FlinkSqlApiResponse.Diagnostic> diagnostics,
            boolean truncated,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 FlinkSqlBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<BatchFailure> partialFailures) {
    }

    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
