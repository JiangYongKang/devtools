package com.devtools.amlalert;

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
 * 反洗钱大额交易识别核心服务。
 * 职责单源：阈值识别、币种折算占位、草案登记幂等、重复检测、witness 聚合、版本绑定。
 * 禁止在 Controller 或适配层复制第二套折算比较语义。
 *
 * 并发扫描语义：只读规则快照，不做写操作（幂等键缓存除外），不做持久化；
 * 相同交易、规则版本与扫描批次下标记结论、草案状态与 witness 排序确定。
 */
@Service
public class AmlAlertService {

    private final Map<String, DraftRegistration> draftRegistry = new ConcurrentHashMap<>();

    /**
     * 中文说明：单交易大额识别入口。
     * 币种折算占位：非人民币交易按 CURRENCY_CONVERSION_RATE_PLACEHOLDER 折算为人民币后比较；
     *   生产环境需接入真实汇率数据源。
     * 阈值边界：等于阈值时触发达阈值标记，禁止对已达阈值交易静默不标记而不给漏报 witness。
     * 登记幂等键：transactionId + ruleVersion + scanBatchId，用于重复检测。
     * 最坏情况扫描条数上界：MAX_BATCH_SCAN 笔/批次，单交易字段数受 MAX_FIELDS_PER_TRANSACTION 约束。
     *
     * 并发扫描：只读规则快照，幂等键缓存为 ConcurrentHashMap，线程安全。
     *
     * @param req 交易扫描请求
     * @param throwOnMissingWitness true 时已达阈值但无 witness 抛 MISSING_REPORT_WITNESS
     * @return 识别结果（永不为 null）
     */
    public ScanResult scan(AmlAlertApiRequest req, boolean throwOnMissingWitness) {
        validateRequest(req);

        List<Map.Entry<String, String>> validFields = validateAndTruncateFields(req.transactionFields());
        boolean fieldsTruncated = validFields.size() < (req.transactionFields() != null ? req.transactionFields().size() : 0);

        CurrencyConversionResult conversion = convertCurrency(req.currency(), req.dailyCumulativeAmount());

        boolean thresholdBreached = isThresholdBreached(req.currency(), conversion.convertedAmount());

        String idempotencyKey = computeIdempotencyKey(req.transactionId(), req.ruleVersion(), req.scanBatchId());

        List<AmlAlertApiResponse.FailureWitness> failureWitnesses = new ArrayList<>();
        if (thresholdBreached) {
            failureWitnesses = collectThresholdWitnesses(req, conversion);
            if (failureWitnesses.isEmpty() && throwOnMissingWitness) {
                throw new AmlAlertException(
                        AmlAlertException.ErrorCode.MISSING_REPORT_WITNESS,
                        "threshold breached but no witness generated",
                        "transactionId=" + req.transactionId() + ", amount=" + req.dailyCumulativeAmount());
            }
        }

        List<AmlAlertApiResponse.DuplicateWitness> duplicateWitnesses = checkDuplicate(idempotencyKey, req);
        duplicateWitnesses = truncateDuplicateWitnesses(duplicateWitnesses);

        DraftStatus draftStatus = determineDraftStatus(thresholdBreached, !duplicateWitnesses.isEmpty(), req.markingType());

        registerDraft(idempotencyKey, req, draftStatus);

        return new ScanResult(
                req.transactionId(),
                thresholdBreached,
                conversion.convertedAmount(),
                conversion.targetCurrency(),
                conversion.rate(),
                draftStatus.status(),
                draftStatus.subStatus(),
                req.markingType(),
                idempotencyKey,
                Collections.unmodifiableList(failureWitnesses),
                Collections.unmodifiableList(duplicateWitnesses),
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                AmlAlertLimits.MARKING_ALGORITHM_VERSION,
                req.scanBatchId(),
                Instant.now().toEpochMilli(),
                validFields.size(),
                fieldsTruncated,
                true
        );
    }

    /**
     * 中文说明：批量扫描与登记。
     * 对每个请求独立调用 scan；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读规则快照，幂等键缓存线程安全，结果顺序稳定与输入一致。
     */
    public BatchScanResult scanBatch(List<AmlAlertApiRequest> items) {
        if (items == null) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > AmlAlertLimits.MAX_BATCH_SCAN) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + AmlAlertLimits.MAX_BATCH_SCAN + ", actual=" + items.size());
        }
        List<ScanResult> results = new ArrayList<>(items.size());
        List<AmlAlertBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            AmlAlertApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new AmlAlertBatchApiResponse.BatchFailure(
                        i,
                        AmlAlertException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(scan(r, false));
            } catch (AmlAlertException ex) {
                results.add(null);
                failures.add(new AmlAlertBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchScanResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：请求基础校验。
     * 校验 transactionId 长度、ruleVersion 匹配、必填字段非空。
     * 字段缺失时返回可索引失败，便于合规与稽核对齐。
     */
    private void validateRequest(AmlAlertApiRequest req) {
        if (req == null) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        if (req.transactionId() == null || req.transactionId().isEmpty()) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "missing transactionId",
                    "transactionId must not be empty");
        }
        if (req.transactionId().length() > AmlAlertLimits.MAX_TRANSACTION_ID_LEN) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "transactionId too long",
                    "max=" + AmlAlertLimits.MAX_TRANSACTION_ID_LEN + ", actual=" + req.transactionId().length());
        }
        if (req.ruleVersion() == null || req.ruleVersion().isEmpty()) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "missing ruleVersion",
                    "ruleVersion must not be empty");
        }
        if (!AmlAlertLimits.THRESHOLD_RULE_VERSION.equals(req.ruleVersion())) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + AmlAlertLimits.THRESHOLD_RULE_VERSION + ", actual=" + req.ruleVersion(),
                    Map.of("expectedVersion", AmlAlertLimits.THRESHOLD_RULE_VERSION, "actualVersion", req.ruleVersion()));
        }
        if (req.currency() == null || req.currency().isEmpty()) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "missing currency",
                    "currency must not be empty");
        }
        if (req.currency().length() > AmlAlertLimits.MAX_CURRENCY_LEN) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "currency too long",
                    "max=" + AmlAlertLimits.MAX_CURRENCY_LEN + ", actual=" + req.currency().length());
        }
        if (req.markingType() == null || req.markingType().isEmpty()) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "missing markingType",
                    "markingType must not be empty");
        }
        if (!isValidMarkingType(req.markingType())) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.THRESHOLD_RULE_CONFLICT,
                    "invalid markingType",
                    "markingType=" + req.markingType() + " not in allowed set");
        }
        if (req.transactionAmount() < 0) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "negative amount",
                    "transactionAmount must be >= 0");
        }
        if (req.dailyCumulativeAmount() < 0) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "negative amount",
                    "dailyCumulativeAmount must be >= 0");
        }
    }

    /**
     * 中文说明：标记类型校验。
     * 标记类型子集由 DOC 锁定，禁止扩展。
     * 人工复核与自动标记差异：AUTO_MARK 为自动标记，MANUAL_REVIEW 为待人工复核，二者为不同子状态。
     */
    private boolean isValidMarkingType(String markingType) {
        return getMarkingTypePriority().containsKey(markingType);
    }

    /**
     * 中文说明：交易字段校验与截断。
     * 按字段优先级排序，超过 MAX_FIELDS_PER_TRANSACTION 时截断。
     * 返回有效字段列表，fieldsTruncated 标记是否截断。
     */
    private List<Map.Entry<String, String>> validateAndTruncateFields(Map<String, String> fields) {
        if (fields == null || fields.isEmpty()) {
            return new ArrayList<>();
        }
        List<Map.Entry<String, String>> valid = new ArrayList<>();
        Map<String, Integer> priority = getFieldPriority();
        for (Map.Entry<String, String> e : fields.entrySet()) {
            if (e.getKey() == null || e.getKey().isEmpty()) {
                continue;
            }
            if (e.getValue() == null) {
                continue;
            }
            valid.add(e);
        }
        valid.sort(Comparator.comparingInt((Map.Entry<String, String> e) ->
                priority.getOrDefault(e.getKey(), Integer.MAX_VALUE))
                .thenComparing(Map.Entry::getKey));
        if (valid.size() > AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION) {
            return new ArrayList<>(valid.subList(0, AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION));
        }
        return valid;
    }

    /**
     * 中文说明：币种折算占位。
     * 非人民币交易按固定汇率折算为人民币，用于阈值比较。
     * 生产环境需接入真实汇率数据源，本版本仅作占位。
     */
    private CurrencyConversionResult convertCurrency(String currency, double amount) {
        if ("CNY".equals(currency)) {
            return new CurrencyConversionResult(amount, "CNY", 1.0);
        }
        double converted = amount * AmlAlertLimits.CURRENCY_CONVERSION_RATE_PLACEHOLDER;
        return new CurrencyConversionResult(converted, "CNY", AmlAlertLimits.CURRENCY_CONVERSION_RATE_PLACEHOLDER);
    }

    /**
     * 中文说明：阈值判定。
     * 人民币交易使用 LARGE_TRANSACTION_THRESHOLD_CNY，外币折算后使用 LARGE_TRANSACTION_THRESHOLD_FOREIGN。
     * 等于阈值时触发达阈值标记，禁止静默不标记。
     */
    private boolean isThresholdBreached(String currency, double convertedAmount) {
        if ("CNY".equals(currency)) {
            return convertedAmount >= AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY;
        }
        return convertedAmount >= AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN;
    }

    /**
     * 中文说明：幂等键计算。
     * 由 transactionId + ruleVersion + scanBatchId 组成，用于重复检测。
     * 超过 MAX_IDEMPOTENCY_KEY_LEN 时截断，保证键长度可控。
     */
    private String computeIdempotencyKey(String transactionId, String ruleVersion, String scanBatchId) {
        String key = transactionId + "|" + ruleVersion + "|" + scanBatchId;
        if (key.length() > AmlAlertLimits.MAX_IDEMPOTENCY_KEY_LEN) {
            key = key.substring(0, AmlAlertLimits.MAX_IDEMPOTENCY_KEY_LEN);
        }
        return key;
    }

    /**
     * 中文说明：收集阈值漏报 witness。
     * 已达阈值交易必须生成 witness，禁止静默不标记。
     * 按阈值级别降序 + 时间升序排序。
     */
    private List<AmlAlertApiResponse.FailureWitness> collectThresholdWitnesses(
            AmlAlertApiRequest req, CurrencyConversionResult conversion) {
        List<AmlAlertApiResponse.FailureWitness> witnesses = new ArrayList<>();
        String now = Instant.now().toString();
        double threshold = "CNY".equals(req.currency())
                ? AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY
                : AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN;

        witnesses.add(new AmlAlertApiResponse.FailureWitness(
                "LARGE_TRANSACTION_THRESHOLD_BREACHED",
                "CRITICAL",
                "CNY".equals(req.currency()) ? "THRESHOLD_CNY_DAILY" : "THRESHOLD_FOREIGN_DAILY",
                req.transactionId(),
                "daily cumulative amount exceeds large transaction threshold",
                threshold,
                conversion.convertedAmount(),
                now
        ));

        if (req.transactionAmount() >= threshold) {
            witnesses.add(new AmlAlertApiResponse.FailureWitness(
                    "SINGLE_TRANSACTION_THRESHOLD_BREACHED",
                    "ERROR",
                    "CNY".equals(req.currency()) ? "THRESHOLD_CNY_SINGLE" : "THRESHOLD_FOREIGN_SINGLE",
                    req.transactionId(),
                    "single transaction amount exceeds large transaction threshold",
                    threshold,
                    req.transactionAmount(),
                    now
            ));
        }

        witnesses.sort(Comparator
                .comparing((AmlAlertApiResponse.FailureWitness w) -> severityOrder(w.severity()))
                .thenComparing(AmlAlertApiResponse.FailureWitness::thresholdRule));
        return witnesses;
    }

    private int severityOrder(String severity) {
        return switch (severity) {
            case "CRITICAL" -> 0;
            case "ERROR" -> 1;
            case "WARNING" -> 2;
            default -> 3;
        };
    }

    /**
     * 中文说明：重复检测。
     * 同一幂等键重复登记时返回重复 witness，记录前次草案状态与标记类型。
     * 用于监管报送审计，禁止同一交易同一批次重复标记而无 witness。
     */
    private List<AmlAlertApiResponse.DuplicateWitness> checkDuplicate(String idempotencyKey, AmlAlertApiRequest req) {
        List<AmlAlertApiResponse.DuplicateWitness> witnesses = new ArrayList<>();
        DraftRegistration existing = draftRegistry.get(idempotencyKey);
        if (existing != null) {
            String now = Instant.now().toString();
            witnesses.add(new AmlAlertApiResponse.DuplicateWitness(
                    idempotencyKey,
                    existing.draftStatus(),
                    existing.markingType(),
                    existing.registeredAt(),
                    "duplicate marking detected for same transaction, rule version and scan batch",
                    now
            ));
        }
        return witnesses;
    }

    /**
     * 中文说明：重复 witness 截断。
     * 超过 MAX_DUPLICATE_WITNESSES 时保留前 N 条，按排序规则。
     */
    private List<AmlAlertApiResponse.DuplicateWitness> truncateDuplicateWitnesses(
            List<AmlAlertApiResponse.DuplicateWitness> witnesses) {
        if (witnesses.size() <= AmlAlertLimits.MAX_DUPLICATE_WITNESSES) {
            return witnesses;
        }
        return new ArrayList<>(witnesses.subList(0, AmlAlertLimits.MAX_DUPLICATE_WITNESSES));
    }

    /**
     * 中文说明：草案状态判定。
     * 禁止将「已标记」与「待人工复核」混为同一对外码而不带子状态字段。
     * 状态转移：
     * - 未达阈值 + 不重复 → DRAFT_PENDING / NO_ACTION
     * - 达阈值 + AUTO_MARK + 不重复 → DRAFT_MARKED / AUTO_MARKED
     * - 达阈值 + MANUAL_REVIEW + 不重复 → DRAFT_PENDING / PENDING_REVIEW
     * - 重复 → DRAFT_DUPLICATE / DUPLICATE_REGISTERED
     */
    private DraftStatus determineDraftStatus(boolean thresholdBreached, boolean duplicate, String markingType) {
        if (duplicate) {
            return new DraftStatus("DRAFT_DUPLICATE", "DUPLICATE_REGISTERED");
        }
        if (!thresholdBreached) {
            return new DraftStatus("DRAFT_PENDING", "NO_ACTION");
        }
        if ("AUTO_MARK".equals(markingType)) {
            return new DraftStatus("DRAFT_MARKED", "AUTO_MARKED");
        }
        if ("MANUAL_REVIEW".equals(markingType)) {
            return new DraftStatus("DRAFT_PENDING", "PENDING_REVIEW");
        }
        return new DraftStatus("DRAFT_PENDING", "UNKNOWN_MARKING_TYPE");
    }

    /**
     * 中文说明：草案登记。
     * 将幂等键与草案状态存入内存注册表，用于后续重复检测。
     * 生产环境需替换为持久化存储，本版本为占位实现。
     */
    private void registerDraft(String idempotencyKey, AmlAlertApiRequest req, DraftStatus draftStatus) {
        draftRegistry.putIfAbsent(idempotencyKey, new DraftRegistration(
                idempotencyKey,
                draftStatus.status(),
                req.markingType(),
                Instant.now().toEpochMilli()
        ));
    }

    /**
     * 中文说明：标记类型优先级映射。
     * 优先级越低越重要，用于排序与校验。
     * 与 DOC 中标记类型枚举锁定一致。
     */
    private Map<String, Integer> getMarkingTypePriority() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("AUTO_MARK", 1);
        m.put("MANUAL_REVIEW", 2);
        m.put("SUPPLEMENTARY_REPORT", 3);
        m.put("CORRECTION_REPORT", 4);
        return m;
    }

    /**
     * 中文说明：交易字段优先级映射。
     * 优先级越低越重要，截断时优先保留。
     * 与 DOC 中字段子集锁定一致。
     */
    private Map<String, Integer> getFieldPriority() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("transactionTime", 1);
        m.put("transactionType", 2);
        m.put("debitAccount", 3);
        m.put("creditAccount", 4);
        m.put("oppositePartyName", 5);
        m.put("oppositePartyAccount", 6);
        m.put("transactionPurpose", 7);
        m.put("fundSource", 8);
        m.put("remark", 9);
        return m;
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：币种折算结果。
     * 包含折算后金额、目标币种与折算汇率占位。
     */
    private record CurrencyConversionResult(
            double convertedAmount,
            String targetCurrency,
            double rate
    ) {
    }

    /**
     * 中文说明：草案状态。
     * 包含主状态与子状态，禁止将「已标记」与「待人工复核」混为同一对外码。
     */
    private record DraftStatus(
            String status,
            String subStatus
    ) {
    }

    /**
     * 中文说明：草案登记条目。
     * 用于幂等检测与重复上报 witness 生成。
     */
    private record DraftRegistration(
            String idempotencyKey,
            String draftStatus,
            String markingType,
            long registeredAt
    ) {
    }

    /**
     * 中文说明：单交易扫描结果。
     * 与 AmlAlertApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record ScanResult(
            String transactionId,
            boolean thresholdBreached,
            double convertedAmount,
            String conversionCurrency,
            double conversionRate,
            String draftStatus,
            String draftSubStatus,
            String markingType,
            String idempotencyKey,
            List<AmlAlertApiResponse.FailureWitness> failureWitnesses,
            List<AmlAlertApiResponse.DuplicateWitness> duplicateWitnesses,
            String ruleVersion,
            String algorithmVersion,
            String scanBatchId,
            long scannedAt,
            int fieldCount,
            boolean fieldsTruncated,
            boolean success
    ) {
    }

    /**
     * 中文说明：批量扫描结果。
     * 与 AmlAlertBatchApiResponse 一一对应。
     */
    public record BatchScanResult(
            List<ScanResult> results,
            List<AmlAlertBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
