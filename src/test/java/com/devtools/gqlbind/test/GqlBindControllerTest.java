package com.devtools.gqlbind.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.gqlbind.GqlBindController;
import com.devtools.gqlbind.GqlBindService;

/**
 * GraphQL 变量绑定 HTTP 契约单测。
 * 覆盖：成功绑定响应、未定义变量分支、重复 operation 分支、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 030 查询排版、109 OpenAPI 端点路径不同，不得跨包复写。
 */
@WebMvcTest(GqlBindController.class)
@ContextConfiguration(classes = { GqlBindController.class, GqlBindService.class })
class GqlBindControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** 中文说明：HTTP 契约——典型变量绑定成功，响应字段与 DOC 字段表对齐。 */
    @Test
    void testHttpBindingSuccess() throws Exception {
        String body = "{"
                + "\"documentId\":\"test-doc-1\","
                + "\"document\":\"query GetUser($id: ID!, $name: String) { user(id: $id, name: $name) { id } }\","
                + "\"failOnUndefined\":false"
                + "}";
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.documentId").value("test-doc-1"))
                .andExpect(jsonPath("$.dialectVersion").value("graphql-bind-v1.0.0"))
                .andExpect(jsonPath("$.operationCount").value(1))
                .andExpect(jsonPath("$.operationBindings.GetUser.variableCount").value(2))
                .andExpect(jsonPath("$.operationBindings.GetUser.referencedCount").value(2));
    }

    /** 中文说明：HTTP 契约——未定义变量分支，返回 undefinedVariables 与 ERROR 诊断。 */
    @Test
    void testHttpUndefinedVariable() throws Exception {
        String body = "{"
                + "\"documentId\":\"test-doc-2\","
                + "\"document\":\"query GetUser($id: ID!) { user(id: $undefined) { id } }\","
                + "\"failOnUndefined\":false"
                + "}";
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.undefinedVariables.length()").value(1))
                .andExpect(jsonPath("$.undefinedVariables[0].variableName").value("undefined"))
                .andExpect(jsonPath("$.undefinedVariables[0].severity").value("ERROR"));
    }

    /** 中文说明：HTTP 契约——重复 operation 分支，返回 duplicateOperations。 */
    @Test
    void testHttpDuplicateOperation() throws Exception {
        String body = "{"
                + "\"documentId\":\"test-doc-3\","
                + "\"document\":\"query GetUser($id: ID!) { user(id: $id) { id } } query GetUser($n: String) { user(name: $n) { name } }\","
                + "\"failOnUndefined\":false"
                + "}";
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.duplicateOperations.length()").value(1))
                .andExpect(jsonPath("$.duplicateOperations[0].operationName").value("GetUser"))
                .andExpect(jsonPath("$.duplicateOperations[0].severity").value("ERROR"));
    }

    /** 中文说明：HTTP 契约——批量部分失败，返回 partialFailures 带索引。 */
    @Test
    void testHttpBatchPartialFailure() throws Exception {
        String body = "{"
                + "\"items\":["
                + "{\"documentId\":\"ok\",\"document\":\"query Q($id:ID!){user(id:$id){id}}\",\"failOnUndefined\":false},"
                + "{\"documentId\":\"bad\",\"document\":\"\",\"failOnUndefined\":false}"
                + "]}";
        mockMvc.perform(post("/api/gql-bind/analyze/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_FORMAT"));
    }

    /** 中文说明：HTTP 契约——空请求体抛 400 INVALID_FORMAT。 */
    @Test
    void testHttpEmptyRequest() throws Exception {
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：HTTP 契约——failOnUndefined=true 时未定义变量返回 400。 */
    @Test
    void testHttpFailOnUndefinedStatus() throws Exception {
        String body = "{"
                + "\"documentId\":\"test-doc-4\","
                + "\"document\":\"query GetUser($id: ID!) { user(id: $undefined) { id } }\","
                + "\"failOnUndefined\":true"
                + "}";
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNDEFINED_VARIABLE"));
    }

    /** 中文说明：HTTP 契约——fragment 内未定义变量正确标记作用域。 */
    @Test
    void testHttpFragmentUndefinedScope() throws Exception {
        String body = "{"
                + "\"documentId\":\"test-doc-5\","
                + "\"document\":\"query Q($id:ID!){user(id:$id){...F}} fragment F on User{name @include(if:$undef)}\","
                + "\"failOnUndefined\":false"
                + "}";
        mockMvc.perform(post("/api/gql-bind/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.undefinedVariables[0].scopeKind").value("FRAGMENT"))
                .andExpect(jsonPath("$.undefinedVariables[0].scopeName").value("F"));
    }
}
