package com.devtools.ugcreport.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.devtools.ugcreport.UgcReportController;
import com.devtools.ugcreport.UgcReportService;

/**
 * UGC 举报工单 HTTP 契约单测。
 * 覆盖：创建工单成功、阶段迁移成功、非法跃迁分支、证据缺失分支、
 * 重复举报分支、批量部分失败、规则版本不匹配、空批量返回、
 * 完整下架闭环、TAKEDOWN_PROCESSING 与 TAKEN_DOWN 区分。
 * 使用 standalone MockMvc 避免加载完整 Spring 上下文（项目其他包存在编译错误），
 * 仍对 HTTP 请求/响应字段、状态码与错误体做完整契约验证。
 * 不使用 @DisplayName。
 */
class UgcReportControllerTest {

    private MockMvc mockMvc;

    private static final String CREATE_URL = "/api/ugc-report/create";
    private static final String TRANSITION_URL = "/api/ugc-report/transition";
    private static final String QUERY_URL = "/api/ugc-report/query";
    private static final String BATCH_URL = "/api/ugc-report/batch";

    /**
     * 中文说明：构造 standalone MockMvc，仅注册 UgcReportController 及其依赖的 UgcReportService。
     * SLA 起算占位：每次测试前 Service 为全新实例，SLA 从创建时刻起算。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：单测环境串行执行，无并发。
     */
    @BeforeEach
    void setUp() {
        UgcReportService service = new UgcReportService();
        UgcReportController controller = new UgcReportController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(new MappingJackson2HttpMessageConverter())
                .build();
    }

    /**
     * 中文说明：创建工单成功——VIOLENCE 类型，2 条证据。
     * SLA 起算占位：创建时刻为 Tier1 起算点。
     * 升级链偏序：仅 Tier1 起算。
     * witness 截断：1 条 CREATED witness。
     * 最坏情况并行工单数上界：日增数十万。
     */
    @Test
    void testCreateSuccess() throws Exception {
        String body = "{\"reporterId\":\"RPT_HTTP_001\",\"targetContentId\":\"CONTENT_HTTP_001\","
                + "\"reportType\":\"VIOLENCE\",\"evidenceIds\":[\"EVID_H001\",\"EVID_H002\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").exists())
                .andExpect(jsonPath("$.reportType").value("VIOLENCE"))
                .andExpect(jsonPath("$.takedownPhase").value("RECEIVED"))
                .andExpect(jsonPath("$.slaTier").value(1))
                .andExpect(jsonPath("$.slaTimeout").value(false))
                .andExpect(jsonPath("$.witnesses").isArray())
                .andExpect(jsonPath("$.witnesses.length()").value(1))
                .andExpect(jsonPath("$.classifyVersion").value("ugc-report-classify-v1.0.0"))
                .andExpect(jsonPath("$.takedownSmVersion").value("ugc-takedown-sm-v1.0.0"))
                .andExpect(jsonPath("$.slaRuleVersion").value("ugc-sla-rule-v1.0.0"))
                .andExpect(jsonPath("$.success").value(true));
    }

    /**
     * 中文说明：阶段迁移成功——RECEIVED → REVIEWING。
     */
    @Test
    void testTransitionSuccess() throws Exception {
        String createBody = "{\"reporterId\":\"RPT_HTTP_002\",\"targetContentId\":\"CONTENT_HTTP_002\","
                + "\"reportType\":\"SPAM\",\"evidenceIds\":[\"EVID_H010\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        String createResult = mockMvc.perform(post(CREATE_URL)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andReturn().getResponse().getContentAsString();
        String ticketId = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(createResult).get("ticketId").asText();

        String transBody = "{\"ticketId\":\"" + ticketId + "\",\"toPhase\":\"REVIEWING\","
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON).content(transBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takedownPhase").value("REVIEWING"))
                .andExpect(jsonPath("$.witnesses.length()").value(2))
                .andExpect(jsonPath("$.success").value(true));
    }

    /**
     * 中文说明：非法跃迁分支——RECEIVED → TAKEN_DOWN。
     * SLA 起算占位：非法跃迁不影响 SLA。
     * 升级链偏序：非法跃迁不改变层级。
     * witness 截断：非法跃迁 witness 计入 MAX_WITNESSES。
     * 最坏情况并行工单数上界：日增数十万。
     */
    @Test
    void testIllegalTransitionBranch() throws Exception {
        String createBody = "{\"reporterId\":\"RPT_HTTP_003\",\"targetContentId\":\"CONTENT_HTTP_003\","
                + "\"reportType\":\"HARASSMENT\",\"evidenceIds\":[\"EVID_H020\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        String createResult = mockMvc.perform(post(CREATE_URL)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andReturn().getResponse().getContentAsString();
        String ticketId = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(createResult).get("ticketId").asText();

        String transBody = "{\"ticketId\":\"" + ticketId + "\",\"toPhase\":\"TAKEN_DOWN\","
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON).content(transBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ILLEGAL_TRANSITION"));
    }

    /**
     * 中文说明：证据缺失分支——空 evidenceIds。
     */
    @Test
    void testEvidenceMissingBranch() throws Exception {
        String body = "{\"reporterId\":\"RPT_HTTP_004\",\"targetContentId\":\"CONTENT_HTTP_004\","
                + "\"reportType\":\"FRAUD\",\"evidenceIds\":[],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EVIDENCE_MISSING"));
    }

    /**
     * 中文说明：重复举报分支——相同举报人+内容+类型。
     */
    @Test
    void testDuplicateReportBranch() throws Exception {
        String body = "{\"reporterId\":\"RPT_HTTP_005\",\"targetContentId\":\"CONTENT_HTTP_005\","
                + "\"reportType\":\"SPAM\",\"evidenceIds\":[\"EVID_H050\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DUPLICATE_REPORT"));
    }

    /**
     * 中文说明：批量部分失败——第二项重复举报。
     * SLA 起算占位：成功项各自独立起算。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：批量条数受 MAX_BATCH_ITEMS 限制。
     */
    @Test
    void testBatchPartialFailure() throws Exception {
        String firstItem = "{\"reporterId\":\"RPT_HTTP_006A\",\"targetContentId\":\"CONTENT_HTTP_006A\","
                + "\"reportType\":\"VIOLENCE\",\"evidenceIds\":[\"EVID_H060A\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(firstItem))
                .andExpect(status().isOk());

        String batchBody = "{\"items\":[" + firstItem + ","
                + "{\"reporterId\":\"RPT_HTTP_006B\",\"targetContentId\":\"CONTENT_HTTP_006B\","
                + "\"reportType\":\"OTHER\",\"evidenceIds\":[\"EVID_H060B\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(batchBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(0))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("DUPLICATE_REPORT"))
                .andExpect(jsonPath("$.success").value(false));
    }

    /**
     * 中文说明：规则版本不匹配。
     */
    @Test
    void testRuleVersionMismatch() throws Exception {
        String body = "{\"reporterId\":\"RPT_HTTP_007\",\"targetContentId\":\"CONTENT_HTTP_007\","
                + "\"reportType\":\"OTHER\",\"evidenceIds\":[\"EVID_H070\"],"
                + "\"ruleVersion\":\"v2.0.0\"}";
        mockMvc.perform(post(CREATE_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_VERSION_MISMATCH"));
    }

    /**
     * 中文说明：空批量 items 返回空结果（不抛）。
     */
    @Test
    void testBatchEmpty() throws Exception {
        String body = "{\"items\":[]}";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.success").value(true));
    }

    /**
     * 中文说明：查询工单成功。
     */
    @Test
    void testQuerySuccess() throws Exception {
        String createBody = "{\"reporterId\":\"RPT_HTTP_008\",\"targetContentId\":\"CONTENT_HTTP_008\","
                + "\"reportType\":\"PORNOGRAPHY\",\"evidenceIds\":[\"EVID_H080\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        String createResult = mockMvc.perform(post(CREATE_URL)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andReturn().getResponse().getContentAsString();
        String ticketId = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(createResult).get("ticketId").asText();

        String queryBody = "{\"ticketId\":\"" + ticketId + "\","
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        mockMvc.perform(post(QUERY_URL).contentType(MediaType.APPLICATION_JSON).content(queryBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").value(ticketId))
                .andExpect(jsonPath("$.reportType").value("PORNOGRAPHY"))
                .andExpect(jsonPath("$.takedownPhase").value("RECEIVED"))
                .andExpect(jsonPath("$.success").value(true));
    }

    /**
     * 中文说明：受理→下架完整闭环（HTTP 契约）。
     * RECEIVED → REVIEWING → TAKEDOWN_PENDING → TAKEDOWN_PROCESSING → TAKEN_DOWN。
     * SLA 起算占位：创建时刻起算，迁移不重置 SLA。
     * 升级链偏序：TAKEDOWN_PENDING 可触发 Tier2 升级。
     * witness 截断：每次迁移产生 1 条 TRANSITION witness，共 5 条。
     * 最坏情况并行工单数上界：日增数十万。
     */
    @Test
    void testFullTakedownPipelineHttp() throws Exception {
        String createBody = "{\"reporterId\":\"RPT_HTTP_009\",\"targetContentId\":\"CONTENT_HTTP_009\","
                + "\"reportType\":\"ILLEGAL_CONTENT\",\"evidenceIds\":[\"EVID_H090\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        String createResult = mockMvc.perform(post(CREATE_URL)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andReturn().getResponse().getContentAsString();
        String ticketId = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(createResult).get("ticketId").asText();

        String ruleVer = "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"";
        String tid = "\"ticketId\":\"" + ticketId + "\"";

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"REVIEWING\"," + ruleVer + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takedownPhase").value("REVIEWING"));

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEDOWN_PENDING\"," + ruleVer + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takedownPhase").value("TAKEDOWN_PENDING"));

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEDOWN_PROCESSING\"," + ruleVer + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takedownPhase").value("TAKEDOWN_PROCESSING"));

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEN_DOWN\"," + ruleVer + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.takedownPhase").value("TAKEN_DOWN"))
                .andExpect(jsonPath("$.witnesses.length()").value(5));
    }

    /**
     * 中文说明：TAKEDOWN_PROCESSING 与 TAKEN_DOWN 区分——对外码不同。
     * SLA 起算占位：不适用。
     * 升级链偏序：不适用。
     * witness 截断：不适用。
     * 最坏情况并行工单数上界：日增数十万。
     */
    @Test
    void testTakedownProcessingVsTakenDownDistinct() throws Exception {
        String createBody = "{\"reporterId\":\"RPT_HTTP_010\",\"targetContentId\":\"CONTENT_HTTP_010\","
                + "\"reportType\":\"PRIVACY_VIOLATION\",\"evidenceIds\":[\"EVID_H100\"],"
                + "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"}";
        String createResult = mockMvc.perform(post(CREATE_URL)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andReturn().getResponse().getContentAsString();
        String ticketId = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(createResult).get("ticketId").asText();

        String ruleVer = "\"ruleVersion\":\"ugc-report-classify-v1.0.0\"";
        String tid = "\"ticketId\":\"" + ticketId + "\"";

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"REVIEWING\"," + ruleVer + "}"))
                .andExpect(status().isOk());

        mockMvc.perform(post(TRANSITION_URL).contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEDOWN_PENDING\"," + ruleVer + "}"))
                .andExpect(status().isOk());

        String processingResult = mockMvc.perform(post(TRANSITION_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEDOWN_PROCESSING\"," + ruleVer + "}"))
                .andReturn().getResponse().getContentAsString();
        String processingPhase = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(processingResult).get("takedownPhase").asText();
        assertEquals("TAKEDOWN_PROCESSING", processingPhase);

        String takenDownResult = mockMvc.perform(post(TRANSITION_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{" + tid + ",\"toPhase\":\"TAKEN_DOWN\"," + ruleVer + "}"))
                .andReturn().getResponse().getContentAsString();
        String takenDownPhase = com.fasterxml.jackson.databind.json.JsonMapper.builder()
                .build().readTree(takenDownResult).get("takedownPhase").asText();
        assertEquals("TAKEN_DOWN", takenDownPhase);

        assertNotEquals(processingPhase, takenDownPhase);
    }

    private void assertEquals(String expected, String actual) {
        org.junit.jupiter.api.Assertions.assertEquals(expected, actual);
    }

    private void assertNotEquals(String unexpected, String actual) {
        org.junit.jupiter.api.Assertions.assertNotEquals(unexpected, actual);
    }
}
