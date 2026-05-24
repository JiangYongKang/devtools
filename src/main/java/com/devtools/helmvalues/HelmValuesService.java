package com.devtools.helmvalues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Helm Values 合并服务。
 * 职责单源：委托 HelmValuesParser 执行 YAML 解析、深度 merge、冲突检测、diff 摘要，
 * 禁止在 Controller 或适配层复制第二套键路径相等语义。
 *
 * 与 Helm 官方 merge 差异：
 * - 禁止静默类型 coerce，类型不匹配时产生 TYPE_CONFLICT witness
 * - 空 overlay 返回显式 EMPTY_OVERLAY 空态码，不静默返回 base
 * - 支持多种数组合并策略，不限于 Helm 默认的 REPLACE
 * - 提供深度守卫与键数上界，避免恶意输入导致 DoS
 *
 * 并发批量 merge：本服务为无状态 Spring Bean，输入只读，不做持久化，不做写操作，线程安全。
 * 并发批量 merge 为乐观无锁，每个请求独立解析，无版本冲突问题。
 */
@Service
public class HelmValuesService {

    /**
     * 中文说明：单条 values 合并入口。
     * 委托 HelmValuesParser 完成解析与合并；failOnTypeConflict=true 时类型冲突抛出异常阻断。
     * 相同输入对与 merge 选项下冲突列表与 diff hunk 确定（便于发布闸门对齐）。
     *
     * 数组 merge 策略：见 HelmValuesLimits.ArrayMergeStrategy 枚举说明。
     * null 覆盖语义：overlay 的 null 值会覆盖 base 的非 null 值（Helm 行为一致）。
     * 深度守卫：超过 MAX_NESTING_DEPTH 时截断并记录 witness。
     * 最坏情况键数上界：单文件 MAX_KEY_COUNT，解析前检查字节数，解析中累计键数。
     *
     * @param mergeId 合并标识
     * @param baseYaml base values YAML 字符串
     * @param overlayYaml overlay values YAML 字符串
     * @param arrayMergeStrategy 数组合并策略
     * @param failOnTypeConflict 类型冲突是否阻断
     * @param returnDiffOnly 是否仅返回 diff
     * @return 合并结果（永不为 null）
     */
    public HelmValuesApiResponse merge(
            String mergeId,
            String baseYaml,
            String overlayYaml,
            HelmValuesLimits.ArrayMergeStrategy arrayMergeStrategy,
            boolean failOnTypeConflict,
            boolean returnDiffOnly) {

        if (baseYaml == null) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "null base values",
                    "baseValues must not be null"
            );
        }

        HelmValuesParser.MergeOptions options = new HelmValuesParser.MergeOptions(
                arrayMergeStrategy,
                failOnTypeConflict,
                returnDiffOnly
        );

        HelmValuesParser.MergeResult mergeResult = HelmValuesParser.merge(mergeId, baseYaml, overlayYaml, options);

        int baseBytes = baseYaml != null ? baseYaml.getBytes().length : 0;
        int overlayBytes = overlayYaml != null ? overlayYaml.getBytes().length : 0;

        return HelmValuesParser.toApiResponse(mergeId, mergeResult, baseBytes, overlayBytes);
    }

    /**
     * 中文说明：基于请求对象执行合并。
     * 用于 Controller 层直接调用。
     */
    public HelmValuesApiResponse merge(HelmValuesApiRequest request) {
        String mergeId = request.mergeId() != null ? request.mergeId() : "default";
        return merge(
                mergeId,
                request.baseValues(),
                request.overlayValues(),
                request.arrayMergeStrategyOrDefault(),
                request.failOnTypeConflictOrDefault(),
                request.returnDiffOnlyOrDefault()
        );
    }

    /**
     * 中文说明：批量合并。
     * 对每个请求独立调用 merge；部分失败时记录 (index, errorCode, keyPath, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量对数上界：MAX_BATCH_PAIRS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult mergeBatch(List<HelmValuesApiRequest> items) {
        if (items == null) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null"
            );
        }
        if (items.size() > HelmValuesLimits.MAX_BATCH_PAIRS) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + HelmValuesLimits.MAX_BATCH_PAIRS + ", actual=" + items.size()
            );
        }

        List<HelmValuesApiResponse> results = new ArrayList<>(items.size());
        List<HelmValuesBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            HelmValuesApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new HelmValuesBatchApiResponse.BatchFailure(
                        i,
                        HelmValuesException.ErrorCode.INVALID_YAML.name(),
                        null,
                        "null item"
                ));
                continue;
            }
            try {
                String mergeId = r.mergeId() != null ? r.mergeId() : "merge-" + i;
                results.add(merge(mergeId, r.baseValues(), r.overlayValues(),
                        r.arrayMergeStrategyOrDefault(),
                        r.failOnTypeConflictOrDefault(),
                        r.returnDiffOnlyOrDefault()));
            } catch (HelmValuesException ex) {
                results.add(null);
                failures.add(new HelmValuesBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getKeyPath(),
                        ex.getMessage()
                ));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures)
        );
    }

    /**
     * 中文说明：批量合并结果。
     * 与 HelmValuesBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<HelmValuesApiResponse> results,
            List<HelmValuesBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
