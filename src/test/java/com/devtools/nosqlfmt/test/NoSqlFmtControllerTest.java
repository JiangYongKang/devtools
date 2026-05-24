package com.devtools.nosqlfmt.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * NoSQL 查询 DSL 格式化 Controller HTTP 契约单测。
 * 覆盖：单条格式化成功、深度超限失败、语法失败、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道差异在注释中重申，不得跨包调用。
 */
@SpringBootTest
@AutoConfigureMockMvc
class NoSqlFmtControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();

    /** 中文说明：单条格式化成功，验证响应字段契约。 */
    @Test
    void testFormatSuccess() throws Exception {
        String requestBody = mapper.writeValueAsString(
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "q1",
                        "{\"status\":\"A\",\"$or\":[{\"qty\":{\"$lt\":30}}]}",
                        2, true, true, true));

        mockMvc.perform(post("/api/nosql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.queryId").value("q1"))
                .andExpect(jsonPath("$.dslVersion").exists())
                .andExpect(jsonPath("$.operatorTableVersion").exists())
                .andExpect(jsonPath("$.maxNestingDepth").exists())
                .andExpect(jsonPath("$.totalKeyCount").exists())
                .andExpect(jsonPath("$.formattedText").exists())
                .andExpect(jsonPath("$.success").value(true));
    }

    /** 中文说明：深度超限失败，验证 400 响应与错误体契约。 */
    @Test
    void testDepthExceededFailure() throws Exception {
        StringBuilder deep = new StringBuilder("{\"a\":");
        for (int i = 0; i < 40; i++) {
            deep.append("{\"n").append(i).append("\":");
        }
        deep.append("1");
        for (int i = 0; i < 41; i++) {
            deep.append("}");
        }

        String requestBody = mapper.writeValueAsString(
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "deep",
                        deep.toString(),
                        2, true, true, true));

        mockMvc.perform(post("/api/nosql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DEPTH_EXCEEDED"))
                .andExpect(jsonPath("$.severity").value("ERROR"))
                .andExpect(jsonPath("$.message").exists());
    }

    /** 中文说明：语法失败，验证 400 响应与错误体契约。 */
    @Test
    void testSyntaxFailure() throws Exception {
        String requestBody = mapper.writeValueAsString(
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "bad",
                        "{invalid json}",
                        2, true, true, true));

        mockMvc.perform(post("/api/nosql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SYNTAX_ERROR"))
                .andExpect(jsonPath("$.severity").value("ERROR"));
    }

    /** 中文说明：批量部分失败，验证响应契约。 */
    @Test
    void testBatchPartialFailure() throws Exception {
        var batchRequest = new BatchRequest(java.util.List.of(
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "ok",
                        "{\"status\":\"A\"}",
                        2, true, true, true),
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "bad",
                        "garbage",
                        2, true, true, true)));

        String requestBody = mapper.writeValueAsString(batchRequest);

        mockMvc.perform(post("/api/nosql-fmt/format/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.results[0].queryId").value("ok"))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures[0].index").value(1));
    }

    /** 中文说明：单条格式化成功且包含未知运算符警告。 */
    @Test
    void testFormatWithUnknownOperatorWarning() throws Exception {
        String requestBody = mapper.writeValueAsString(
                new com.devtools.nosqlfmt.NoSqlFmtApiRequest(
                        "q-warn",
                        "{\"field\":{\"$customOp\":\"value\"}}",
                        2, true, true, true));

        mockMvc.perform(post("/api/nosql-fmt/format")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diagnostics[0].code").value("UNKNOWN_OPERATOR"))
                .andExpect(jsonPath("$.diagnostics[0].severity").value("WARNING"));
    }

    /**
     * 中文说明：内部批量请求记录类。
     * 与 NoSqlFmtBatchApiRequest 字段对齐，用于测试序列化。
     */
    private record BatchRequest(
            java.util.List<com.devtools.nosqlfmt.NoSqlFmtApiRequest> items) {
    }
}
