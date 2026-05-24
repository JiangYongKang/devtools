package com.devtools.esdsl;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Elasticsearch Query DSL 摘要服务。
 * 职责单源：委托 EsDslParser 执行 JSON 遍历、DSL 分类、风险 witness、诊断聚合，
 * 禁止在 Controller 或适配层复制第二套 query 节点相等语义。
 *
 * 与任务 079 全文检索构造助手、183 NoSQL 排版的职责差异：
 * - 079：输入约束树，输出序列化 DSL（构造方向）
 * - 183：输入文档集合，输出排版结果（排版方向）
 * - 本服务：输入 DSL JSON，输出结构化摘要与风险（分析方向）
 * - 三者在 DOC 声明为弱耦合，禁止跨包复写核心逻辑，禁止跨包字段命名空间复用。
 *
 * 并发批量摘要：本服务为无状态 Spring Bean，输入只读，不做持久化，不做写操作，线程安全。
 */
@Service
public class EsDslService {

    /**
     * 中文说明：单条 DSL 摘要入口。
     * 委托 EsDslParser 完成解析与遍历；failOnScript=true 时若检测到 script 字段抛 SCRIPT_BLOCKED。
     * 相同 DSL 与选项下摘要树与严重级别列表确定（便于发布闸门对齐）。
     *
     * 最坏情况节点数上界：已由 EsDslParser 深度守卫与 aggs 数上界限制。
     *
     * @param dslId           调用方注入的 DSL 标识
     * @param dslText         Elasticsearch Query DSL JSON 文本
     * @param failOnScript    true 时检测到 script 即阻断
     * @param warnOnWildcard  true 时 wildcard 查询触发 WARNING
     * @return 摘要结果（永不为 null）
     */
    public EsDslApiResponse summarize(
            String dslId, String dslText, boolean failOnScript, boolean warnOnWildcard) {
        EsDslParser.ParseOptions options = new EsDslParser.ParseOptions(failOnScript, warnOnWildcard);
        EsDslParser.ParseResult parseResult = EsDslParser.parse(dslId, dslText, options);
        EsDslParser.SummaryContext ctx = EsDslParser.summarize(parseResult);
        return ctx.toResponse(dslId);
    }

    /**
     * 中文说明：基于已解析的 ParseResult 执行摘要。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public EsDslApiResponse summarizeParsed(EsDslParser.ParseResult parseResult) {
        EsDslParser.SummaryContext ctx = EsDslParser.summarize(parseResult);
        return ctx.toResponse(parseResult.dslId());
    }

    /**
     * 中文说明：批量摘要。
     * 对每个请求独立调用 summarize；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：EsDslLimits.MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult summarizeBatch(List<EsDslApiRequest> items) {
        if (items == null) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > EsDslLimits.MAX_BATCH_ITEMS) {
            throw new EsDslException(
                    EsDslException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + EsDslLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<EsDslApiResponse> results = new ArrayList<>(items.size());
        List<EsDslBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            EsDslApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new EsDslBatchApiResponse.BatchFailure(
                        i,
                        EsDslException.ErrorCode.INVALID_JSON.name(),
                        "null item"));
                continue;
            }
            try {
                String dslId = r.dslId() != null ? r.dslId() : "dsl-" + i;
                results.add(summarize(dslId, r.dsl(), r.failOnScriptOrDefault(), r.warnOnWildcardOrDefault()));
            } catch (EsDslException ex) {
                results.add(null);
                failures.add(new EsDslBatchApiResponse.BatchFailure(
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
     * 中文说明：批量摘要结果。
     * 与 EsDslBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<EsDslApiResponse> results,
            List<EsDslBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
