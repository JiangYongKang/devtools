package com.devtools.dagsched.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.dagsched.DagSchedController;
import com.devtools.dagsched.DagSchedService;

/**
 * DAG 调度 HTTP 契约单测。
 * 覆盖：典型无环分层、环检测分支、非法语法分支、批量部分失败。
 * 禁止使用 @DisplayName。
 */
@WebMvcTest(DagSchedController.class)
@Import(DagSchedService.class)
class DagSchedControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** 中文说明：API 契约——典型无环 DAG 拓扑分层成功响应验证。 */
    @Test
    void testApiContractAcyclicDag() throws Exception {
        String depText = "a >> b >> c\nb >> d";
        String requestBody = "{"
                + "\"dagId\":\"etl-pipeline\","
                + "\"depText\":\"a >> b >> c\\nb >> d\","
                + "\"failOnCycle\":false,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dagId").value("etl-pipeline"))
                .andExpect(jsonPath("$.nodeCount").value(4))
                .andExpect(jsonPath("$.edgeCount").value(3))
                .andExpect(jsonPath("$.hasCycle").value(false))
                .andExpect(jsonPath("$.emptyDag").value(false))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.topoTiers[0].nodeNames[0]").value("a"))
                .andExpect(jsonPath("$.topoTiers[1].nodeNames[0]").value("b"))
                .andExpect(jsonPath("$.criticalPath.totalDurationMinutes").exists());
    }

    /** 中文说明：API 契约——环检测分支，hasCycle=true 附 witness 路径。 */
    @Test
    void testApiContractCycleWitness() throws Exception {
        String requestBody = "{"
                + "\"dagId\":\"bad-dag\","
                + "\"depText\":\"a >> b\\nb >> c\\nc >> a\","
                + "\"failOnCycle\":false,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasCycle").value(true))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.cycleWitness.cyclePath").exists())
                .andExpect(jsonPath("$.cycleWitness.witnessSource").value("DFS_COLORING"));
    }

    /** 中文说明：API 契约——环检测阻断，failOnCycle=true 返回 400 错误体。 */
    @Test
    void testApiContractCycleBlocked() throws Exception {
        String requestBody = "{"
                + "\"dagId\":\"blocked-dag\","
                + "\"depText\":\"a >> b\\nb >> c\\nc >> a\","
                + "\"failOnCycle\":true,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CYCLE_DETECTED"))
                .andExpect(jsonPath("$.message").exists());
    }

    /** 中文说明：API 契约——非法依赖语法返回 400 错误体。 */
    @Test
    void testApiContractInvalidSyntaxError() throws Exception {
        String requestBody = "{"
                + "\"dagId\":\"syntax-error-dag\","
                + "\"depText\":\"this is not valid syntax\","
                + "\"failOnCycle\":false,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_DEP_SYNTAX"))
                .andExpect(jsonPath("$.message").exists());
    }

    /** 中文说明：API 契约——空 DAG 返回显式空态码。 */
    @Test
    void testApiContractEmptyDag() throws Exception {
        String requestBody = "{"
                + "\"dagId\":\"empty-dag\","
                + "\"depText\":\"\","
                + "\"failOnCycle\":false,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emptyDag").value(true))
                .andExpect(jsonPath("$.nodeCount").value(0))
                .andExpect(jsonPath("$.edgeCount").value(0))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.topoTiers").isArray())
                .andExpect(jsonPath("$.topoTiers").isEmpty());
    }

    /** 中文说明：API 契约——批量部分失败响应验证。 */
    @Test
    void testApiContractBatchPartialFailure() throws Exception {
        String requestBody = "{"
                + "\"items\":["
                + "{\"dagId\":\"ok\",\"depText\":\"a >> b\",\"failOnCycle\":false,\"includeEmptyTiers\":false},"
                + "{\"dagId\":\"bad\",\"depText\":\"bad syntax\",\"failOnCycle\":false,\"includeEmptyTiers\":false}"
                + "]"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].dagId").value("ok"))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_DEP_SYNTAX"));
    }

    /** 中文说明：API 契约——并列依赖拓扑分层响应。 */
    @Test
    void testApiContractParallelDependencies() throws Exception {
        String requestBody = "{"
                + "\"dagId\":\"parallel-dag\","
                + "\"depText\":\"a, b >> c\","
                + "\"failOnCycle\":false,"
                + "\"includeEmptyTiers\":false"
                + "}";

        mockMvc.perform(post("/api/dag-sched/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.nodeCount").value(3))
                .andExpect(jsonPath("$.topoTiers[0].nodeNames[0]").value("a"))
                .andExpect(jsonPath("$.topoTiers[0].nodeNames[1]").value("b"))
                .andExpect(jsonPath("$.topoTiers[1].nodeNames[0]").value("c"))
                .andExpect(jsonPath("$.tieBreakerKey").value("nodeNameLexicographical"));
    }
}
