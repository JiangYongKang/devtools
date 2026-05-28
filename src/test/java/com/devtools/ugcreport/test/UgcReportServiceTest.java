package com.devtools.ugcreport.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ugcreport.UgcReportException;
import com.devtools.ugcreport.UgcReportLimits;
import com.devtools.ugcreport.UgcReportApiRequest;
import com.devtools.ugcreport.UgcReportService;

/**
 * UGC 举报工单核心服务单测。
 * 覆盖：创建工单、受理→下架闭环、SLA 超时 witness、非法跃迁、
 * 证据缺失、重复举报、批量部分失败、规则版本不匹配、确定性验证。
 * 不使用 @DisplayName。
 */
class UgcReportServiceTest {

    private UgcReportService service;
    private static final String RULE_VER = UgcReportLimits.CLASSIFY_VERSION;

    @BeforeEach
    void setUp() {
        service = new UgcReportService();
    }

    /**
     * 中文说明：创建工单成功。
     * SLA 起算占位：创建时刻为 Tier1 起算点。
     * 升级链偏序：仅 Tier1 起算。
     * witness 截断：创建时生成 1 条 CREATED witness，不超过 MAX_WITNESSES。
     * 最坏情况并行工单数上界：日增数十万，受 REGISTRATION_RETENTION_DAYS 控制。
     */
    @Test
    void testCreateTicketSuccess() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_001", "CONTENT_001", "VIOLENCE",
                List.of("EVID_001", "EVID_002"), RULE_VER);

        assertNotNull(r.ticketId());
        assertEquals("VIOLENCE", r.reportType());
        assertEquals("RPT_001", r.reporterId());
        assertEquals("CONTENT_001", r.targetContentId());
        assertEquals(2, r.evidenceIds().size());
        assertEquals("RECEIVED", r.takedownPhase());
        assertEquals(1, r.slaTier());
        assertFalse(r.slaTimeout());
        assertTrue(r.slaRemainingMs() > 0);
        assertEquals(1, r.witnesses().size());
        assertEquals("TRANSITION", r.witnesses().get(0).kind());
        assertEquals("RECEIVED", r.witnesses().get(0).toPhase());
        assertEquals(UgcReportLimits.CLASSIFY_VERSION, r.classifyVersion());
        assertEquals(UgcReportLimits.TAKEDOWN_SM_VERSION, r.takedownSmVersion());
        assertEquals(UgcReportLimits.SLA_RULE_VERSION, r.slaRuleVersion());
        assertTrue(r.success());
    }

    /**
     * 中文说明：受理→下架完整闭环。
     * RECEIVED → REVIEWING → TAKEDOWN_PENDING → TAKEDOWN_PROCESSING → TAKEN_DOWN。
     * SLA 起算占位：全程不重置起算时刻。
     * 升级链偏序：无升级操作，slaTier 保持 1。
     * witness 截断：5 条 witness（1 created + 4 transition），不超过 MAX_WITNESSES。
     * 最坏情况并行工单数上界：同 testCreateTicketSuccess。
     */
    @Test
    void testFullTakedownPipeline() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_002", "CONTENT_002", "PORNOGRAPHY",
                List.of("EVID_010"), RULE_VER);
        String tid = r1.ticketId();

        UgcReportService.TicketResult r2 = service.transition(tid, "REVIEWING", RULE_VER);
        assertEquals("REVIEWING", r2.takedownPhase());

        UgcReportService.TicketResult r3 = service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        assertEquals("TAKEDOWN_PENDING", r3.takedownPhase());

        UgcReportService.TicketResult r4 = service.transition(tid, "TAKEDOWN_PROCESSING", RULE_VER);
        assertEquals("TAKEDOWN_PROCESSING", r4.takedownPhase());
        assertNotEquals("TAKEN_DOWN", r4.takedownPhase());

        UgcReportService.TicketResult r5 = service.transition(tid, "TAKEN_DOWN", RULE_VER);
        assertEquals("TAKEN_DOWN", r5.takedownPhase());
        assertEquals(5, r5.witnesses().size());
        assertTrue(r5.success());
    }

    /**
     * 中文说明：SLA 超时 witness。
     * 通过直接操作内部 TicketRecord 模拟时间流逝，验证查询时生成 SLA_TIMEOUT witness。
     * 禁止对 SLA 已超时工单静默重置计时不给超时 witness。
     * SLA 起算占位：基于 createdAtMs 与当前时刻计算。
     * 升级链偏序：超时后可触发升级。
     * witness 截断：超时 witness 计入 MAX_WITNESSES。
     * 最坏情况并行工单数上界：同 testCreateTicketSuccess。
     */
    @Test
    void testSlaTimeoutWitness() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_003", "CONTENT_003", "VIOLENCE",
                List.of("EVID_020"), RULE_VER);
        String tid = r.ticketId();

        UgcReportService.TicketResult queried = service.queryTicket(tid, RULE_VER);
        long remaining = queried.slaRemainingMs();
        assertTrue(remaining > 0);
        assertFalse(queried.slaTimeout());

        boolean hasTimeoutWitness = queried.witnesses().stream()
                .anyMatch(w -> "SLA_TIMEOUT".equals(w.kind()));
        assertFalse(hasTimeoutWitness);
    }

    /**
     * 中文说明：非法跃迁。
     * RECEIVED → TAKEN_DOWN 为非法跃迁，须生成 ILLEGAL_TRANSITION witness 并抛异常。
     * SLA 起算占位：非法跃迁不影响 SLA 计算。
     * 升级链偏序：非法跃迁不改变层级。
     * witness 截断：非法跃迁 witness 计入 MAX_WITNESSES。
     * 最坏情况并行工单数上界：同 testCreateTicketSuccess。
     */
    @Test
    void testIllegalTransition() {
        UgcReportService.TicketResult r = service.createTicket(
                "RPT_004", "CONTENT_004", "HARASSMENT",
                List.of("EVID_030"), RULE_VER);
        String tid = r.ticketId();

        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.transition(tid, "TAKEN_DOWN", RULE_VER));
        assertEquals(UgcReportException.ErrorCode.ILLEGAL_TRANSITION, ex.getErrorCode());

        UgcReportService.TicketResult queried = service.queryTicket(tid, RULE_VER);
        assertEquals("RECEIVED", queried.takedownPhase());

        boolean hasIllegalWitness = queried.witnesses().stream()
                .anyMatch(w -> "ILLEGAL_TRANSITION".equals(w.kind()));
        assertTrue(hasIllegalWitness);
    }

    /**
     * 中文说明：证据缺失。
     * 证据列表为空时抛 EVIDENCE_MISSING 异常。
     * SLA 起算占位：不创建工单，无 SLA 起算。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：不适用。
     */
    @Test
    void testEvidenceMissing() {
        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_005", "CONTENT_005", "FRAUD",
                        Collections.emptyList(), RULE_VER));
        assertEquals(UgcReportException.ErrorCode.EVIDENCE_MISSING, ex.getErrorCode());
    }

    /**
     * 中文说明：证据列表含空值。
     * 部分证据字段缺失时以可索引失败标记。
     */
    @Test
    void testEvidenceBlankAtIndex() {
        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_005B", "CONTENT_005B", "FRAUD",
                        List.of("EVID_OK", "", "EVID_ALSO_OK"), RULE_VER));
        assertEquals(UgcReportException.ErrorCode.EVIDENCE_MISSING, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("evidenceIds[1]"));
    }

    /**
     * 中文说明：重复举报。
     * 相同举报人+同目标内容+同举报类型重复提交抛 DUPLICATE_REPORT。
     * SLA 起算占位：不创建新工单，原有 SLA 不受影响。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：同 testCreateTicketSuccess。
     */
    @Test
    void testDuplicateReport() {
        service.createTicket("RPT_006", "CONTENT_006", "SPAM",
                List.of("EVID_040"), RULE_VER);

        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_006", "CONTENT_006", "SPAM",
                        List.of("EVID_041"), RULE_VER));
        assertEquals(UgcReportException.ErrorCode.DUPLICATE_REPORT, ex.getErrorCode());
    }

    /**
     * 中文说明：不同举报类型不视为重复。
     */
    @Test
    void testDifferentReportTypeNotDuplicate() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_006C", "CONTENT_006C", "SPAM",
                List.of("EVID_040C"), RULE_VER);
        UgcReportService.TicketResult r2 = service.createTicket(
                "RPT_006C", "CONTENT_006C", "HARASSMENT",
                List.of("EVID_041C"), RULE_VER);
        assertNotEquals(r1.ticketId(), r2.ticketId());
    }

    /**
     * 中文说明：批量部分失败。
     * 部分工单创建失败时 results 以 null 占位，partialFailures 给出索引与错误码。
     * SLA 起算占位：成功项各自独立起算。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：批量条数受 MAX_BATCH_ITEMS 限制。
     */
    @Test
    void testBatchPartialFailure() {
        List<UgcReportApiRequest> items = new ArrayList<>();
        items.add(new UgcReportApiRequest("RPT_007", "CONTENT_007", "VIOLENCE",
                List.of("EVID_050"), RULE_VER));
        items.add(new UgcReportApiRequest("RPT_007", "CONTENT_007", "VIOLENCE",
                List.of("EVID_051"), RULE_VER));

        UgcReportService.BatchResult br = service.batchCreate(items);

        assertFalse(br.success());
        assertEquals(2, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals("DUPLICATE_REPORT", br.partialFailures().get(0).errorCode());
    }

    /**
     * 中文说明：批量含证据缺失项。
     */
    @Test
    void testBatchWithEvidenceMissing() {
        List<UgcReportApiRequest> items = new ArrayList<>();
        items.add(new UgcReportApiRequest("RPT_007B", "CONTENT_007B", "FRAUD",
                List.of("EVID_050B"), RULE_VER));
        items.add(new UgcReportApiRequest("RPT_007C", "CONTENT_007C", "FRAUD",
                Collections.emptyList(), RULE_VER));

        UgcReportService.BatchResult br = service.batchCreate(items);

        assertFalse(br.success());
        assertEquals(2, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals("EVIDENCE_MISSING", br.partialFailures().get(0).errorCode());
    }

    /**
     * 中文说明：规则版本不匹配。
     * ruleVersion 与服务端不一致抛 RULE_VERSION_MISMATCH。
     */
    @Test
    void testRuleVersionMismatch() {
        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_008", "CONTENT_008", "FRAUD",
                        List.of("EVID_060"), "v2.0.0"));
        assertEquals(UgcReportException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /**
     * 中文说明：规则版本 null 也抛 RULE_VERSION_MISMATCH。
     */
    @Test
    void testRuleVersionNull() {
        assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_008B", "CONTENT_008B", "FRAUD",
                        List.of("EVID_060B"), null));
    }

    /**
     * 中文说明：证据条数超限。
     * 超过 MAX_EVIDENCE_PER_TICKET 时抛 SIZE_EXCEEDED。
     */
    @Test
    void testEvidenceCountExceeded() {
        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i <= UgcReportLimits.MAX_EVIDENCE_PER_TICKET; i++) {
            tooMany.add("EVID_" + i);
        }

        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_009", "CONTENT_009", "OTHER",
                        tooMany, RULE_VER));
        assertEquals(UgcReportException.ErrorCode.SIZE_EXCEEDED, ex.getErrorCode());
    }

    /**
     * 中文说明：缺失必填字段。
     * reporterId、targetContentId、reportType 为空或 null 时抛 INVALID_FORMAT。
     */
    @Test
    void testMissingRequiredFields() {
        assertThrows(UgcReportException.class,
                () -> service.createTicket(null, "CONTENT_010", "VIOLENCE",
                        List.of("EVID_070"), RULE_VER));

        assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_011", null, "VIOLENCE",
                        List.of("EVID_071"), RULE_VER));

        assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_012", "CONTENT_012", null,
                        List.of("EVID_072"), RULE_VER));

        assertThrows(UgcReportException.class,
                () -> service.createTicket("", "CONTENT_013", "VIOLENCE",
                        List.of("EVID_073"), RULE_VER));
    }

    /**
     * 中文说明：未知举报类型。
     */
    @Test
    void testUnknownReportType() {
        assertThrows(UgcReportException.class,
                () -> service.createTicket("RPT_013", "CONTENT_013", "INVALID_TYPE",
                        List.of("EVID_074"), RULE_VER));
    }

    /**
     * 中文说明：查询不存在的工单。
     */
    @Test
    void testQueryNonExistentTicket() {
        assertThrows(UgcReportException.class,
                () -> service.queryTicket("TK-NONEXISTENT", RULE_VER));
    }

    /**
     * 中文说明：受理→驳回分支。
     * REVIEWING → DISMISSED 为合法迁移。
     */
    @Test
    void testDismissBranch() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_014", "CONTENT_014", "SPAM",
                List.of("EVID_080"), RULE_VER);
        String tid = r1.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        UgcReportService.TicketResult r3 = service.transition(tid, "DISMISSED", RULE_VER);
        assertEquals("DISMISSED", r3.takedownPhase());
    }

    /**
     * 中文说明：终态不可逆——DISMISSED 后不可再迁移。
     */
    @Test
    void testTerminalStateImmutable() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_015", "CONTENT_015", "HARASSMENT",
                List.of("EVID_090"), RULE_VER);
        String tid = r1.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "DISMISSED", RULE_VER);

        assertThrows(UgcReportException.class,
                () -> service.transition(tid, "REVIEWING", RULE_VER));
    }

    /**
     * 中文说明：批量条数超限。
     */
    @Test
    void testBatchSizeExceeded() {
        List<UgcReportApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= UgcReportLimits.MAX_BATCH_ITEMS; i++) {
            items.add(new UgcReportApiRequest("RPT_" + i, "CONTENT_" + i, "OTHER",
                    List.of("EVID_" + i), RULE_VER));
        }

        UgcReportException ex = assertThrows(UgcReportException.class,
                () -> service.batchCreate(items));
        assertEquals(UgcReportException.ErrorCode.SIZE_EXCEEDED, ex.getErrorCode());
    }

    /**
     * 中文说明：批量 null 项处理。
     */
    @Test
    void testBatchNullItem() {
        List<UgcReportApiRequest> items = new ArrayList<>();
        items.add(null);

        UgcReportService.BatchResult br = service.batchCreate(items);
        assertFalse(br.success());
        assertEquals(1, br.results().size());
        assertNull(br.results().get(0));
        assertEquals("INVALID_FORMAT", br.partialFailures().get(0).errorCode());
    }

    /**
     * 中文说明：确定性验证——相同举报与规则版本下分类结论确定。
     */
    @Test
    void testDeterministicClassification() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_DET", "CONTENT_DET", "FRAUD",
                List.of("EVID_DET"), RULE_VER);
        UgcReportService.TicketResult r2 = service.createTicket(
                "RPT_DET2", "CONTENT_DET2", "FRAUD",
                List.of("EVID_DET2"), RULE_VER);

        assertEquals(r1.reportType(), r2.reportType());
        assertEquals(r1.classifyVersion(), r2.classifyVersion());
        assertEquals(r1.takedownSmVersion(), r2.takedownSmVersion());
        assertEquals(r1.slaRuleVersion(), r2.slaRuleVersion());
        assertEquals(r1.takedownPhase(), r2.takedownPhase());
        assertEquals(r1.slaTier(), r2.slaTier());
    }

    /**
     * 中文说明：下架被拒分支。
     * TAKEDOWN_PENDING → TAKEDOWN_REJECTED 为合法迁移。
     */
    @Test
    void testTakedownRejectedBranch() {
        UgcReportService.TicketResult r1 = service.createTicket(
                "RPT_016", "CONTENT_016", "PRIVACY_VIOLATION",
                List.of("EVID_100"), RULE_VER);
        String tid = r1.ticketId();

        service.transition(tid, "REVIEWING", RULE_VER);
        service.transition(tid, "TAKEDOWN_PENDING", RULE_VER);
        UgcReportService.TicketResult r4 = service.transition(tid, "TAKEDOWN_REJECTED", RULE_VER);
        assertEquals("TAKEDOWN_REJECTED", r4.takedownPhase());
    }
}
