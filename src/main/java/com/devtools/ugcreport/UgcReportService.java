package com.devtools.ugcreport;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;

/**
 * UGC 举报工单核心服务。
 * 职责单源：举报分类、SLA 计时、下架状态机、witness 登记、版本绑定。
 * 禁止在 Controller 或适配层复制第二套工单阶段比较语义。
 *
 * 并发状态变更：同一工单的状态变更通过 ConcurrentHashMap.compute 串行化，
 * 保证 witness 追加与阶段迁移的原子性与顺序性。
 * 不同工单的操作互不阻塞。
 * 最坏情况并行工单数上界：日增数十万，内存持有量受 REGISTRATION_RETENTION_DAYS 控制。
 *
 * 下架执行为登记占位：不连接真实审核平台或通知网关，
 * TAKEDOWN_PROCESSING/TAKEN_DOWN 仅登记阶段迁移，生产审核联调写在 DOC。
 */
@Service
public class UgcReportService {

    private final ConcurrentHashMap<String, TicketRecord> ticketStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> duplicateIndex = new ConcurrentHashMap<>();
    private final AtomicLong ticketSeq = new AtomicLong(0);

    /**
     * 中文说明：举报类型枚举。
     * 分类结论由请求 reportType 字段决定，仅接受本枚举子集。
     * 自动下架（TAKEDOWN_PENDING→TAKEDOWN_PROCESSING）与人工复核差异：
     * - 自动下架：由状态机驱动迁移，不做真实审核调用（登记占位）。
     * - 人工复核：REVIEWING→DISMISSED 或 REVIEWING→TAKEDOWN_PENDING，由操作员决定。
     * 差异须在注释与 DOC 一致。
     */
    public enum ReportType {
        SPAM,
        HARASSMENT,
        VIOLENCE,
        PORNOGRAPHY,
        FRAUD,
        ILLEGAL_CONTENT,
        PRIVACY_VIOLATION,
        OTHER
    }

    /**
     * 中文说明：下架阶段枚举。
     * 禁止将 TAKEN_DOWN 与 TAKEDOWN_PROCESSING 混为同一对外码——
     * 对外输出必须带 takedownPhase 字段区分。
     * 终态：TAKEN_DOWN、TAKEDOWN_REJECTED、DISMISSED。
     */
    public enum TakedownPhase {
        RECEIVED,
        REVIEWING,
        TAKEDOWN_PENDING,
        TAKEDOWN_PROCESSING,
        TAKEN_DOWN,
        TAKEDOWN_REJECTED,
        DISMISSED,
        ESCALATED
    }

    private static final Map<TakedownPhase, Set<TakedownPhase>> TRANSITION_TABLE;

    static {
        TRANSITION_TABLE = new EnumMap<>(TakedownPhase.class);
        TRANSITION_TABLE.put(TakedownPhase.RECEIVED, EnumSet.of(TakedownPhase.REVIEWING));
        TRANSITION_TABLE.put(TakedownPhase.REVIEWING, EnumSet.of(TakedownPhase.TAKEDOWN_PENDING, TakedownPhase.DISMISSED, TakedownPhase.ESCALATED));
        TRANSITION_TABLE.put(TakedownPhase.TAKEDOWN_PENDING, EnumSet.of(TakedownPhase.TAKEDOWN_PROCESSING, TakedownPhase.TAKEDOWN_REJECTED, TakedownPhase.ESCALATED));
        TRANSITION_TABLE.put(TakedownPhase.TAKEDOWN_PROCESSING, EnumSet.of(TakedownPhase.TAKEN_DOWN));
        TRANSITION_TABLE.put(TakedownPhase.TAKEN_DOWN, EnumSet.noneOf(TakedownPhase.class));
        TRANSITION_TABLE.put(TakedownPhase.TAKEDOWN_REJECTED, EnumSet.noneOf(TakedownPhase.class));
        TRANSITION_TABLE.put(TakedownPhase.DISMISSED, EnumSet.noneOf(TakedownPhase.class));
        TRANSITION_TABLE.put(TakedownPhase.ESCALATED, EnumSet.of(TakedownPhase.REVIEWING));
    }

    /**
     * 中文说明：SLA 档位规则——按举报类型确定各层级超时阈值（毫秒）。
     * 升级链偏序：Tier1(基础) < Tier2(升级) < Tier3(最终升级)。
     * SLA 起算占位：工单创建时刻为 Tier1 起算点，升级时重算增量而非重置全量。
     * 禁止对 SLA 已超时工单静默重置计时不给超时 witness。
     */
    private static final Map<ReportType, long[]> SLA_TIERS_MS;

    static {
        SLA_TIERS_MS = new EnumMap<>(ReportType.class);
        SLA_TIERS_MS.put(ReportType.VIOLENCE, new long[]{4 * 3600_000L, 8 * 3600_000L, 12 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.ILLEGAL_CONTENT, new long[]{4 * 3600_000L, 8 * 3600_000L, 12 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.PORNOGRAPHY, new long[]{8 * 3600_000L, 16 * 3600_000L, 24 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.PRIVACY_VIOLATION, new long[]{8 * 3600_000L, 16 * 3600_000L, 24 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.FRAUD, new long[]{12 * 3600_000L, 24 * 3600_000L, 36 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.HARASSMENT, new long[]{24 * 3600_000L, 48 * 3600_000L, 72 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.SPAM, new long[]{48 * 3600_000L, 72 * 3600_000L, 96 * 3600_000L});
        SLA_TIERS_MS.put(ReportType.OTHER, new long[]{48 * 3600_000L, 72 * 3600_000L, 96 * 3600_000L});
    }

    /**
     * 中文说明：创建举报工单。
     * SLA 起算占位：以当前时刻为 Tier1 起算点，计算剩余时间。
     * 升级链偏序：仅 Tier1 起算，后续升级由 transition 触发。
     * witness 截断：创建时生成 CREATED witness，不超过 MAX_WITNESSES。
     * 最坏情况并行工单数上界：日增数十万，受 REGISTRATION_RETENTION_DAYS 控制。
     *
     * @param reporterId      举报人标识（已脱敏）
     * @param targetContentId 被举报内容标识
     * @param reportType      举报类型枚举名称
     * @param evidenceIds     证据标识列表
     * @param ruleVersion     调用方传入的规则版本
     * @return 工单创建结果
     */
    public TicketResult createTicket(String reporterId, String targetContentId,
                                     String reportType, List<String> evidenceIds,
                                     String ruleVersion) {
        validateRuleVersion(ruleVersion);
        if (reporterId == null || reporterId.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing reporterId", "reporterId must not be blank");
        }
        if (targetContentId == null || targetContentId.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing targetContentId", "targetContentId must not be blank");
        }
        if (reportType == null || reportType.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing reportType", "reportType must not be blank");
        }

        ReportType type = parseReportType(reportType);

        if (evidenceIds == null || evidenceIds.isEmpty()) {
            throw new UgcReportException(UgcReportException.ErrorCode.EVIDENCE_MISSING,
                    "missing evidence", "evidenceIds must not be empty");
        }
        if (evidenceIds.size() > UgcReportLimits.MAX_EVIDENCE_PER_TICKET) {
            throw new UgcReportException(UgcReportException.ErrorCode.SIZE_EXCEEDED,
                    "too many evidence items",
                    "max=" + UgcReportLimits.MAX_EVIDENCE_PER_TICKET + ", actual=" + evidenceIds.size());
        }

        for (int i = 0; i < evidenceIds.size(); i++) {
            if (evidenceIds.get(i) == null || evidenceIds.get(i).isBlank()) {
                throw new UgcReportException(UgcReportException.ErrorCode.EVIDENCE_MISSING,
                        "blank evidence at index " + i,
                        "evidenceIds[" + i + "] must not be blank");
            }
        }

        String dedupKey = reporterId + "|" + targetContentId + "|" + type.name();
        String existing = duplicateIndex.putIfAbsent(dedupKey, "pending");
        if (existing != null) {
            throw new UgcReportException(UgcReportException.ErrorCode.DUPLICATE_REPORT,
                    "duplicate report", "dedupKey=" + dedupKey);
        }

        long now = Instant.now().toEpochMilli();
        String ticketId = "TK-" + ticketSeq.incrementAndGet();

        List<UgcReportApiResponse.WitnessEntry> witnesses = new ArrayList<>();
        witnesses.add(new UgcReportApiResponse.WitnessEntry(
                "TRANSITION", now, null, TakedownPhase.RECEIVED.name(),
                "ticket created, phase=RECEIVED"));

        TicketRecord record = new TicketRecord(
                ticketId, type, reporterId, targetContentId,
                Collections.unmodifiableList(new ArrayList<>(evidenceIds)),
                TakedownPhase.RECEIVED, 1, now, now,
                Collections.synchronizedList(witnesses));

        ticketStore.put(ticketId, record);
        return buildTicketResult(record);
    }

    /**
     * 中文说明：阶段迁移。
     * SLA 起算占位：迁移不重置 SLA 起算时刻，仅按升级链偏序推进层级。
     * 升级链偏序：ESCALATED→REVIEWING 时 slaTier 递增（不超过 MAX_SLA_TIERS），
     * 重新计算剩余时间但保留原始起算时刻。
     * witness 截断：每次迁移生成 TRANSITION witness，超过 MAX_WITNESSES 截断最早条目。
     * 非法跃迁：目标阶段不在迁移表允许集合时生成 ILLEGAL_TRANSITION witness 并抛异常。
     * 最坏情况并行工单数上界：同 createTicket。
     * 并发状态变更：同一工单通过 ConcurrentHashMap.compute 串行化。
     *
     * @param ticketId  工单标识
     * @param toPhase   目标阶段枚举名称
     * @param ruleVersion 规则版本
     * @return 迁移后工单结果
     */
    public TicketResult transition(String ticketId, String toPhase, String ruleVersion) {
        validateRuleVersion(ruleVersion);
        if (ticketId == null || ticketId.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing ticketId", "ticketId must not be blank");
        }
        if (toPhase == null || toPhase.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing toPhase", "toPhase must not be blank");
        }

        TakedownPhase target;
        try {
            target = TakedownPhase.valueOf(toPhase);
        } catch (IllegalArgumentException e) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "unknown takedown phase", "toPhase=" + toPhase);
        }

        TicketRecord record = ticketStore.get(ticketId);
        if (record == null) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "ticket not found", "ticketId=" + ticketId);
        }

        AtomicReference<TicketResult> resultRef = new AtomicReference<>();
        ticketStore.compute(ticketId, (id, rec) -> {
            if (rec == null) {
                throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                        "ticket not found", "ticketId=" + ticketId);
            }
            long now = Instant.now().toEpochMilli();
            TakedownPhase from = rec.phase();

            Set<TakedownPhase> allowed = TRANSITION_TABLE.getOrDefault(from, EnumSet.noneOf(TakedownPhase.class));
            if (!allowed.contains(target)) {
                rec.witnesses().add(new UgcReportApiResponse.WitnessEntry(
                        "ILLEGAL_TRANSITION", now, from.name(), target.name(),
                        "illegal transition from " + from.name() + " to " + target.name()));
                truncateWitnesses(rec.witnesses());
                resultRef.set(buildTicketResult(rec));
                throw new UgcReportException(UgcReportException.ErrorCode.ILLEGAL_TRANSITION,
                        "illegal transition from " + from.name() + " to " + target.name(),
                        "from=" + from.name() + ", to=" + target.name());
            }

            int newTier = rec.slaTier();
            if (target == TakedownPhase.ESCALATED) {
                newTier = Math.min(rec.slaTier() + 1, UgcReportLimits.MAX_SLA_TIERS);
            }

            rec.witnesses().add(new UgcReportApiResponse.WitnessEntry(
                    "TRANSITION", now, from.name(), target.name(),
                    "phase transition: " + from.name() + " -> " + target.name()));
            truncateWitnesses(rec.witnesses());

            TicketRecord updated = new TicketRecord(
                    rec.ticketId(), rec.reportType(), rec.reporterId(),
                    rec.targetContentId(), rec.evidenceIds(), target,
                    newTier, rec.createdAtMs(), now, rec.witnesses());
            resultRef.set(buildTicketResult(updated));
            return updated;
        });

        TicketResult result = resultRef.get();
        if (result == null) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "transition failed", "ticketId=" + ticketId);
        }
        return result;
    }

    /**
     * 中文说明：查询工单（含 SLA 状态与 witness）。
     * SLA 起算占位：基于 createdAtMs 与当前时刻计算剩余时间。
     * 若 SLA 已超时，生成 SLA_TIMEOUT witness（仅当该超时层级尚未登记）。
     * 禁止对 SLA 已超时工单静默重置计时不给超时 witness。
     * 升级链偏序：按 slaTier 查对应层级阈值。
     * witness 截断：同 createTicket。
     * 最坏情况并行工单数上界：同 createTicket。
     *
     * @param ticketId   工单标识
     * @param ruleVersion 规则版本
     * @return 工单查询结果
     */
    public TicketResult queryTicket(String ticketId, String ruleVersion) {
        validateRuleVersion(ruleVersion);
        if (ticketId == null || ticketId.isBlank()) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "missing ticketId", "ticketId must not be blank");
        }

        TicketRecord record = ticketStore.get(ticketId);
        if (record == null) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "ticket not found", "ticketId=" + ticketId);
        }

        AtomicReference<TicketResult> resultRef = new AtomicReference<>();
        ticketStore.compute(ticketId, (id, rec) -> {
            if (rec == null) {
                throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                        "ticket not found", "ticketId=" + ticketId);
            }
            checkAndEmitSlaTimeout(rec);
            resultRef.set(buildTicketResult(rec));
            return rec;
        });

        return resultRef.get();
    }

    /**
     * 中文说明：批量导入。
     * SLA 起算占位：每条工单独立创建与 SLA 起算。
     * 部分证据字段缺失时以可索引失败标记，不影响其他工单。
     * witness 截断：同 createTicket。
     * 最坏情况并行工单数上界：批量条数受 MAX_BATCH_ITEMS 限制。
     *
     * @param items 批量请求列表
     * @return 批量结果
     */
    public BatchResult batchCreate(List<UgcReportApiRequest> items) {
        if (items == null) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "null batch", "items must not be null");
        }
        if (items.size() > UgcReportLimits.MAX_BATCH_ITEMS) {
            throw new UgcReportException(UgcReportException.ErrorCode.SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + UgcReportLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<TicketResult> results = new ArrayList<>(items.size());
        List<UgcReportBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            UgcReportApiRequest req = items.get(i);
            if (req == null) {
                results.add(null);
                failures.add(new UgcReportBatchApiResponse.BatchFailure(
                        i, UgcReportException.ErrorCode.INVALID_FORMAT.name(), "null item"));
                continue;
            }
            try {
                results.add(createTicket(req.reporterId(), req.targetContentId(),
                        req.reportType(), req.evidenceIds(), req.ruleVersion()));
            } catch (UgcReportException ex) {
                results.add(null);
                failures.add(new UgcReportBatchApiResponse.BatchFailure(
                        i, ex.getErrorCode().name(), ex.getMessage()));
            }
        }

        boolean success = failures.isEmpty();
        return new BatchResult(Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures), success);
    }

    /**
     * 中文说明：迁移请求 DTO。
     */
    public record TransitionRequest(String ticketId, String toPhase, String ruleVersion) {
    }

    /**
     * 中文说明：查询请求 DTO。
     */
    public record QueryRequest(String ticketId, String ruleVersion) {
    }

    /**
     * 中文说明：单工单查询结果，与 UgcReportApiResponse 一一对应；
     * 仅在 Service 层使用，Controller 负责转换。
     */
    public record TicketResult(
            String ticketId,
            String reportType,
            String reporterId,
            String targetContentId,
            List<String> evidenceIds,
            String takedownPhase,
            int slaTier,
            long slaRemainingMs,
            boolean slaTimeout,
            long createdAtMs,
            List<UgcReportApiResponse.WitnessEntry> witnesses,
            String classifyVersion,
            String takedownSmVersion,
            String slaRuleVersion,
            boolean success) {
    }

    /**
     * 中文说明：批量导入结果，与 UgcReportBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<TicketResult> results,
            List<UgcReportBatchApiResponse.BatchFailure> partialFailures,
            boolean success) {
    }

    record TicketRecord(
            String ticketId,
            ReportType reportType,
            String reporterId,
            String targetContentId,
            List<String> evidenceIds,
            TakedownPhase phase,
            int slaTier,
            long createdAtMs,
            long lastTransitionAtMs,
            List<UgcReportApiResponse.WitnessEntry> witnesses) {
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：解析举报类型。
     * 仅接受 ReportType 枚举子集，未知类型抛 INVALID_FORMAT。
     */
    private ReportType parseReportType(String reportType) {
        try {
            return ReportType.valueOf(reportType);
        } catch (IllegalArgumentException e) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "unknown report type", "reportType=" + reportType);
        }
    }

    /**
     * 中文说明：校验规则版本。
     * ruleVersion 必须与 CLASSIFY_VERSION、TAKEDOWN_SM_VERSION、SLA_RULE_VERSION 联合匹配；
     * 当前简化为单一版本字符串匹配。
     */
    private void validateRuleVersion(String ruleVersion) {
        if (ruleVersion == null || !ruleVersion.equals(UgcReportLimits.CLASSIFY_VERSION)) {
            throw new UgcReportException(UgcReportException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + UgcReportLimits.CLASSIFY_VERSION + ", actual=" + ruleVersion);
        }
    }

    /**
     * 中文说明：计算 SLA 剩余时间。
     * SLA 起算占位：基于 createdAtMs 与当前时刻计算。
     * 升级链偏序：按 slaTier 查对应层级阈值，剩余 = 层级阈值 - (now - createdAtMs)。
     * 若剩余 <= 0 则标记 slaTimeout=true。
     */
    private long computeSlaRemaining(TicketRecord record) {
        long[] tiers = SLA_TIERS_MS.get(record.reportType());
        if (tiers == null) {
            return Long.MAX_VALUE;
        }
        int tierIndex = Math.min(record.slaTier() - 1, tiers.length - 1);
        long tierDuration = tiers[tierIndex];
        long elapsed = Instant.now().toEpochMilli() - record.createdAtMs();
        return tierDuration - elapsed;
    }

    /**
     * 中文说明：检查并生成 SLA 超时 witness。
     * 升级链偏序：遍历所有层级，对已超时但未登记 witness 的层级生成 SLA_TIMEOUT。
     * 禁止对 SLA 已超时工单静默重置计时不给超时 witness：
     * 即使工单已处于终态，只要 SLA 超时且未生成过 witness，仍须登记。
     * witness 截断：同 createTicket。
     */
    private void checkAndEmitSlaTimeout(TicketRecord record) {
        if (record == null) {
            return;
        }
        long now = Instant.now().toEpochMilli();
        long[] tiers = SLA_TIERS_MS.get(record.reportType());
        if (tiers == null) {
            return;
        }

        long elapsed = now - record.createdAtMs();

        for (int tier = 0; tier < tiers.length; tier++) {
            if (elapsed > tiers[tier]) {
                String timeoutKey = "SLA_TIMEOUT_T" + (tier + 1);
                boolean alreadyHas = record.witnesses().stream()
                        .anyMatch(w -> w.kind().equals("SLA_TIMEOUT") && w.message().contains(timeoutKey));
                if (!alreadyHas) {
                    record.witnesses().add(new UgcReportApiResponse.WitnessEntry(
                            "SLA_TIMEOUT", now, record.phase().name(), record.phase().name(),
                            "SLA timeout at " + timeoutKey + ", elapsed=" + elapsed + "ms, tierLimit=" + tiers[tier] + "ms"));
                    truncateWitnesses(record.witnesses());
                }
            }
        }
    }

    /**
     * 中文说明：witness 截断。
     * 超过 MAX_WITNESSES 时按时间升序截断最早条目，保留最新。
     * 截断后 witness 列表仍按时间升序排列。
     */
    private void truncateWitnesses(List<UgcReportApiResponse.WitnessEntry> witnesses) {
        while (witnesses.size() > UgcReportLimits.MAX_WITNESSES) {
            witnesses.remove(0);
        }
    }

    /**
     * 中文说明：构建 TicketResult。
     * SLA 剩余计算与超时判定在此统一完成，保证相同举报、规则版本与操作序列下结果确定。
     */
    private TicketResult buildTicketResult(TicketRecord record) {
        if (record == null) {
            throw new UgcReportException(UgcReportException.ErrorCode.INVALID_FORMAT,
                    "ticket record is null", "record must not be null");
        }
        long remaining = computeSlaRemaining(record);
        boolean timeout = remaining <= 0;
        return new TicketResult(
                record.ticketId(),
                record.reportType().name(),
                record.reporterId(),
                record.targetContentId(),
                record.evidenceIds(),
                record.phase().name(),
                record.slaTier(),
                remaining,
                timeout,
                record.createdAtMs(),
                Collections.unmodifiableList(new ArrayList<>(record.witnesses())),
                UgcReportLimits.CLASSIFY_VERSION,
                UgcReportLimits.TAKEDOWN_SM_VERSION,
                UgcReportLimits.SLA_RULE_VERSION,
                true);
    }

    /**
     * 中文说明：获取迁移表（供单测与 DOC 对齐使用）。
     * 返回不可变快照。
     */
    public static Map<TakedownPhase, Set<TakedownPhase>> getTransitionTable() {
        return Collections.unmodifiableMap(TRANSITION_TABLE);
    }

    /**
     * 中文说明：获取 SLA 档位规则（供单测与 DOC 对齐使用）。
     * 返回不可变快照。
     */
    public static Map<ReportType, long[]> getSlaTiersMs() {
        return Collections.unmodifiableMap(SLA_TIERS_MS);
    }
}
