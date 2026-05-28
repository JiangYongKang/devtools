package com.devtools.contentpublish.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.contentpublish.ContentPublishApiRequest;
import com.devtools.contentpublish.ContentPublishException;
import com.devtools.contentpublish.ContentPublishLimits;
import com.devtools.contentpublish.ContentPublishService;

/**
 * 内容发布治理核心服务单测。
 * 覆盖：可发布 diff、阻断 witness、版本冲突、解析失败、diff 截断、批量部分失败、幂等冲突、版本跨度超限。
 * 禁止使用 @DisplayName。
 * 与其他任务差异在注释中重申，不得跨包调用。
 */
class ContentPublishServiceTest {

    private final ContentPublishService service = new ContentPublishService();

    /** 中文说明：典型可发布 diff，验证 PUBLISHABLE 结论与空阻断 witness。 */
    @Test
    void testPublishableDiffReturnsSuccess() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "测试稿件标题");
        baseline.put("content", "这是稿件正文内容");
        baseline.put("summary", "稿件摘要");

        Map<String, String> target = new HashMap<>();
        target.put("title", "修改后的稿件标题");
        target.put("content", "这是修改后的正文内容");
        target.put("summary", "稿件摘要");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_001",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_001",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_001"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertEquals("ARTICLE_001", r.articleId());
        assertEquals("PUBLISHABLE", r.gateConclusion().publishConclusion());
        assertEquals("DIRECT_PUBLISH", r.gateConclusion().publishSubStatus());
        assertTrue(r.gateConclusion().publishable());
        assertFalse(r.gateConclusion().requiresHumanReview());
        assertTrue(r.success());
        assertEquals(2, r.diffSummary().totalChangedFields());
        assertTrue(r.blockWitnesses().isEmpty());
    }

    /** 中文说明：含未闭合阻断项，throwOnBlocked=true 时抛 BLOCK_NOT_CLOSED 异常。 */
    @Test
    void testUnclosedBlocksThrowsException() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");
        baseline.put("content", "内容");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");
        target.put("content", "新内容");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_001",
                "SENSITIVE_CONTENT",
                "ERROR",
                "检测到敏感内容",
                "content",
                false
        ));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_002",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_002",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_002"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, true));
        assertEquals(ContentPublishException.ErrorCode.BLOCK_NOT_CLOSED, ex.getErrorCode());
    }

    /** 中文说明：含未闭合阻断项，throwOnBlocked=false 时返回 BLOCKED 结论与阻断 witness。 */
    @Test
    void testUnclosedBlocksReturnsBlockedWithWitness() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_001",
                "LEGAL_REVIEW_REQUIRED",
                "WARNING",
                "需要法务审核",
                "content",
                false
        ));
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_002",
                "FORMAT_ERROR",
                "INFO",
                "格式已修正",
                "title",
                true
        ));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_003",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_003",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_003"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertEquals("BLOCKED", r.gateConclusion().publishConclusion());
        assertEquals("BLOCKED_BY_UNCLOSED_BLOCKS", r.gateConclusion().publishSubStatus());
        assertFalse(r.gateConclusion().publishable());
        assertFalse(r.success());
        assertEquals(2, r.blockWitnesses().size());
        assertEquals(1, r.gateConclusion().unclosedBlockCount());
        assertEquals(1, r.gateConclusion().closedBlockCount());
        assertTrue(r.blockWitnesses().stream().anyMatch(w -> "SENSITIVE_CONTENT".equals(w.blockKind())
                || "LEGAL_REVIEW_REQUIRED".equals(w.blockKind())));
    }

    /** 中文说明：diff 规则版本冲突，抛 VERSION_CONFLICT 异常。 */
    @Test
    void testDiffRuleVersionMismatchThrows() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_004",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_004",
                "wrong-diff-version",
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_004"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.VERSION_CONFLICT, ex.getErrorCode());
    }

    /** 中文说明：闸门规则版本冲突，抛 VERSION_CONFLICT 异常。 */
    @Test
    void testGateRuleVersionMismatchThrows() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_005",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_005",
                ContentPublishLimits.DIFF_RULE_VERSION,
                "wrong-gate-version",
                "FORWARD",
                "BATCH_005"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.VERSION_CONFLICT, ex.getErrorCode());
    }

    /** 中文说明：基线版本不可解析，抛 VERSION_UNPARSABLE 异常。 */
    @Test
    void testBaselineUnparseableThrows() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("_unparsable", "true");
        baseline.put("_parseError", "XML parse error at line 42");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_006",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_006",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_006"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.VERSION_UNPARSABLE, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("XML parse error"));
    }

    /** 中文说明：目标版本不可解析，抛 VERSION_UNPARSABLE 异常。 */
    @Test
    void testTargetUnparseableThrows() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("_parseError", "JSON parse error: unexpected token");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_007",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_007",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_007"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.VERSION_UNPARSABLE, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("JSON parse error"));
    }

    /** 中文说明：版本跨度超限，抛 VERSION_SPAN_EXCEEDED 异常。 */
    @Test
    void testVersionSpanExceededThrows() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_008",
                "v-1",
                "v-200",
                baseline,
                target,
                List.of(),
                "IDEM_008",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_008"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.VERSION_SPAN_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：diff 截断——超大 content 字段触发截断标记。 */
    @Test
    void testLargeContentTriggersDiffTruncation() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");
        baseline.put("content", "a".repeat(20000));

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");
        target.put("content", "b".repeat(20000));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_009",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_009",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_009"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertTrue(r.diffTruncated() || r.diffSummary().fieldDiffs().stream()
                .anyMatch(d -> d.valueTruncated()));
        assertTrue(r.success());
    }

    /** 中文说明：批量预检部分失败——验证 partialFailures 可索引。 */
    @Test
    void testBatchPartialFailureIndexed() {
        List<ContentPublishApiRequest> items = new ArrayList<>();

        Map<String, String> baseline1 = new HashMap<>();
        baseline1.put("title", "标题1");
        Map<String, String> target1 = new HashMap<>();
        target1.put("title", "新标题1");
        items.add(new ContentPublishApiRequest(
                "ARTICLE_OK",
                "v1",
                "v2",
                baseline1,
                target1,
                List.of(),
                "IDEM_OK",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_010"
        ));

        Map<String, String> baseline2 = new HashMap<>();
        baseline2.put("title", "标题2");
        Map<String, String> target2 = new HashMap<>();
        target2.put("title", "新标题2");
        items.add(new ContentPublishApiRequest(
                "ARTICLE_BAD_VERSION",
                "v1",
                "v2",
                baseline2,
                target2,
                List.of(),
                "IDEM_BAD",
                "wrong-version",
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_010"
        ));

        items.add(null);

        ContentPublishService.BatchPublishResult br = service.preflightBatch(items);
        assertEquals(3, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNull(br.results().get(2));
        assertEquals(2, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals(2, br.partialFailures().get(1).index());
        assertEquals("VERSION_CONFLICT", br.partialFailures().get(0).errorCode());
        assertEquals("INVALID_REQUEST", br.partialFailures().get(1).errorCode());
    }

    /** 中文说明：批量条数超限，抛 BATCH_SIZE_EXCEEDED 异常。 */
    @Test
    void testBatchSizeExceededThrows() {
        List<ContentPublishApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= ContentPublishLimits.MAX_BATCH_ITEMS; i++) {
            Map<String, String> baseline = new HashMap<>();
            baseline.put("title", "标题" + i);
            Map<String, String> target = new HashMap<>();
            target.put("title", "新标题" + i);
            items.add(new ContentPublishApiRequest(
                    "ARTICLE_" + i,
                    "v1",
                    "v2",
                    baseline,
                    target,
                    List.of(),
                    "IDEM_" + i,
                    ContentPublishLimits.DIFF_RULE_VERSION,
                    ContentPublishLimits.GATE_RULE_VERSION,
                    "FORWARD",
                    "BATCH_011"
            ));
        }

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflightBatch(items));
        assertEquals(ContentPublishException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：幂等冲突——同幂等键不同请求抛 IDEMPOTENT_CONFLICT。 */
    @Test
    void testIdempotentConflictThrows() {
        Map<String, String> baseline1 = new HashMap<>();
        baseline1.put("title", "标题");
        Map<String, String> target1 = new HashMap<>();
        target1.put("title", "新标题A");

        ContentPublishApiRequest req1 = new ContentPublishApiRequest(
                "ARTICLE_010",
                "v1",
                "v2",
                baseline1,
                target1,
                List.of(),
                "IDEM_CONFLICT_001",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_012"
        );

        ContentPublishService.PublishResult r1 = service.preflight(req1, false);
        assertNotNull(r1);

        Map<String, String> baseline2 = new HashMap<>();
        baseline2.put("title", "标题");
        Map<String, String> target2 = new HashMap<>();
        target2.put("title", "新标题B");

        ContentPublishApiRequest req2 = new ContentPublishApiRequest(
                "ARTICLE_010",
                "v1",
                "v2",
                baseline2,
                target2,
                List.of(),
                "IDEM_CONFLICT_001",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_012"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req2, false));
        assertEquals(ContentPublishException.ErrorCode.IDEMPOTENT_CONFLICT, ex.getErrorCode());
    }

    /** 中文说明：相同输入结果确定——验证幂等性与排序确定性。 */
    @Test
    void testPreflightDeterministic() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");
        baseline.put("content", "内容");
        baseline.put("summary", "摘要");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");
        target.put("content", "新内容");
        target.put("summary", "摘要");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_003",
                "FORMAT_ERROR",
                "WARNING",
                "格式警告",
                "content",
                false
        ));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_011",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_011",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_013"
        );

        ContentPublishService.PublishResult r1 = service.preflight(req, false);
        ContentPublishService.PublishResult r2 = service.preflight(req, false);

        assertEquals(r1.gateConclusion().publishConclusion(), r2.gateConclusion().publishConclusion());
        assertEquals(r1.diffSummary().totalChangedFields(), r2.diffSummary().totalChangedFields());
        assertEquals(r1.blockWitnesses().size(), r2.blockWitnesses().size());
        for (int i = 0; i < r1.blockWitnesses().size(); i++) {
            assertEquals(r1.blockWitnesses().get(i).blockKind(), r2.blockWitnesses().get(i).blockKind());
            assertEquals(r1.blockWitnesses().get(i).severity(), r2.blockWitnesses().get(i).severity());
        }
    }

    /** 中文说明：回滚发布含敏感内容——验证 CONDITIONAL / HUMAN_REVIEW_REQUIRED 子状态。 */
    @Test
    void testRollbackWithSensitiveContentRequiresReview() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");
        baseline.put("content", "审核后的内容");

        Map<String, String> target = new HashMap<>();
        target.put("title", "旧标题");
        target.put("content", "含敏感词的旧内容");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_004",
                "SENSITIVE_CONTENT",
                "ERROR",
                "历史版本含敏感内容",
                "content",
                true
        ));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_012",
                "v5",
                "v3",
                baseline,
                target,
                blocks,
                "IDEM_012",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "ROLLBACK",
                "BATCH_014"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertEquals("CONDITIONAL", r.gateConclusion().publishConclusion());
        assertEquals("HUMAN_REVIEW_REQUIRED", r.gateConclusion().publishSubStatus());
        assertFalse(r.gateConclusion().publishable());
        assertTrue(r.gateConclusion().requiresHumanReview());
        assertEquals("ROLLBACK", r.diffSummary().changeDirection());
    }

    /** 中文说明：字段值超长——验证 valueTruncated 标记。 */
    @Test
    void testFieldValueTruncationMarked() {
        Map<String, String> baseline = new HashMap<>();
        StringBuilder veryLong = new StringBuilder();
        for (int i = 0; i <= ContentPublishLimits.MAX_FIELD_VALUE_LEN; i++) {
            veryLong.append("x");
        }
        baseline.put("content", veryLong.toString());

        Map<String, String> target = new HashMap<>();
        target.put("content", "新内容");

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_013",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_013",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_015"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertTrue(r.diffSummary().fieldDiffs().stream()
                .anyMatch(d -> "content".equals(d.fieldName()) && d.valueTruncated()));
    }

    /** 中文说明：阻断 witness 超过上限——验证 witness 截断。 */
    @Test
    void testBlockWitnessesTruncated() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        for (int i = 0; i <= ContentPublishLimits.MAX_BLOCK_WITNESSES + 10; i++) {
            blocks.add(new ContentPublishApiRequest.BlockItem(
                    "BLOCK_MANY_" + i,
                    "FORMAT_ERROR",
                    "WARNING",
                    "格式问题 " + i,
                    "content",
                    false
            ));
        }

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_014",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_014",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_016"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertEquals(ContentPublishLimits.MAX_BLOCK_WITNESSES, r.blockWitnesses().size());
    }

    /** 中文说明：正向发布与回滚差异——验证 changeDirection 字段。 */
    @Test
    void testPublishTypeDirectionDistinction() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "新标题");

        Map<String, String> target = new HashMap<>();
        target.put("title", "旧标题");

        ContentPublishApiRequest forwardReq = new ContentPublishApiRequest(
                "ARTICLE_015",
                "v1",
                "v2",
                baseline,
                target,
                List.of(),
                "IDEM_FWD",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_017"
        );

        ContentPublishApiRequest rollbackReq = new ContentPublishApiRequest(
                "ARTICLE_015",
                "v2",
                "v1",
                target,
                baseline,
                List.of(),
                "IDEM_ROLL",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "ROLLBACK",
                "BATCH_017"
        );

        ContentPublishService.PublishResult fwd = service.preflight(forwardReq, false);
        ContentPublishService.PublishResult roll = service.preflight(rollbackReq, false);

        assertEquals("FORWARD", fwd.diffSummary().changeDirection());
        assertEquals("ROLLBACK", roll.diffSummary().changeDirection());
    }

    /** 中文说明：缺失必填字段——抛 INVALID_REQUEST 异常。 */
    @Test
    void testMissingArticleIdThrows() {
        ContentPublishApiRequest req = new ContentPublishApiRequest(
                null,
                "v1",
                "v2",
                new HashMap<>(),
                new HashMap<>(),
                List.of(),
                "IDEM_016",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_018"
        );

        ContentPublishException ex = assertThrows(ContentPublishException.class,
                () -> service.preflight(req, false));
        assertEquals(ContentPublishException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("articleId"));
    }

    /** 中文说明：阻断 witness 排序——验证按严重级别降序 + 字段优先级升序。 */
    @Test
    void testBlockWitnessesSortedBySeverityAndPriority() {
        Map<String, String> baseline = new HashMap<>();
        baseline.put("title", "标题");
        baseline.put("content", "内容");

        Map<String, String> target = new HashMap<>();
        target.put("title", "新标题");
        target.put("content", "新内容");

        List<ContentPublishApiRequest.BlockItem> blocks = new ArrayList<>();
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_LOW",
                "FORMAT_ERROR",
                "INFO",
                "低级问题",
                "content",
                false
        ));
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_HIGH",
                "SENSITIVE_CONTENT",
                "CRITICAL",
                "严重问题",
                "title",
                false
        ));
        blocks.add(new ContentPublishApiRequest.BlockItem(
                "BLOCK_MED",
                "LEGAL_REVIEW_REQUIRED",
                "ERROR",
                "中级问题",
                "summary",
                false
        ));

        ContentPublishApiRequest req = new ContentPublishApiRequest(
                "ARTICLE_017",
                "v1",
                "v2",
                baseline,
                target,
                blocks,
                "IDEM_017",
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                "FORWARD",
                "BATCH_019"
        );

        ContentPublishService.PublishResult r = service.preflight(req, false);
        assertEquals(3, r.blockWitnesses().size());
        assertEquals("CRITICAL", r.blockWitnesses().get(0).severity());
        assertEquals("ERROR", r.blockWitnesses().get(1).severity());
        assertEquals("INFO", r.blockWitnesses().get(2).severity());
    }
}
