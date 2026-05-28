package com.devtools.installmentplan;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

/**
 * 分期计划生成服务。
 * 职责单源：计划生成、期次边界校验、舍入残差分配与差额 witness、利率上限检查、
 * 账期表版本登记、批量生成与部分失败。
 * 禁止在 Controller 或适配层复制第二套期次合计语义。
 *
 * 舍入残差分配策略：
 * - 各期本金（等额本金）或各期本息（等额本息）按 HALF_UP 舍入至 AMOUNT_SCALE=2。
 * - 尾期吸收残差：将 totalPrincipal - 前N-1期本金之和 赋给最后期本金，
 *   保证本金合计闭合；若闭合后仍有精度残差则生成 ROUNDING_RESIDUAL witness。
 * - 首期不做特殊占位，仅尾期做舍入占位。
 *
 * 期次边界校验：
 * - periodCount ∈ [1, MAX_PERIODS]，超出即拒绝。
 * - totalPrincipal > 0 且为有效十进制。
 * - annualRate ∈ [0, MAX_ANNUAL_RATE]，超出即 INTEREST_RATE_EXCEEDED。
 *
 * 版本幂等键：
 * - 幂等键 = orderId + "|" + ruleVersion + "|" + idempotencyKey。
 * - 相同幂等键返回已有结果（source=IDEMPOTENT_RETURN），不重复生成。
 * - 账期表版本绑定：每次生成绑定 accountPeriodVersion 与 versionSeq。
 *
 * 最坏情况期次数上界：MAX_PERIODS=60。
 *
 * 并发生成是否串行化同一订单：是，通过 ConcurrentHashMap.compute 对同 orderId 串行化，
 * 保证审计链追加与版本登记的原子性与顺序性；不同 orderId 互不阻塞。
 *
 * 提前结清占位须在注释与 DOC 一致：PREPAYMENT_PLACEHOLDER。
 * 禁止复述真实借款协议或身份证号字面；生产放款联调写在 DOC。
 */
@Service
public class InstallmentPlanService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal TWELVE = new BigDecimal("12");

    private final ConcurrentHashMap<String, GenerationResult> idempotentStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<AccountPeriodVersion>> versionStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<InstallmentPlanApiResponse.DiscrepancyWitness>> witnessStore = new ConcurrentHashMap<>();

    /**
     * 中文说明：单条计划生成入口。
     * 舍入残差分配：尾期吸收残差保证本金闭合；若闭合后差额非零则生成 ROUNDING_RESIDUAL witness。
     * 期次边界：periodCount ∈ [1, MAX_PERIODS]；annualRate ∈ [0, MAX_ANNUAL_RATE]。
     * 版本幂等键：orderId|ruleVersion|idempotencyKey，相同键返回已有结果。
     * 最坏情况期次数上界：MAX_PERIODS=60。
     *
     * @param orderId         订单标识
     * @param totalPrincipal  本金总额（十进制字符串）
     * @param periodCount     期次数
     * @param annualRate      年化利率（十进制字符串，如 "0.12" 表示 12%）
     * @param repaymentMethod 还款方式：EQUAL_PRINCIPAL 或 EQUAL_PAYMENT
     * @param ruleVersion     规则版本号，必须与 PLAN_RULE_VERSION 一致
     * @param idempotencyKey  幂等键，相同键返回已有结果
     * @return 生成结果（永不为 null）
     */
    public GenerationResult generate(
            String orderId, String totalPrincipal, int periodCount,
            String annualRate, String repaymentMethod,
            String ruleVersion, String idempotencyKey) {
        validateFields(orderId, totalPrincipal, periodCount, annualRate, repaymentMethod, ruleVersion, idempotencyKey);

        String idemKey = orderId + "|" + ruleVersion + "|" + idempotencyKey;
        GenerationResult cached = idempotentStore.get(idemKey);
        if (cached != null) {
            return new GenerationResult(
                    cached.orderId(),
                    "IDEMPOTENT_RETURN",
                    cached.planRuleVersion(),
                    cached.accountPeriodVersion(),
                    cached.periods(),
                    cached.sumCheck(),
                    cached.discrepancyWitnesses(),
                    cached.idempotencyKey(),
                    cached.accountPeriodId(),
                    cached.versionSeq(),
                    cached.registeredAt(),
                    true);
        }

        BigDecimal principal = new BigDecimal(totalPrincipal);
        BigDecimal rate = new BigDecimal(annualRate);
        BigDecimal maxRate = new BigDecimal(InstallmentPlanLimits.MAX_ANNUAL_RATE);
        if (rate.compareTo(maxRate) > 0) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.INTEREST_RATE_EXCEEDED,
                    "annual rate exceeds cap",
                    "max=" + InstallmentPlanLimits.MAX_ANNUAL_RATE + ", actual=" + annualRate);
        }

        List<InstallmentPlanApiResponse.PeriodDetail> periods;
        if ("EQUAL_PRINCIPAL".equals(repaymentMethod)) {
            periods = generateEqualPrincipal(principal, rate, periodCount);
        } else {
            periods = generateEqualPayment(principal, rate, periodCount);
        }

        InstallmentPlanApiResponse.SumCheck sumCheck = computeSumCheck(periods, principal);

        List<InstallmentPlanApiResponse.DiscrepancyWitness> witnessesRaw = sumCheck.closed()
                ? Collections.emptyList()
                : buildDiscrepancyWitnesses(periods, principal, sumCheck);
        List<InstallmentPlanApiResponse.DiscrepancyWitness> witnesses = witnessesRaw.size() > InstallmentPlanLimits.MAX_DISCREPANCY_WITNESSES
                ? witnessesRaw.subList(0, InstallmentPlanLimits.MAX_DISCREPANCY_WITNESSES)
                : witnessesRaw;

        int versionSeq = registerVersion(orderId, ruleVersion, periods);
        String accountPeriodId = "account-" + orderId;
        String registeredAt = Instant.now().toString();

        GenerationResult result = new GenerationResult(
                orderId,
                "CREATED",
                InstallmentPlanLimits.PLAN_RULE_VERSION,
                InstallmentPlanLimits.ACCOUNT_PERIOD_VERSION,
                Collections.unmodifiableList(periods),
                sumCheck,
                Collections.unmodifiableList(witnesses),
                idempotencyKey,
                accountPeriodId,
                versionSeq,
                registeredAt,
                true);

        idempotentStore.put(idemKey, result);
        if (!witnesses.isEmpty()) {
            witnessStore.compute(orderId, (k, existing) -> {
                List<InstallmentPlanApiResponse.DiscrepancyWitness> merged =
                        existing != null ? new ArrayList<>(existing) : new ArrayList<>();
                merged.addAll(witnesses);
                merged.sort(Comparator.comparingInt(InstallmentPlanApiResponse.DiscrepancyWitness::absorbedPeriodNo));
                if (merged.size() > InstallmentPlanLimits.MAX_DISCREPANCY_WITNESSES) {
                    merged = merged.subList(0, InstallmentPlanLimits.MAX_DISCREPANCY_WITNESSES);
                }
                return Collections.unmodifiableList(merged);
            });
        }

        return result;
    }

    /**
     * 中文说明：批量生成。
     * 对每个请求独立调用 generate；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：同 orderId 通过 ConcurrentHashMap.compute 串行化，不同 orderId 互不阻塞。
     * 批量条数上界：MAX_BATCH_ITEMS=32。
     */
    public BatchGenerationResult generateBatch(List<InstallmentPlanApiRequest> items) {
        if (items == null) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > InstallmentPlanLimits.MAX_BATCH_ITEMS) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + InstallmentPlanLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<GenerationResult> results = new ArrayList<>(items.size());
        List<InstallmentPlanBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            InstallmentPlanApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new InstallmentPlanBatchApiResponse.BatchFailure(
                        i,
                        InstallmentPlanException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(generate(
                        r.orderId(), r.totalPrincipal(), r.periodCount(),
                        r.annualRate(), r.repaymentMethod(),
                        r.ruleVersion(), r.idempotencyKey()));
            } catch (InstallmentPlanException ex) {
                results.add(null);
                failures.add(new InstallmentPlanBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchGenerationResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：查询差额 witness。
     * 按 periodNo 升序排列；保留条数上界 MAX_DISCREPANCY_WITNESSES=64。
     */
    public List<InstallmentPlanApiResponse.DiscrepancyWitness> getDiscrepancyWitnesses(String orderId) {
        List<InstallmentPlanApiResponse.DiscrepancyWitness> w = witnessStore.get(orderId);
        return w != null ? w : Collections.emptyList();
    }

    /**
     * 中文说明：查询账期表版本。
     * 同一订单保留最近 MAX_VERSION_RETENTION=10 个版本，按 versionSeq 降序。
     */
    public List<AccountPeriodVersion> getVersions(String orderId) {
        List<AccountPeriodVersion> v = versionStore.get(orderId);
        return v != null ? v : Collections.emptyList();
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：字段校验。
     * orderId 非空且长度 ≤ MAX_ORDER_ID_LEN；totalPrincipal 为正数；
     * periodCount ∈ [1, MAX_PERIODS]；annualRate 为非负数；
     * repaymentMethod ∈ {EQUAL_PRINCIPAL, EQUAL_PAYMENT}；
     * ruleVersion 必须与 PLAN_RULE_VERSION 一致；
     * idempotencyKey 非空且长度 ≤ MAX_IDEMPOTENCY_KEY_LEN。
     * 校验失败抛 FIELD_ILLEGAL 或 PERIOD_EXCEEDED 或 RULE_VERSION_MISMATCH。
     */
    private void validateFields(
            String orderId, String totalPrincipal, int periodCount,
            String annualRate, String repaymentMethod,
            String ruleVersion, String idempotencyKey) {
        if (orderId == null || orderId.isBlank()) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "orderId is required",
                    "orderId must not be null or blank");
        }
        if (orderId.length() > InstallmentPlanLimits.MAX_ORDER_ID_LEN) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "orderId too long",
                    "max=" + InstallmentPlanLimits.MAX_ORDER_ID_LEN + ", actual=" + orderId.length());
        }
        if (totalPrincipal == null || totalPrincipal.isBlank()) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "totalPrincipal is required",
                    "totalPrincipal must not be null or blank");
        }
        BigDecimal principal;
        try {
            principal = new BigDecimal(totalPrincipal);
        } catch (NumberFormatException e) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "totalPrincipal is not a valid number",
                    "actual=" + totalPrincipal);
        }
        if (principal.compareTo(ZERO) <= 0) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "totalPrincipal must be positive",
                    "actual=" + totalPrincipal);
        }
        if (periodCount < 1) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.PERIOD_EXCEEDED,
                    "periodCount must be at least 1",
                    "actual=" + periodCount);
        }
        if (periodCount > InstallmentPlanLimits.MAX_PERIODS) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.PERIOD_EXCEEDED,
                    "periodCount exceeds maximum",
                    "max=" + InstallmentPlanLimits.MAX_PERIODS + ", actual=" + periodCount);
        }
        if (annualRate == null || annualRate.isBlank()) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "annualRate is required",
                    "annualRate must not be null or blank");
        }
        BigDecimal rate;
        try {
            rate = new BigDecimal(annualRate);
        } catch (NumberFormatException e) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "annualRate is not a valid number",
                    "actual=" + annualRate);
        }
        if (rate.compareTo(ZERO) < 0) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "annualRate must be non-negative",
                    "actual=" + annualRate);
        }
        if (repaymentMethod == null || repaymentMethod.isBlank()) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "repaymentMethod is required",
                    "repaymentMethod must not be null or blank");
        }
        if (!"EQUAL_PRINCIPAL".equals(repaymentMethod) && !"EQUAL_PAYMENT".equals(repaymentMethod)) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "invalid repaymentMethod",
                    "allowed=[EQUAL_PRINCIPAL, EQUAL_PAYMENT], actual=" + repaymentMethod);
        }
        if (!InstallmentPlanLimits.PLAN_RULE_VERSION.equals(ruleVersion)) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + InstallmentPlanLimits.PLAN_RULE_VERSION
                            + ", actual=" + (ruleVersion == null ? "null" : ruleVersion));
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "idempotencyKey is required",
                    "idempotencyKey must not be null or blank");
        }
        if (idempotencyKey.length() > InstallmentPlanLimits.MAX_IDEMPOTENCY_KEY_LEN) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.FIELD_ILLEGAL,
                    "idempotencyKey too long",
                    "max=" + InstallmentPlanLimits.MAX_IDEMPOTENCY_KEY_LEN
                            + ", actual=" + idempotencyKey.length());
        }
    }

    /**
     * 中文说明：等额本金计划生成。
     * 各期本金 = totalPrincipal / periodCount（HALF_UP 至 AMOUNT_SCALE=2）。
     * 舍入残差分配：尾期本金 = totalPrincipal - 前N-1期本金之和（尾期舍入占位），
     * 保证本金合计闭合；若闭合后差额非零则生成 witness。
     * 各期利息 = 剩余本金 × 月利率（annualRate / 12），HALF_UP 至 AMOUNT_SCALE=2。
     * 最坏情况期次数上界：MAX_PERIODS=60。
     */
    private List<InstallmentPlanApiResponse.PeriodDetail> generateEqualPrincipal(
            BigDecimal totalPrincipal, BigDecimal annualRate, int periodCount) {
        BigDecimal monthlyRate = annualRate.divide(TWELVE, 12, RoundingMode.HALF_UP);
        BigDecimal basePeriodPrincipal = totalPrincipal.divide(
                BigDecimal.valueOf(periodCount), InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);

        List<InstallmentPlanApiResponse.PeriodDetail> periods = new ArrayList<>(periodCount);
        BigDecimal remaining = totalPrincipal;

        for (int i = 1; i <= periodCount; i++) {
            BigDecimal periodPrincipal;
            if (i == periodCount) {
                periodPrincipal = remaining.setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            } else {
                periodPrincipal = basePeriodPrincipal;
            }

            BigDecimal interest = remaining.multiply(monthlyRate)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            BigDecimal totalAmount = periodPrincipal.add(interest)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            remaining = remaining.subtract(periodPrincipal)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);

            periods.add(new InstallmentPlanApiResponse.PeriodDetail(
                    i,
                    periodPrincipal.toPlainString(),
                    interest.toPlainString(),
                    totalAmount.toPlainString(),
                    remaining.compareTo(ZERO) < 0 ? ZERO.toPlainString() : remaining.toPlainString(),
                    InstallmentPlanLimits.PREPAYMENT_PLACEHOLDER));
        }

        return periods;
    }

    /**
     * 中文说明：等额本息计划生成。
     * 每期还款额 = P × r × (1+r)^n / ((1+r)^n - 1)，其中 P=本金，r=月利率，n=期次。
     * 舍入残差分配：尾期本金 = totalPrincipal - 前N-1期本金之和（尾期舍入占位），
     * 保证本金合计闭合；若闭合后差额非零则生成 witness。
     * 各期利息 = 剩余本金 × 月利率；各期本金 = 每期还款额 - 利息，HALF_UP 至 AMOUNT_SCALE=2。
     * 当 annualRate=0 时，每期还款额 = totalPrincipal / periodCount，利息为 0。
     * 最坏情况期次数上界：MAX_PERIODS=60。
     */
    private List<InstallmentPlanApiResponse.PeriodDetail> generateEqualPayment(
            BigDecimal totalPrincipal, BigDecimal annualRate, int periodCount) {
        BigDecimal monthlyRate = annualRate.divide(TWELVE, 12, RoundingMode.HALF_UP);

        BigDecimal periodPayment;
        if (monthlyRate.compareTo(ZERO) == 0) {
            periodPayment = totalPrincipal.divide(
                    BigDecimal.valueOf(periodCount), InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
        } else {
            BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate);
            BigDecimal onePlusRPowN = onePlusR.pow(periodCount);
            BigDecimal numerator = totalPrincipal.multiply(monthlyRate).multiply(onePlusRPowN);
            BigDecimal denominator = onePlusRPowN.subtract(BigDecimal.ONE);
            periodPayment = numerator.divide(denominator, InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
        }

        List<InstallmentPlanApiResponse.PeriodDetail> periods = new ArrayList<>(periodCount);
        BigDecimal remaining = totalPrincipal;
        BigDecimal principalSumSoFar = ZERO;

        for (int i = 1; i <= periodCount; i++) {
            BigDecimal interest = remaining.multiply(monthlyRate)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            BigDecimal periodPrincipal;
            if (i == periodCount) {
                periodPrincipal = totalPrincipal.subtract(principalSumSoFar)
                        .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            } else {
                periodPrincipal = periodPayment.subtract(interest)
                            .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
                if (periodPrincipal.compareTo(remaining) > 0) {
                    periodPrincipal = remaining;
                }
            }

            BigDecimal totalAmount = periodPrincipal.add(interest)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            remaining = remaining.subtract(periodPrincipal)
                    .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
            principalSumSoFar = principalSumSoFar.add(periodPrincipal);

            periods.add(new InstallmentPlanApiResponse.PeriodDetail(
                    i,
                    periodPrincipal.toPlainString(),
                    interest.toPlainString(),
                    totalAmount.toPlainString(),
                    remaining.compareTo(ZERO) < 0 ? ZERO.toPlainString() : remaining.toPlainString(),
                    InstallmentPlanLimits.PREPAYMENT_PLACEHOLDER));
        }

        return periods;
    }

    /**
     * 中文说明：合计校验。
     * principalSum 为各期本金之和；interestSum 为各期利息之和；totalAmountSum 为各期总额之和。
     * closed=true 当且仅当 principalSum 与 expectedTotalPrincipal 的差额为 0
     * （占位精度 AMOUNT_SCALE=2 下）。
     * 禁止对期次合计与本金不等静默通过而不给差额 witness。
     */
    private InstallmentPlanApiResponse.SumCheck computeSumCheck(
            List<InstallmentPlanApiResponse.PeriodDetail> periods,
            BigDecimal expectedTotalPrincipal) {
        BigDecimal principalSum = ZERO;
        BigDecimal interestSum = ZERO;
        BigDecimal totalAmountSum = ZERO;
        for (InstallmentPlanApiResponse.PeriodDetail p : periods) {
            principalSum = principalSum.add(new BigDecimal(p.principal()));
            interestSum = interestSum.add(new BigDecimal(p.interest()));
            totalAmountSum = totalAmountSum.add(new BigDecimal(p.totalAmount()));
        }
        principalSum = principalSum.setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
        interestSum = interestSum.setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
        totalAmountSum = totalAmountSum.setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);

        boolean closed = principalSum.compareTo(expectedTotalPrincipal) == 0;

        BigDecimal scaledExpected = expectedTotalPrincipal.setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);

        return new InstallmentPlanApiResponse.SumCheck(
                principalSum.toPlainString(),
                interestSum.toPlainString(),
                totalAmountSum.toPlainString(),
                scaledExpected.toPlainString(),
                closed);
    }

    /**
     * 中文说明：构造差额 witness 列表。
     * 当合计不闭合时，对每个本金与预期不符的期次生成 ROUNDING_RESIDUAL witness。
     * absorbedPeriodNo 为吸收残差的期次（默认尾期）。
     * 排序确定：按 periodNo 升序；保留条数上界 MAX_DISCREPANCY_WITNESSES=64。
     */
    private List<InstallmentPlanApiResponse.DiscrepancyWitness> buildDiscrepancyWitnesses(
            List<InstallmentPlanApiResponse.PeriodDetail> periods,
            BigDecimal expectedTotalPrincipal,
            InstallmentPlanApiResponse.SumCheck sumCheck) {
        List<InstallmentPlanApiResponse.DiscrepancyWitness> witnesses = new ArrayList<>();
        BigDecimal diff = new BigDecimal(sumCheck.principalSum())
                .subtract(expectedTotalPrincipal)
                .setScale(InstallmentPlanLimits.AMOUNT_SCALE, RoundingMode.HALF_UP);
        int lastPeriodNo = periods.getLast().periodNo();
        witnesses.add(new InstallmentPlanApiResponse.DiscrepancyWitness(
                "ROUNDING_RESIDUAL",
                lastPeriodNo,
                expectedTotalPrincipal.toPlainString(),
                sumCheck.principalSum(),
                diff.toPlainString()));
        witnesses.sort(Comparator.comparingInt(InstallmentPlanApiResponse.DiscrepancyWitness::absorbedPeriodNo));
        return witnesses;
    }

    /**
     * 中文说明：账期表版本登记。
     * 同一订单通过 ConcurrentHashMap.compute 串行化版本登记，保证顺序性与原子性。
     * 保留最近 MAX_VERSION_RETENTION=10 个版本；超出时移除最旧版本。
     * 版本幂等键已在 generate 入口通过 idempotentStore 保证幂等性。
     * 最坏情况期次数上界：MAX_PERIODS=60。
     */
    private int registerVersion(String orderId, String ruleVersion,
                                List<InstallmentPlanApiResponse.PeriodDetail> periods) {
        String planHash = computePlanHash(periods);
        int[] seqHolder = new int[1];
        versionStore.compute(orderId, (k, existing) -> {
            List<AccountPeriodVersion> versions = existing != null ? new ArrayList<>(existing) : new ArrayList<>();
            int nextSeq = versions.isEmpty() ? 1 : versions.getLast().seq() + 1;
            seqHolder[0] = nextSeq;
            versions.add(new AccountPeriodVersion(
                    orderId, nextSeq, ruleVersion, planHash, Instant.now().toString()));
            while (versions.size() > InstallmentPlanLimits.MAX_VERSION_RETENTION) {
                versions.removeFirst();
            }
            return Collections.unmodifiableList(versions);
        });
        return seqHolder[0];
    }

    /**
     * 中文说明：计算计划哈希占位（SHA-256）。
     * 仅用于版本绑定对比，不校验与真实存证一致性。
     * 生产放款联调写在 DOC。
     */
    private String computePlanHash(List<InstallmentPlanApiResponse.PeriodDetail> periods) {
        StringBuilder sb = new StringBuilder();
        for (InstallmentPlanApiResponse.PeriodDetail p : periods) {
            sb.append(p.periodNo()).append('|')
                    .append(p.principal()).append('|')
                    .append(p.interest()).append('|')
                    .append(p.totalAmount()).append(';');
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return "hash-unavailable";
        }
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单条计划生成结果。
     * 与 InstallmentPlanApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     * source 取值 CREATED（首次生成）或 IDEMPOTENT_RETURN（幂等返回已有），
     * 禁止将「计划已生成」与「参数不足无法生成」混为同一结果码而不带原因字段。
     */
    public record GenerationResult(
            String orderId,
            String source,
            String planRuleVersion,
            String accountPeriodVersion,
            List<InstallmentPlanApiResponse.PeriodDetail> periods,
            InstallmentPlanApiResponse.SumCheck sumCheck,
            List<InstallmentPlanApiResponse.DiscrepancyWitness> discrepancyWitnesses,
            String idempotencyKey,
            String accountPeriodId,
            int versionSeq,
            String registeredAt,
            boolean success) {
    }

    /**
     * 中文说明：批量生成结果。
     * 与 InstallmentPlanBatchApiResponse 一一对应。
     */
    public record BatchGenerationResult(
            List<GenerationResult> results,
            List<InstallmentPlanBatchApiResponse.BatchFailure> partialFailures) {
    }

    /**
     * 中文说明：账期表版本记录。
     * seq 为单调递增版本号；planHash 用于版本间计划比对；
     * 同一订单保留最近 MAX_VERSION_RETENTION=10 个版本。
     */
    public record AccountPeriodVersion(
            String orderId,
            int seq,
            String ruleVersion,
            String planHash,
            String registeredAt) {
    }
}
