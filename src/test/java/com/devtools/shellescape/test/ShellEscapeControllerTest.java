package com.devtools.shellescape.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Shell 转义服务 HTTP 控制器集成测试。
 *
 * <p>覆盖场景：
 * <ul>
 *   <li>单值转义成功路径（HTTP 200）</li>
 *   <li>单值转义失败路径（HTTP 400）</li>
 *   <li>批量转义成功路径</li>
 *   <li>批量转义部分失败场景</li>
 * </ul>
 *
 * <p>注意：不使用 @DisplayName 注解，符合验收标准。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ShellEscapeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testEscapeSuccess() throws Exception {
        String requestBody = """
                {
                    "value": "hello world",
                    "dialect": "BASH",
                    "quoteStyle": "SINGLE_QUOTE",
                    "strictMode": true,
                    "preserveWhitespace": true
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.escaped").value("'hello world'"))
                .andExpect(jsonPath("$.data.quoteStyle").value("SINGLE_QUOTE"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertEquals("'hello world'", json.get("data").get("escaped").asText());
        JsonNode errorCode = json.get("errorCode");
        assertTrue(errorCode == null || errorCode.isNull());
    }

    @Test
    void testEscapeWithDefaultParams() throws Exception {
        String requestBody = """
                {
                    "value": "test value"
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.escaped").value("'test value'"))
                .andExpect(jsonPath("$.data.dialect").value("BASH"))
                .andExpect(jsonPath("$.data.quoteStyle").value("SINGLE_QUOTE"));
    }

    @Test
    void testEscapeEmptyInputError() throws Exception {
        String requestBody = """
                {
                    "value": "",
                    "quoteStyle": "SINGLE_QUOTE"
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testEscapeNullValueError() throws Exception {
        String requestBody = """
                {
                    "value": null
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEscapeUnsafeSequenceError() throws Exception {
        String requestBody = """
                {
                    "value": "echo $(ls)",
                    "strictMode": true
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNSAFE_SEQUENCE"));
    }

    @Test
    void testEscapeDoubleQuoteStyle() throws Exception {
        String requestBody = """
                {
                    "value": "price $100",
                    "quoteStyle": "DOUBLE_QUOTE"
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.escaped").value("\"price \\$100\""));
    }

    @Test
    void testEscapeUnquotedStyle() throws Exception {
        String requestBody = """
                {
                    "value": "hello world",
                    "quoteStyle": "UNQUOTED"
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.escaped").value("hello\\ world"));
    }

    @Test
    void testBatchEscapeSuccess() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {
                            "value": "first",
                            "quoteStyle": "SINGLE_QUOTE"
                        },
                        {
                            "value": "second $var",
                            "quoteStyle": "DOUBLE_QUOTE"
                        },
                        {
                            "value": "third value",
                            "quoteStyle": "UNQUOTED"
                        }
                    ],
                    "failFast": false
                }
                """;

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(3))
                .andExpect(jsonPath("$.data.failureCount").value(0))
                .andExpect(jsonPath("$.data.items[0].result.escaped").value("'first'"))
                .andExpect(jsonPath("$.data.items[1].result.escaped").value("\"second \\$var\""))
                .andExpect(jsonPath("$.data.items[2].result.escaped").value("third\\ value"));
    }

    @Test
    void testBatchEscapePartialFailure() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {
                            "value": "valid",
                            "quoteStyle": "SINGLE_QUOTE"
                        },
                        {
                            "value": "",
                            "quoteStyle": "SINGLE_QUOTE"
                        },
                        {
                            "value": "also valid",
                            "quoteStyle": "SINGLE_QUOTE"
                        }
                    ],
                    "failFast": false
                }
                """;

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.items[0].success").value(true))
                .andExpect(jsonPath("$.data.items[1].success").value(false))
                .andExpect(jsonPath("$.data.items[1].errorCode").value("EMPTY_INPUT"))
                .andExpect(jsonPath("$.data.items[2].success").value(true));
    }

    @Test
    void testBatchEscapeFailFast() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {
                            "value": "valid",
                            "quoteStyle": "SINGLE_QUOTE"
                        },
                        {
                            "value": "",
                            "quoteStyle": "SINGLE_QUOTE"
                        },
                        {
                            "value": "never reached",
                            "quoteStyle": "SINGLE_QUOTE"
                        }
                    ],
                    "failFast": true
                }
                """;

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(2));
    }

    @Test
    void testBatchEscapeNullItemsError() throws Exception {
        String requestBody = """
                {
                    "items": null
                }
                """;

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testBatchEscapeTooLargeError() throws Exception {
        StringBuilder items = new StringBuilder();
        items.append("[");
        for (int i = 0; i < 101; i++) {
            if (i > 0) items.append(",");
            items.append("{\"value\":\"a\"}");
        }
        items.append("]");

        String requestBody = "{\"items\":" + items.toString() + "}";

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_TOO_LARGE"));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "value": "test"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("originalTruncated"));
        assertTrue(data.has("dialect"));
        assertTrue(data.has("quoteStyle"));
        assertTrue(data.has("escaped"));
        assertTrue(data.has("escapeCount"));
        assertTrue(data.has("hasControlChars"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "value": ""
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
        assertNotNull(json.get("errorMessage").asText());
    }

    @Test
    void testStrictModeDisabledViaApi() throws Exception {
        String requestBody = """
                {
                    "value": "echo $(ls)",
                    "strictMode": false
                }
                """;

        mockMvc.perform(post("/api/shellescape/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testBatchWithDefaultFailFast() throws Exception {
        String requestBody = """
                {
                    "items": [
                        {"value": "a"},
                        {"value": "b"}
                    ]
                }
                """;

        mockMvc.perform(post("/api/shellescape/batch/escape")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allSuccess").value(true));
    }
}
