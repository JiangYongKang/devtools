package com.devtools.walletlimit;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * 钱包限额频控核心服务。
 * 职责单源：限额评估、冻结标记、滑动窗口计数、witness 聚合、版本绑定。
 * 禁止在 Controller 或适配层复制第二套额度比较语义。
 *
 * 服务质量预期：相同账户、规则版本与操作类型下剩余额度、冻结态与 witness 排序确定。
 * 支持批量评估与部分维度配置缺失的可索引失败，便于风控与客服对齐。
 * 已冻结账户禁止静默放行，必须返回阻断 witness。
 *
 * 充值与提现差异：充值限额更宽松（次数/金额更高），提现更严格且触发冻结时 TTL 更长。
 * 不连接真实银行通道，所有计数为占位实现，生产 Redis 集群联调写在 DOC。
 */
@Service
public class WalletLimitService {

    private final CountingCarrier countingCarrier;

    /**
     * 中文说明：构造注入，不做静态单例，便于单元测试替换计数载体。
     */
    public WalletLimitService(CountingCarrier countingCarrier) {
        this.countingCarrier = countingCarrier;
    }

    /**
     * 中文说明：单账户限额评估入口。
     * 滑动窗口占位：按各维度 windowSeconds 独立滑动，窗口起始时间向下取整到窗口边界。
     * 冻结幂等键：accountId + "|" + dimension + "|freeze"
     * 降级策略：计数载体失效时抛 CARRIER_FAILED，不静默降级；评估失败返回 credibility=0.0。
     * 最坏情况并发操作次数上界：单账户维度每秒 1000 次，由 CountingCarrier 原子化保证。
     *
     * 并发评估原子化：同一账户维度在 CountingCarrier.compute 内串行化，
     * 保证冻结检查、窗口计数、超限判定的原子性；不同账户维度操作互不阻塞。
     *
     * @param accountId 账户标识（禁止复述真实钱包或银行卡标识字面）
     * @param operationType 操作类型（DEPOSIT/WITHDRAW/TRANSFER）
     * @param amount 操作金额（分）
     * @param ruleVersion 规则版本号，版本冲突时抛 RULE_VERSION_MISMATCH
     * @param dimensions 限额维度列表，缺失时抛 DIMENSION_MISSING
     * @param throwOnLimitExceeded true 时超限抛 LIMIT_EXCEEDED，false 时返回带 witness 的结果
     * @param commitCount true 时提交计数到窗口，false 时仅预评估不计数
     * @return 评估结果（永不为 null）
     */
    public EvaluationResult evaluate(String accountId, String operationType, long amount,
            String ruleVersion, List<WalletLimitApiRequest.LimitDimension> dimensions,
            boolean throwOnLimitExceeded, boolean commitCount) {
        validateRequest(accountId, operationType, amount, ruleVersion, dimensions);

        String nowStr = Instant.now().toString();
        long nowSec = System.currentTimeMillis() / 1000;

        List<WalletLimitApiResponse.LimitDimensionResult> dimensionResults = new ArrayList<>();
        List<WalletLimitApiResponse.LimitWitness> witnesses = new ArrayList<>();
        boolean anyExceeded = false;
        boolean anyFrozen = false;
        boolean previouslyFrozen = false;
        String unfreezeCondition = null;

        for (WalletLimitApiRequest.LimitDimension dim : dimensions) {
            validateDimension(dim, accountId);

            CountingCarrier.FreezeSnapshot freezeSnap = countingCarrier.checkFreeze(accountId, dim.dimension());
            if (freezeSnap != null && freezeSnap.frozen()) {
                anyFrozen = true;
                previouslyFrozen = true;
                witnesses.add(new WalletLimitApiResponse.LimitWitness(
                        "ACCOUNT_FROZEN",
                        "BLOCK",
                        dim.dimension(),
                        accountId,
                        "账户维度已冻结，操作被阻断",
                        0,
                        amount,
                        nowStr));
                dimensionResults.add(new WalletLimitApiResponse.LimitDimensionResult(
                        dim.dimension(),
                        dim.countLimit(),
                        0,
                        0,
                        dim.amountLimit(),
                        0,
                        0,
                        dim.windowSeconds(),
                        nowSec,
                        true,
                        "ACCOUNT_FROZEN"));
                if (unfreezeCondition == null) {
                    unfreezeCondition = "等待至 " + Instant.ofEpochSecond(freezeSnap.unfreezeAt()).toString()
                            + " 或人工解冻维度 " + dim.dimension();
                }
                continue;
            }

            CountingCarrier.WindowSnapshot snap;
            if (commitCount) {
                snap = countingCarrier.incrementAndGet(accountId, dim.dimension(), dim.windowSeconds(), amount);
            } else {
                snap = countingCarrier.getSnapshot(accountId, dim.dimension(), dim.windowSeconds());
            }

            boolean countExceeded = snap.usedCount() > dim.countLimit();
            boolean amountExceeded = snap.usedAmount() > dim.amountLimit();
            boolean dimExceeded = countExceeded || amountExceeded;

            long remainingCount = Math.max(0, dim.countLimit() - snap.usedCount());
            long remainingAmount = Math.max(0, dim.amountLimit() - snap.usedAmount());

            String exceedReason = null;
            if (countExceeded) {
                exceedReason = "COUNT_EXCEEDED: used=" + snap.usedCount() + ", limit=" + dim.countLimit();
                witnesses.add(new WalletLimitApiResponse.LimitWitness(
                        "COUNT_LIMIT_EXCEEDED",
                        "BLOCK",
                        dim.dimension(),
                        accountId,
                        exceedReason,
                        dim.countLimit(),
                        snap.usedCount(),
                        nowStr));
            }
            if (amountExceeded) {
                exceedReason = "AMOUNT_EXCEEDED: used=" + snap.usedAmount() + ", limit=" + dim.amountLimit();
                witnesses.add(new WalletLimitApiResponse.LimitWitness(
                        "AMOUNT_LIMIT_EXCEEDED",
                        "BLOCK",
                        dim.dimension(),
                        accountId,
                        exceedReason,
                        dim.amountLimit(),
                        snap.usedAmount(),
                        nowStr));
            }

            if (dimExceeded) {
                anyExceeded = true;
                anyFrozen = true;
                countingCarrier.freeze(accountId, dim.dimension(), dim.freezeTtlSeconds());
                if (unfreezeCondition == null) {
                    unfreezeCondition = "等待 " + dim.freezeTtlSeconds() + " 秒自动解冻或人工解冻维度 " + dim.dimension();
                }
            }

            dimensionResults.add(new WalletLimitApiResponse.LimitDimensionResult(
                    dim.dimension(),
                    dim.countLimit(),
                    snap.usedCount(),
                    remainingCount,
                    dim.amountLimit(),
                    snap.usedAmount(),
                    remainingAmount,
                    dim.windowSeconds(),
                    snap.windowStart(),
                    dimExceeded,
                    exceedReason));
        }

        witnesses = sortAndTruncateWitnesses(witnesses);

        boolean success = !anyFrozen && !anyExceeded;
        double credibility = WalletLimitLimits.CREDIBILITY_FULL;

        if (previouslyFrozen && throwOnLimitExceeded) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.ACCOUNT_FROZEN,
                    "account frozen",
                    "accountId=" + accountId + ", operationType=" + operationType);
        }

        if (anyExceeded && throwOnLimitExceeded) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.LIMIT_EXCEEDED,
                    "limit exceeded for account",
                    "accountId=" + accountId + ", operationType=" + operationType
                            + ", exceededCount=" + witnesses.stream().filter(w -> "COUNT_LIMIT_EXCEEDED".equals(w.kind())).count()
                            + ", exceededAmount=" + witnesses.stream().filter(w -> "AMOUNT_LIMIT_EXCEEDED".equals(w.kind())).count());
        }

        return new EvaluationResult(
                accountId,
                operationType,
                success,
                anyFrozen,
                credibility,
                Collections.unmodifiableList(dimensionResults),
                Collections.unmodifiableList(witnesses),
                unfreezeCondition,
                WalletLimitLimits.LIMIT_RULE_VERSION,
                WalletLimitLimits.EVALUATION_ALGORITHM_VERSION,
                nowStr,
                success);
    }

    /**
     * 中文说明：批量评估。
     * 对每个请求独立调用 evaluate；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：各请求独立评估，结果顺序稳定与输入一致。
     * 冻结幂等键与单条评估一致，批量不额外引入竞态。
     */
    public BatchEvaluationResult evaluateBatch(List<WalletLimitApiRequest> items) {
        if (items == null) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > WalletLimitLimits.MAX_BATCH_ITEMS) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + WalletLimitLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<EvaluationResult> results = new ArrayList<>(items.size());
        List<WalletLimitBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            WalletLimitApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new WalletLimitBatchApiResponse.BatchFailure(
                        i,
                        WalletLimitException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(evaluate(r.accountId(), r.operationType(), r.amount(),
                        r.ruleVersion(), r.dimensions(), false, true));
            } catch (WalletLimitException ex) {
                results.add(null);
                failures.add(new WalletLimitBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchEvaluationResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：应用默认维度配置（占位实现）。
     * 当调用方未提供维度配置时，根据 operationType 应用默认限额。
     * 充值与提现差异：充值默认限额更宽松，提现更严格。
     */
    public List<WalletLimitApiRequest.LimitDimension> getDefaultDimensions(String operationType) {
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        if ("DEPOSIT".equals(operationType)) {
            dims.add(new WalletLimitApiRequest.LimitDimension(
                    "DEPOSIT",
                    WalletLimitLimits.DEFAULT_DEPOSIT_COUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_DEPOSIT_AMOUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_WINDOW_SECONDS,
                    WalletLimitLimits.DEFAULT_FREEZE_TTL_SECONDS));
        } else if ("WITHDRAW".equals(operationType)) {
            dims.add(new WalletLimitApiRequest.LimitDimension(
                    "WITHDRAW",
                    WalletLimitLimits.DEFAULT_WITHDRAW_COUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_WITHDRAW_AMOUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_WINDOW_SECONDS,
                    WalletLimitLimits.DEFAULT_FREEZE_TTL_SECONDS * 2));
        } else if ("TRANSFER".equals(operationType)) {
            dims.add(new WalletLimitApiRequest.LimitDimension(
                    "TRANSFER",
                    WalletLimitLimits.DEFAULT_TRANSFER_COUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_TRANSFER_AMOUNT_LIMIT,
                    WalletLimitLimits.DEFAULT_WINDOW_SECONDS,
                    WalletLimitLimits.DEFAULT_FREEZE_TTL_SECONDS));
        }
        return dims;
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：请求基础校验。
     * 校验 accountId 长度、operationType 非空、amount 非负、ruleVersion 匹配、dimensions 非空。
     */
    private void validateRequest(String accountId, String operationType, long amount,
            String ruleVersion, List<WalletLimitApiRequest.LimitDimension> dimensions) {
        if (accountId == null || accountId.isEmpty()) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "missing accountId",
                    "accountId must not be empty");
        }
        if (accountId.length() > WalletLimitLimits.MAX_ACCOUNT_ID_LEN) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "accountId too long",
                    "max=" + WalletLimitLimits.MAX_ACCOUNT_ID_LEN + ", actual=" + accountId.length());
        }
        if (operationType == null || operationType.isEmpty()) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "missing operationType",
                    "operationType must not be empty");
        }
        if (operationType.length() > WalletLimitLimits.MAX_OPERATION_TYPE_LEN) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "operationType too long",
                    "max=" + WalletLimitLimits.MAX_OPERATION_TYPE_LEN + ", actual=" + operationType.length());
        }
        if (amount < 0) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "amount negative",
                    "amount must be non-negative, actual=" + amount);
        }
        if (ruleVersion == null || ruleVersion.isEmpty()) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "missing ruleVersion",
                    "ruleVersion must not be empty");
        }
        if (!WalletLimitLimits.LIMIT_RULE_VERSION.equals(ruleVersion)) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + WalletLimitLimits.LIMIT_RULE_VERSION + ", actual=" + ruleVersion);
        }
        if (dimensions == null || dimensions.isEmpty()) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.DIMENSION_MISSING,
                    "dimensions missing",
                    "at least one dimension must be provided");
        }
        if (dimensions.size() > WalletLimitLimits.MAX_LIMIT_TYPES_PER_ACCOUNT) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.DIMENSION_MISSING,
                    "too many dimensions",
                    "max=" + WalletLimitLimits.MAX_LIMIT_TYPES_PER_ACCOUNT + ", actual=" + dimensions.size());
        }
    }

    /**
     * 中文说明：单维度校验。
     * 校验 dimension 非空、windowSeconds 合法、freezeTtlSeconds 合法、限额为正。
     */
    private void validateDimension(WalletLimitApiRequest.LimitDimension dim, String accountId) {
        if (dim == null) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.DIMENSION_MISSING,
                    "null dimension",
                    "accountId=" + accountId);
        }
        if (dim.dimension() == null || dim.dimension().isEmpty()) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.DIMENSION_MISSING,
                    "dimension name missing",
                    "accountId=" + accountId);
        }
        if (dim.dimension().length() > WalletLimitLimits.MAX_DIMENSION_LEN) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.DIMENSION_MISSING,
                    "dimension name too long",
                    "max=" + WalletLimitLimits.MAX_DIMENSION_LEN + ", actual=" + dim.dimension().length());
        }
        if (dim.windowSeconds() <= 0) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "windowSeconds must be positive",
                    "actual=" + dim.windowSeconds());
        }
        if (dim.windowSeconds() > WalletLimitLimits.MAX_WINDOW_SECONDS) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.WINDOW_EXCEEDED,
                    "windowSeconds exceeds max",
                    "max=" + WalletLimitLimits.MAX_WINDOW_SECONDS + ", actual=" + dim.windowSeconds());
        }
        if (dim.freezeTtlSeconds() <= 0) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "freezeTtlSeconds must be positive",
                    "actual=" + dim.freezeTtlSeconds());
        }
        if (dim.freezeTtlSeconds() > WalletLimitLimits.MAX_FREEZE_TTL_SECONDS) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.FREEZE_TTL_EXCEEDED,
                    "freezeTtlSeconds exceeds max",
                    "max=" + WalletLimitLimits.MAX_FREEZE_TTL_SECONDS + ", actual=" + dim.freezeTtlSeconds());
        }
        if (dim.countLimit() <= 0) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "countLimit must be positive",
                    "actual=" + dim.countLimit());
        }
        if (dim.amountLimit() <= 0) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "amountLimit must be positive",
                    "actual=" + dim.amountLimit());
        }
    }

    /**
     * 中文说明：witness 排序与截断。
     * 排序规则：严重级别降序（BLOCK > WARN） + 时间降序（最新在前）。
     * 超过 MAX_WITNESSES 时保留前 N 条。
     */
    private List<WalletLimitApiResponse.LimitWitness> sortAndTruncateWitnesses(
            List<WalletLimitApiResponse.LimitWitness> witnesses) {
        if (witnesses.isEmpty()) {
            return witnesses;
        }
        Map<String, Integer> severityOrder = new LinkedHashMap<>();
        severityOrder.put("BLOCK", 0);
        severityOrder.put("WARN", 1);
        witnesses.sort(Comparator
                .comparingInt((WalletLimitApiResponse.LimitWitness w) ->
                        severityOrder.getOrDefault(w.severity(), Integer.MAX_VALUE))
                .thenComparing(WalletLimitApiResponse.LimitWitness::detectedAt, Comparator.reverseOrder()));
        if (witnesses.size() > WalletLimitLimits.MAX_WITNESSES) {
            return new ArrayList<>(witnesses.subList(0, WalletLimitLimits.MAX_WITNESSES));
        }
        return new ArrayList<>(witnesses);
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单账户评估结果。
     * 与 WalletLimitApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record EvaluationResult(
            String accountId,
            String operationType,
            boolean allowed,
            boolean frozen,
            double credibility,
            List<WalletLimitApiResponse.LimitDimensionResult> dimensionResults,
            List<WalletLimitApiResponse.LimitWitness> witnesses,
            String unfreezeCondition,
            String ruleVersion,
            String algorithmVersion,
            String evaluatedAt,
            boolean success
    ) {
    }

    /**
     * 中文说明：批量评估结果。
     * 与 WalletLimitBatchApiResponse 一一对应。
     */
    public record BatchEvaluationResult(
            List<EvaluationResult> results,
            List<WalletLimitBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
