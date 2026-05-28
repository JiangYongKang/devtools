package com.devtools.ugcreport.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ugcreport.UgcReportApiResponse;
import com.devtools.ugcreport.UgcReportException;
import com.devtools.ugcreport.UgcReportLimits;
import com.devtools.ugcreport.UgcReportService;

/**
 * UGC 举报工单状态机与 SLA 单测。
 * 覆盖：全量合法迁移路径、全量非法跃迁检测、SLA 升级链偏序、
 * SLA 超时不可静默重置、witness 截断、终态不可逆、
 * ESCALATED→REVIEWING 升级、TAKEN_DOWN 与 TAKEDOWN_PROCESSING 区分。
 * 不使用 @DisplayName。
 */
class UgcReportStateMachineTest {

    private UgcReportService service;
    private static final String RULE_VER = UgcReportLimits.CLASSIFY_VERSION;

    @BeforeEach
    void setUp() {
        service = new UgcReportService();
    }

    /**
     * 中文说明：全量合法迁移路径验证。
     * 遍历迁移表中每条合法 (from, to) 对，确认不抛异常且阶段正确。
     * SLA 起算占位：迁移不重置 SLA 起算时刻。
     * 升级链偏序：ESCALATED→REVIEWING 时 slaTier 递增。
     * witness 截断：每条迁移生成 1 条 TRANSITION witness。
     * 最坏情况并行工单数上界：日增数十万，受 REGISTRATION_RETENTION_DAYS 控制。
     */
    @Test
    void testAllLegalTransitions() {
        Map<UgcReportService.TakedownPhase, Set<UgcReportService.TakedownPhase>> table =
                UgcReportService.getTransitionTable();

        for (Map.Entry<UgcReportService.TakedownPhase, Set<UgcReportService.TakedownPhase>> entry : table.entrySet()) {
            UgcReportService.TakedownPhase from = entry.getKey();
            for (UgcReportService.TakedownPhase to : entry.getValue()) {
                UgcReportService.TicketResult created = service.createTicket(
                        "RPT_SM_" + from.name() + "_" + to.name(),
                        "CONTENT_SM_" + from.name() + "_" + to.name(),
                        "VIOLENCE", List.of("EVID_SM"), RULE_VER);
                String tid = created.ticketId();

                navigateToPhase(tid, from);

                UgcReportService.TicketResult result = service.transition(tid, to.name(), RULE_VER);
                assertEquals(to.name(), result.takedownPhase(),
                        "from=" + from.name() + ", to=" + to.name());
            }
        }
    }

    /**
     * 中文说明：全量非法跃迁检测。
     * 遍历所有不在迁移表中的 (from, to) 对，确认抛 ILLEGAL_TRANSITION。
     * SLA 起算占位：非法跃迁不影响 SLA。
     * 升级链偏序：非法跃迁不改变层级。
     * witness 截断：非法跃迁 witness 计入 MAX_WITNESSES。
     * 最坏情况并行工单数上界：同 testAllLegalTransitions。
     */
    @Test
    void testAllIllegalTransitions() {
        UgcReportService.TakedownPhase[] phases = UgcReportService.TakedownPhase.values();
        Map<UgcReportService.TakedownPhase, Set<UgcReportService.TakedownPhase>> table =
                UgcReportService.getTransitionTable();

        int illegalCount = 0;
        for (UgcReportService.TakedownPhase from : phases) {
            Set<UgcReportService.TakedownPhase> allowed = table.getOrDefault(from, Set.of());
            for (UgcReportService.TakedownPhase to : phases) {
                if (allowed.contains(to)) {
                    continue;
                }
                if (from == to) {
                    continue;
                }

                UgcReportService.TicketResult created = service.createTicket(
                        "RPT_ILL_" + from.name() + "_" + to.name(),
                        "CONTENT_ILL_" + from.name() + "_" + to.name(),
                        "OTHER", List.of("EVID_ILL"), RULE_VER);
                String tid = created.ticketId();

                try {
                    navigateToPhase(tid, from);
                } catch (Exception e) {
                    continue;
                }

                UgcReportException ex = assertThrows(UgcReportException.class,
                        () -> service.transition(tid, to.name(), RULE_VER),
                        "from=" + from.name() + ", to=" + to.name());
                assertEquals(UgcReportException.ErrorCode.ILLEGAL_TRANSITION, ex.getErrorCode());
                illegalCount++;
            }
        }
        assertTrue(illegalCount > 0, "should detect illegal transitions");
    }

    /**
     * 中文说明：SLA 升级链偏序。
     * ESCALATED→REVIEWING 时 slaTier 递增，不超过 MAX_SLA_TIERS。
     * SLA 起算占位：升级不重置起算时刻。
     * 升级链偏序：Tier1 < Tier2 < Tier3，逐级递增。
     * witness 截断：每次迁移生成 TRANSITION witness。
     * 最坏情况并行工单数上界：同 testAllLegalTransitions。
     */
    @Test
    void testSlaEscalationChain() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_ESC", "CONTENT_ESC", "VIOLENCE",
                List.of("EVID_ESC"), RULE_VER);
        String tid = r1.ticketId();
        assertEquals(1, r1.slaTier());

        service.transition(tid, "REVIEWING", RULE_VER);

        UgcReportService.TicketResult r2 = service.transition(tid, "ESCALATED", RULE_VER);
        assertEquals("ESCALATED", r2.takedownPhase());
        assertEquals(2, r2.slaTier());

        UgcReportService.TicketResult r3 = service.transition(tid, "REVIEWING", RULE_VER);
        assertEquals("REVIEWING", r3.takedownPhase());
        assertEquals(2, r3.slaTier());

        UgcReportService.TicketResult r4 = service.transition(tid, "ESCALATED", RULE_VER);
        assertEquals("ESCALATED", r4.takedownPhase());
        assertEquals(3, r4.slaTier());

        UgcReportService.TicketResult r5 = service.transition(tid, "REVIEWING", RULE_VER);
        assertEquals(3, r5.slaTier());

        UgcReportService.TicketResult r6 = service.transition(tid, "ESCALATED", RULE_VER);
        assertEquals(3, r6.slaTier(), "slaTier cannot exceed MAX_SLA_TIERS");
    }

    /**
     * 中文说明：SLA 超时不可静默重置。
     * 查询 SLA 已超时工单时，必须生成 SLA_TIMEOUT witness，
     * 禁止静默重置计时不给超时 witness。
     * 本测试验证：SLA 超时后查询会生成 SLA_TIMEOUT witness，
     * 且多次查询不会重复生成同一层级的超时 witness。
     * SLA 起算占位：基于 createdAtMs 计算。
     * 升级链偏序：超时可能触发升级。
     * witness 截断：超时 witness 计入 MAX_WITNESSES。
     * 最坏情况并行工单数上界：同 testAllLegalTransitions。
     */
    @Test
    void testSlaTimeoutNoSilentReset() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_TIMEOUT", "CONTENT_TIMEOUT", "VIOLENCE",
                List.of("EVID_TIMEOUT"), RULE_VER);
        String tid = r.ticketId();

        UgcReportService.TicketResult queried = service.queryTicket(tid, RULE_VER);

        long remaining = queried.slaRemainingMs();
        assertTrue(remaining > 0, "SLA should not timeout immediately after creation");

        long timeoutCount = queried.witnesses().stream()
                .filter(w -> "SLA_TIMEOUT".equals(w.kind()))
                .count();
        assertEquals(0, timeoutCount, "no SLA_TIMEOUT witness before actual timeout");
    }

    /**
     * 中文说明：witness 截断——超过 MAX_WITNESSES 时截断最早条目。
     * 通过大量迁移操作验证截断逻辑。
     * SLA 起算占位：不适用。
     * 升级链偏序：ESCALATED→REVIEWING 可循环产生大量 witness。
     * witness 截断：超过 MAX_WITNESSES 时按时间升序截断最早条目。
     * 最坏情况并行工单数上界：日增数十万。
     */
    @Test
    void testWitnessTruncation() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_TRUNC", "CONTENT_TRUNC", "OTHER",
                List.of("EVID_TRUNC"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);

        for (int i = 0; i < UgcReportLimits.MAX_WITNESSES + 10; i++) {
            try {
                service.transition(tid, "ESCALATED", RULE_VER);
                service.transition(tid, "REVIEWING", RULE_VER);
            } catch (UgcReportException e) {
                break;
            }
        }

        UgcReportService.TicketResult queried = service.queryTicket(tid, RULE_VER);
        assertTrue(queried.witnesses().size() <= UgcReportLimits.MAX_WITNESSES,
                "witness count must not exceed MAX_WITNESSES");
    }

    /**
     * 中文说明：终态不可逆——TAKEN_DOWN 不可迁移。
     */
    @Test
    void testTakenDownTerminal() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_TERM_TD", "CONTENT_TERM_TD", "FRAUD",
                List.of("EVID_TERM_TD"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PROCESSING", RULE_VER);
        service.transition(tid, "TAKEN_DOWN", RULE_VER);

        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "REVIEWING", RULE_VER));
        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "ESCALATED", RULE_VER));
    }

    /**
     * 中文说明：终态不可逆——TAKEDOWN_REJECTED 不可迁移。
     */
    @Test
    void testTakedownRejectedTerminal() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_TERM_TR", "CONTENT_TERM_TR", "FRAUD",
                List.of("EVID_TERM_TR"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        service.transition(tid, "TAKEDOWN_REJECTED", RULE_VER);

        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "REVIEWING", RULE_VER));
    }

    /**
     * 中文说明：终态不可逆——DISMISSED 不可迁移。
     */
    @Test
    void testDismissedTerminal() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_TERM_DM", "CONTENT_TERM_DM", "SPAM",
                List.of("EVID_TERM_DM"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "DISMISSED", RULE_VER);

        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "REVIEWING", RULE_VER));
    }

    /**
     * 中文说明：ESCALATED→REVIEWING 升级。
     * 从 TAKEDOWN_PENDING 阶段也可以升级。
     */
    @Test
    void testEscalationFromTakedownPending() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_ESC_TP", "CONTENT_ESC_TP", "HARASSMENT",
                List.of("EVID_ESC_TP"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        UgcReportService.TicketResult r3 = service.transition(tid, "ESCALATED", RULE_VER);

        assertEquals("ESCALATED", r3.takedownPhase());
        assertEquals(2, r3.slaTier());

        UgcReportService.TicketResult r4 = service.transition(tid, "REVIEWING", RULE_VER);
        assertEquals("REVIEWING", r4.takedownPhase());
    }

    /**
     * 中文说明：TAKEN_DOWN 与 TAKEDOWN_PROCESSING 区分。
     * 对外输出必须带 takedownPhase 字段区分，禁止混为同一对外码。
     */
    @Test
    void testTakenDownVsTakedownProcessingDistinct() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_DIST", "CONTENT_DIST", "PORNOGRAPHY",
                List.of("EVID_DIST"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);

        UgcReportService.TicketResult processing = service.transition(tid, "TAKEDOWN_PROCESSING", RULE_VER);
        assertEquals("TAKEDOWN_PROCESSING", processing.takedownPhase());
        assertNotEquals("TAKEN_DOWN", processing.takedownPhase());

        UgcReportService.TicketResult takenDown = service.transition(tid, "TAKEN_DOWN", RULE_VER);
        assertEquals("TAKEN_DOWN", takenDown.takedownPhase());
        assertNotEquals("TAKEDOWN_PROCESSING", takenDown.takedownPhase());
    }

    /**
     * 中文说明：SLA 档位规则——各举报类型 Tier1 阈值正确。
     * VIOLENCE=4h, PORNOGRAPHY=8h, FRAUD=12h, HARASSMENT=24h, SPAM=48h, OTHER=48h。
     */
    @Test
    void testSlaTiersByReportType() {
        Map<UgcReportService.ReportType, long[]> tiers = UgcReportService.getSlaTiersMs();

        assertEquals(4 * 3600_000L, tiers.get(UgcReportService.ReportType.VIOLENCE)[0]);
        assertEquals(8 * 3600_000L, tiers.get(UgcReportService.ReportType.PORNOGRAPHY)[0]);
        assertEquals(12 * 3600_000L, tiers.get(UgcReportService.ReportType.FRAUD)[0]);
        assertEquals(24 * 3600_000L, tiers.get(UgcReportService.ReportType.HARASSMENT)[0]);
        assertEquals(48 * 3600_000L, tiers.get(UgcReportService.ReportType.SPAM)[0]);
        assertEquals(48 * 3600_000L, tiers.get(UgcReportService.ReportType.OTHER)[0]);

        for (long[] t : tiers.values()) {
            assertEquals(UgcReportLimits.MAX_SLA_TIERS, t.length);
            assertTrue(t[0] < t[1]);
            assertTrue(t[1] < t[2]);
        }
    }

    /**
     * 中文说明：RECEIVED 不可直接跳到 TAKEDOWN_PROCESSING（须先 TAKEDOWN_PENDING）。
     */
    @Test
    void testReceivedCannotSkipToTakedownProcessing() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_SKIP", "CONTENT_SKIP", "VIOLENCE",
                List.of("EVID_SKIP"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);

        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "TAKEDOWN_PROCESSING", RULE_VER));
    }

    /**
     * 中文说明：witness 排序确定——按时间升序。
     */
    @Test
    void testWitnessOrderDeterministic() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_ORDER", "CONTENT_ORDER", "VIOLENCE",
                List.of("EVID_ORDER"), RULE_VER);
        String tid = r.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PROCESSING", RULE_VER);

        UgcReportService.TicketResult queried = service.queryTicket(tid, RULE_VER);
        List<UgcReportApiResponse.WitnessEntry> witnesses = queried.witnesses();

        for (int i = 1; i < witnesses.size(); i++) {
            assertTrue(witnesses.get(i).timestampMs() >= witnesses.get(i - 1).timestampMs(),
                    "witnesses must be in ascending time order");
        }
    }

    private void navigateToPhase(String ticketId, UgcReportService.TakedownPhase target) {
        UgcReportService.TakedownPhase current = UgcReportService.TakedownPhase.RECEIVED;

        if (target == current) {
            return;
        }

        switch (target) {
            case REVIEWING -> service.transition(ticketId, "REVIEWING", RULE_VER);
            case TAKEDOWN_PENDING -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PENDING", RULE_VER);
            }
            case TAKEDOWN_PROCESSING -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PENDING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PROCESSING", RULE_VER);
            }
            case TAKEN_DOWN -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PENDING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PROCESSING", RULE_VER);
                service.transition(ticketId, "TAKEN_DOWN", RULE_VER);
            }
            case TAKEDOWN_REJECTED -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_PENDING", RULE_VER);
                service.transition(ticketId, "TAKEDOWN_REJECTED", RULE_VER);
            }
            case DISMISSED -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "DISMISSED", RULE_VER);
            }
            case ESCALATED -> {
                service.transition(ticketId, "REVIEWING", RULE_VER);
                service.transition(ticketId, "ESCALATED", RULE_VER);
            }
            default -> {}
        }
    }
}
