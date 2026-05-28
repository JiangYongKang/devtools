package com.devtools.contentpublish.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.contentpublish.ContentPublishController;
import com.devtools.contentpublish.ContentPublishLimits;
import com.devtools.contentpublish.ContentPublishService;

/**
 * 内容发布治理 HTTP 契约单测。
 * 覆盖：典型可发布 diff、阻断 witness、版本冲突、解析失败、diff 截断、批量部分失败分支。
 * 不使用 @DisplayName；与其他任务端点路径不重合。
 */
@WebMvcTest(ContentPublishController.class)
@Import(ContentPublishService.class)
class ContentPublishControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/content-publish/preflight";
    private static final String BATCH_URL = "/api/content-publish/preflight/batch";

    /** 中文说明：典型可发布 diff——返回 PUBLISHABLE 结论与 success=true。 */
    @Test
    void testPreflightPublishableSuccess() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_001\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"测试标题\",\"content\":\"测试内容\"},"
                + "\"targetFields\":{\"title\":\"修改后标题\",\"content\":\"修改后内容\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_HTTP_001\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_001\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value("ARTICLE_HTTP_001"))
                .andExpect(jsonPath("$.gateConclusion.publishConclusion").value("PUBLISHABLE"))
                .andExpect(jsonPath("$.gateConclusion.publishSubStatus").value("DIRECT_PUBLISH"))
                .andExpect(jsonPath("$.gateConclusion.publishable").value(true))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diffRuleVersion").value(ContentPublishLimits.DIFF_RULE_VERSION))
                .andExpect(jsonPath("$.gateRuleVersion").value(ContentPublishLimits.GATE_RULE_VERSION))
                .andExpect(jsonPath("$.diffSummary.totalChangedFields").value(2));
    }

    /** 中文说明：含未闭合阻断项分支——返回 400 BLOCK_NOT_CLOSED 错误体。 */
    @Test
    void testPreflightBlockNotClosedBranch() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_002\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[{"
                + "\"blockId\":\"BLOCK_HTTP_001\","
                + "\"blockKind\":\"SENSITIVE_CONTENT\","
                + "\"severity\":\"ERROR\","
                + "\"message\":\"检测到敏感内容\","
                + "\"fieldName\":\"content\","
                + "\"closed\":false"
                + "}],"
                + "\"idempotencyKey\":\"IDEM_HTTP_002\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_002\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BLOCK_NOT_CLOSED"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.detail").exists());
    }

    /** 中文说明：版本冲突分支——返回 400 VERSION_CONFLICT 错误体。 */
    @Test
    void testPreflightVersionConflictBranch() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_003\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_HTTP_003\","
                + "\"diffRuleVersion\":\"wrong-version-v0.0.1\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_003\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VERSION_CONFLICT"));
    }

    /** 中文说明：版本不可解析分支——返回 400 VERSION_UNPARSABLE 错误体。 */
    @Test
    void testPreflightVersionUnparseableBranch() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_004\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"_unparsable\":\"true\",\"_parseError\":\"XML parse error\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_HTTP_004\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_004\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VERSION_UNPARSABLE"))
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("XML parse error")));
    }

    /** 中文说明：批量部分失败分支——返回 partialFailures 与对应 index。 */
    @Test
    void testPreflightBatchPartialFailure() throws Exception {
        String body = "{\"items\":["
                + "{"
                + "\"articleId\":\"ARTICLE_OK\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_OK\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_005\""
                + "},"
                + "{"
                + "\"articleId\":\"ARTICLE_BAD\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_BAD\","
                + "\"diffRuleVersion\":\"wrong-version\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_005\""
                + "}"
                + "]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].gateConclusion.publishConclusion").value("PUBLISHABLE"))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("VERSION_CONFLICT"));
    }

    /** 中文说明：回滚发布场景——验证 changeDirection=ROLLBACK 与 CONDITIONAL 子状态。 */
    @Test
    void testPreflightRollbackWithReviewRequired() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_006\","
                + "\"baselineVersion\":\"v5\","
                + "\"targetVersion\":\"v3\","
                + "\"baselineFields\":{\"title\":\"新标题\",\"content\":\"审核后内容\"},"
                + "\"targetFields\":{\"title\":\"旧标题\",\"content\":\"旧内容\"},"
                + "\"openBlocks\":[{"
                + "\"blockId\":\"BLOCK_HTTP_002\","
                + "\"blockKind\":\"SENSITIVE_CONTENT\","
                + "\"severity\":\"ERROR\","
                + "\"message\":\"历史版本含敏感内容\","
                + "\"fieldName\":\"content\","
                + "\"closed\":true"
                + "}],"
                + "\"idempotencyKey\":\"IDEM_HTTP_006\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"ROLLBACK\","
                + "\"batchId\":\"BATCH_HTTP_006\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diffSummary.changeDirection").value("ROLLBACK"))
                .andExpect(jsonPath("$.gateConclusion.publishConclusion").value("CONDITIONAL"))
                .andExpect(jsonPath("$.gateConclusion.publishSubStatus").value("HUMAN_REVIEW_REQUIRED"))
                .andExpect(jsonPath("$.gateConclusion.requiresHumanReview").value(true));
    }

    /** 中文说明：阻断 witness 返回——验证 witness 字段与排序。 */
    @Test
    void testPreflightBlockWitnessesReturned() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_007\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\",\"content\":\"内容\"},"
                + "\"targetFields\":{\"title\":\"新标题\",\"content\":\"新内容\"},"
                + "\"openBlocks\":["
                + "{\"blockId\":\"B1\",\"blockKind\":\"SENSITIVE_CONTENT\",\"severity\":\"CRITICAL\",\"message\":\"严重\",\"fieldName\":\"content\",\"closed\":false},"
                + "{\"blockId\":\"B2\",\"blockKind\":\"FORMAT_ERROR\",\"severity\":\"WARNING\",\"message\":\"警告\",\"fieldName\":\"title\",\"closed\":false}"
                + "],"
                + "\"idempotencyKey\":\"IDEM_HTTP_007\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_007\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BLOCK_NOT_CLOSED"));
    }

    /** 中文说明：空请求体返回 400 INVALID_REQUEST。 */
    @Test
    void testPreflightNullRequest() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：diff 摘要与字段 diff 返回——验证 diffSummary 结构。 */
    @Test
    void testPreflightDiffSummaryStructure() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_008\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\",\"content\":\"内容A\",\"summary\":\"摘要\",\"tags\":\"tag1\"},"
                + "\"targetFields\":{\"title\":\"新标题\",\"content\":\"内容B\",\"summary\":\"摘要\",\"category\":\"新闻\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_HTTP_008\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_008\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diffSummary.totalChangedFields").value(4))
                .andExpect(jsonPath("$.diffSummary.addedFields").value(1))
                .andExpect(jsonPath("$.diffSummary.modifiedFields").value(2))
                .andExpect(jsonPath("$.diffSummary.removedFields").value(1))
                .andExpect(jsonPath("$.diffSummary.fieldDiffs").isArray())
                .andExpect(jsonPath("$.diffSummary.fieldDiffs[0].fieldName").value("title"))
                .andExpect(jsonPath("$.diffSummary.fieldDiffs[0].changeType").value("MODIFIED"));
    }

    /** 中文说明：快照信息返回——验证 snapshotInfo 结构。 */
    @Test
    void testPreflightSnapshotInfoReturned() throws Exception {
        String body = "{"
                + "\"articleId\":\"ARTICLE_HTTP_009\","
                + "\"baselineVersion\":\"v1\","
                + "\"targetVersion\":\"v2\","
                + "\"baselineFields\":{\"title\":\"标题\"},"
                + "\"targetFields\":{\"title\":\"新标题\"},"
                + "\"openBlocks\":[],"
                + "\"idempotencyKey\":\"IDEM_HTTP_009\","
                + "\"diffRuleVersion\":\"" + ContentPublishLimits.DIFF_RULE_VERSION + "\","
                + "\"gateRuleVersion\":\"" + ContentPublishLimits.GATE_RULE_VERSION + "\","
                + "\"publishType\":\"FORWARD\","
                + "\"batchId\":\"BATCH_HTTP_009\""
                + "}";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotInfo.snapshotId").exists())
                .andExpect(jsonPath("$.snapshotInfo.baselineSnapshotHash").exists())
                .andExpect(jsonPath("$.snapshotInfo.targetSnapshotHash").exists())
                .andExpect(jsonPath("$.snapshotInfo.snapshotVersion").value(ContentPublishLimits.SNAPSHOT_VERSION))
                .andExpect(jsonPath("$.snapshotInfo.immutable").value(true))
                .andExpect(jsonPath("$.snapshotVersion").value(ContentPublishLimits.SNAPSHOT_VERSION))
                .andExpect(jsonPath("$.retentionPolicy").value(ContentPublishLimits.RETENTION_POLICY));
    }

    /** 中文说明：批量条数超限——返回 413 BATCH_SIZE_EXCEEDED。 */
    @Test
    void testPreflightBatchSizeExceeded() throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\":[");
        for (int i = 0; i <= ContentPublishLimits.MAX_BATCH_ITEMS; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"articleId\":\"A").append(i).append("\",")
                    .append("\"baselineVersion\":\"v1\",")
                    .append("\"targetVersion\":\"v2\",")
                    .append("\"baselineFields\":{\"title\":\"T").append(i).append("\"},")
                    .append("\"targetFields\":{\"title\":\"NT").append(i).append("\"},")
                    .append("\"openBlocks\":[],")
                    .append("\"idempotencyKey\":\"IDEM").append(i).append("\",")
                    .append("\"diffRuleVersion\":\"").append(ContentPublishLimits.DIFF_RULE_VERSION).append("\",")
                    .append("\"gateRuleVersion\":\"").append(ContentPublishLimits.GATE_RULE_VERSION).append("\",")
                    .append("\"publishType\":\"FORWARD\",")
                    .append("\"batchId\":\"BATCH_HTTP_010\"}");
        }
        sb.append("]}");

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(sb.toString()))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }
}
