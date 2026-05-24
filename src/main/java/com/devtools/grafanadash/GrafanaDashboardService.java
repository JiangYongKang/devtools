package com.devtools.grafanadash;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Grafana Dashboard 校验服务。
 * 职责单源：委托 GrafanaDashboardParser 执行 JSON 遍历、templating 变量解析、冲突检测、诊断聚合，
 * 禁止在 Controller 或适配层复制第二套变量名相等语义。
 *
 * 与 Prometheus 任务的职责差异：
 * - Prometheus：专注 PromQL 语法解析与执行计划（查询执行方向）
 * - 本服务：专注 Grafana dashboard JSON 静态分析与变量审计（治理方向）
 * - 两者在 DOC 声明为弱耦合，禁止跨包复写核心逻辑，禁止跨包字段命名空间复用。
 *
 * 并发批量校验：本服务为无状态 Spring Bean，输入只读 schema 快照，不做持久化，不做写操作，线程安全。
 */
@Service
public class GrafanaDashboardService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：单条 dashboard 校验入口。
     * 委托 GrafanaDashboardParser 完成解析与遍历；failOnVariableConflict=true 时若检测到重复变量名抛 VARIABLE_CONFLICT。
     * 相同 dashboard 片段与 schema 版本下变量表与诊断确定排序（便于发布闸门对齐）。
     *
     * 最坏情况变量数上界：已由 GrafanaDashboardParser 变量数上界限制。
     *
     * @param dashboardId            调用方注入的 dashboard 标识
     * @param dashboardJson          Grafana dashboard JSON 文本
     * @param failOnVariableConflict true 时检测到重复变量名即阻断
     * @param warnOnBuiltinVarSilent true 时 $__ 内置变量未分类标记触发 WARNING
     * @return 校验结果（永不为 null）
     */
    public GrafanaDashboardApiResponse validate(
            String dashboardId, String dashboardJson,
            boolean failOnVariableConflict, boolean warnOnBuiltinVarSilent) {
        GrafanaDashboardParser.ParseOptions options = new GrafanaDashboardParser.ParseOptions(
                failOnVariableConflict, warnOnBuiltinVarSilent);
        GrafanaDashboardParser.ParseResult parseResult = GrafanaDashboardParser.parse(
                dashboardId, dashboardJson, options);
        GrafanaDashboardParser.ValidationContext ctx = GrafanaDashboardParser.validate(parseResult);
        return ctx.toResponse(dashboardId);
    }

    /**
     * 中文说明：基于 JsonNode 的校验入口。
     * 用于 Controller 接收 JsonNode 时直接使用，避免重复序列化。
     */
    public GrafanaDashboardApiResponse validate(
            String dashboardId, com.fasterxml.jackson.databind.JsonNode dashboardJson,
            boolean failOnVariableConflict, boolean warnOnBuiltinVarSilent) {
        try {
            String jsonStr = MAPPER.writeValueAsString(dashboardJson);
            return validate(dashboardId, jsonStr, failOnVariableConflict, warnOnBuiltinVarSilent);
        } catch (JsonProcessingException ex) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "failed to serialize JSON",
                    ex.getMessage() == null ? "serialization error" : ex.getMessage());
        }
    }

    /**
     * 中文说明：基于已解析的 ParseResult 执行校验。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public GrafanaDashboardApiResponse validateParsed(GrafanaDashboardParser.ParseResult parseResult) {
        GrafanaDashboardParser.ValidationContext ctx = GrafanaDashboardParser.validate(parseResult);
        return ctx.toResponse(parseResult.dashboardId());
    }

    /**
     * 中文说明：批量校验。
     * 对每个请求独立调用 validate；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：GrafanaDashboardLimits.MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult validateBatch(List<GrafanaDashboardApiRequest> items) {
        if (items == null) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > GrafanaDashboardLimits.MAX_BATCH_ITEMS) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + GrafanaDashboardLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<GrafanaDashboardApiResponse> results = new ArrayList<>(items.size());
        List<GrafanaDashboardBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            GrafanaDashboardApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new GrafanaDashboardBatchApiResponse.BatchFailure(
                        i,
                        GrafanaDashboardException.ErrorCode.INVALID_JSON.name(),
                        "null item"));
                continue;
            }
            try {
                String dashboardId = r.dashboardId() != null ? r.dashboardId() : "dash-" + i;
                if (r.dashboardJson() == null) {
                    results.add(null);
                    failures.add(new GrafanaDashboardBatchApiResponse.BatchFailure(
                            i,
                            GrafanaDashboardException.ErrorCode.INVALID_JSON.name(),
                            "null dashboardJson"));
                    continue;
                }
                results.add(validate(
                        dashboardId, r.dashboardJson(),
                        r.failOnVariableConflictOrDefault(),
                        r.warnOnBuiltinVarSilentOrDefault()));
            } catch (GrafanaDashboardException ex) {
                results.add(null);
                failures.add(new GrafanaDashboardBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：批量校验结果。
     * 与 GrafanaDashboardBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<GrafanaDashboardApiResponse> results,
            List<GrafanaDashboardBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
