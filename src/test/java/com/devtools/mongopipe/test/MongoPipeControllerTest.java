package com.devtools.mongopipe.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.mongopipe.MongoPipeController;
import com.devtools.mongopipe.MongoPipeService;

/**
 * MongoDB 聚合管道 HTTP 契约单测。
 * 覆盖：典型三 stage pipeline 成功响应、unknown stage 分支、lookup 缺字段分支、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 183 NoSQL 排版差异在注释中重申，不得跨包调用。
 */
@WebMvcTest(MongoPipeController.class)
@Import(MongoPipeService.class)
class MongoPipeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** 中文说明：API 契约——典型三 stage pipeline 成功响应验证。 */
    @Test
    void testApiContractThreeStagePipeline() throws Exception {
        String pipeline = "[{\"$match\":{\"status\":\"A\",\"amount\":{\"$gt\":500}}},{\"$group\":{\"_id\":\"$cust_id\",\"total\":{\"$sum\":\"$amount\"}}},{\"$sort\":{\"total\":-1}}]";
        String requestBody = "{"
                + "\"pipelineId\":\"sales-report\","
                + "\"pipelineJson\":\"" + pipeline.replace("\"", "\\\"") + "\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/mongo-pipe/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pipelineId").value("sales-report"))
                .andExpect(jsonPath("$.stageCount").value(3))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.stageSummaries[0].stageName").value("$match"))
                .andExpect(jsonPath("$.stageSummaries[1].stageName").value("$group"))
                .andExpect(jsonPath("$.stageSummaries[2].stageName").value("$sort"));
    }

    /** 中文说明：API 契约——unknown stage 分支验证，WARNING 不阻断响应。 */
    @Test
    void testApiContractUnknownStage() throws Exception {
        String pipeline = "[{\"$match\":{\"status\":\"A\"}},{\"$magicTransform\":{\"option\":\"value\"}}]";
        String requestBody = "{"
                + "\"pipelineId\":\"custom-pipe\","
                + "\"pipelineJson\":\"" + pipeline.replace("\"", "\\\"") + "\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/mongo-pipe/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diagnostics[0].code").value("UNKNOWN_STAGE"))
                .andExpect(jsonPath("$.diagnostics[0].severity").value("WARNING"))
                .andExpect(jsonPath("$.diagnostics[0].stageIndex").value(1));
    }

    /** 中文说明：API 契约——lookup 缺 as 字段分支验证，ERROR 记录。 */
    @Test
    void testApiContractLookupMissingField() throws Exception {
        String pipeline = "[{\"$match\":{\"status\":\"A\"}},{\"$lookup\":{\"from\":\"orders\"}}]";
        String requestBody = "{"
                + "\"pipelineId\":\"join-pipe\","
                + "\"pipelineJson\":\"" + pipeline.replace("\"", "\\\"") + "\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/mongo-pipe/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.diagnostics[?(@.code=='MISSING_REQUIRED_FIELD')].severity")
                        .value(org.hamcrest.Matchers.hasItem("ERROR")));
    }

    /** 中文说明：API 契约——非法 JSON 返回 400 错误体。 */
    @Test
    void testApiContractInvalidJsonError() throws Exception {
        String requestBody = "{"
                + "\"pipelineId\":\"bad-pipe\","
                + "\"pipelineJson\":\"not-json\","
                + "\"failOnError\":false"
                + "}";

        mockMvc.perform(post("/api/mongo-pipe/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_JSON"))
                .andExpect(jsonPath("$.message").exists());
    }

    /** 中文说明：API 契约——批量部分失败响应验证。 */
    @Test
    void testApiContractBatchPartialFailure() throws Exception {
        String okPipeline = "[{\"$match\":{\"status\":\"A\"}}]";
        String okPipelineEscaped = okPipeline.replace("\"", "\\\"");
        String requestBody = "{"
                + "\"items\":["
                + "{\"pipelineId\":\"ok\",\"pipelineJson\":\"" + okPipelineEscaped + "\",\"failOnError\":false},"
                + "{\"pipelineId\":\"bad\",\"pipelineJson\":\"garbage\",\"failOnError\":false}"
                + "]"
                + "}";

        mockMvc.perform(post("/api/mongo-pipe/analyze/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].pipelineId").value("ok"))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_JSON"));
    }
}
