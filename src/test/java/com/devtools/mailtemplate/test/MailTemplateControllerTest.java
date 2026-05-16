package com.devtools.mailtemplate.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class MailTemplateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testRender_Success_HtmlOnly() throws Exception {
        String requestBody = """
                {
                    "templateId": "t1",
                    "templateHtml": "<p>Hello {{ name }}!</p>",
                    "variables": {"name": "Alice"}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.templateId").value("t1"))
                .andExpect(jsonPath("$.data.renderedHtml").value("<p>Hello Alice!</p>"))
                .andExpect(jsonPath("$.data.renderedText").doesNotExist());
    }

    @Test
    void testRender_Success_DualTrack() throws Exception {
        String requestBody = """
                {
                    "templateId": "t2",
                    "templateHtml": "<h1>{{ title }}</h1>",
                    "templateText": "Title: {{ title }}",
                    "variables": {"title": "Welcome"}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.renderedHtml").value("<h1>Welcome</h1>"))
                .andExpect(jsonPath("$.data.renderedText").value("Title: Welcome"));
    }

    @Test
    void testRender_Error_MissingVariable() throws Exception {
        String requestBody = """
                {
                    "templateId": "t3",
                    "templateHtml": "Hello {{ missingVar }}!",
                    "variables": {"other": "value"}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MISSING_VARIABLE"))
                .andExpect(jsonPath("$.errorOffset").exists())
                .andExpect(jsonPath("$.errorBlockId").exists());
    }

    @Test
    void testRender_Error_EmptyTemplate() throws Exception {
        String requestBody = """
                {
                    "templateId": "t4",
                    "templateHtml": "",
                    "templateText": ""
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_TEMPLATE"));
    }

    @Test
    void testRender_Error_NullTemplateId() throws Exception {
        String requestBody = """
                {
                    "templateId": "",
                    "templateHtml": "test"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testRender_Success_ConditionalTrue() throws Exception {
        String requestBody = """
                {
                    "templateId": "t5",
                    "templateHtml": "A{% if show %}B{% endif %}C",
                    "variables": {"show": true}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.renderedHtml").value("ABC"));
    }

    @Test
    void testRender_Error_SyntaxError() throws Exception {
        String requestBody = """
                {
                    "templateId": "t6",
                    "templateHtml": "{% if broken %}Missing endif"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("SYNTAX_ERROR"));
    }

    @Test
    void testRender_Success_HtmlEscape() throws Exception {
        String requestBody = """
                {
                    "templateId": "t7",
                    "templateHtml": "Value: {{ unsafe }}",
                    "variables": {"unsafe": "<script>x</script>"},
                    "escapeStrategy": "ESCAPE"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.renderedHtml").value("Value: &lt;script&gt;x&lt;/script&gt;"));
    }

    @Test
    void testRender_Error_RejectUnsafe() throws Exception {
        String requestBody = """
                {
                    "templateId": "t8",
                    "templateHtml": "Value: {{ unsafe }}",
                    "variables": {"unsafe": "<html>"},
                    "escapeStrategy": "REJECT"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNSAFE_CONTENT"));
    }

    @Test
    void testPreview_Success_WithWatermark() throws Exception {
        String requestBody = """
                {
                    "templateId": "p1",
                    "templateHtml": "Hello {{ name }}!",
                    "variables": {"name": "Test", "userToken": "secret123"}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.watermarks[0]").value("[PREVIEW]"))
                .andExpect(jsonPath("$.data.maskedFields[0]").value("userToken"));
    }

    @Test
    void testValidate_Success() throws Exception {
        String requestBody = """
                {
                    "templateId": "v1",
                    "templateHtml": "Hi {{ name }}!",
                    "templateText": "Text: {{ name }}"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.errors").isArray())
                .andExpect(jsonPath("$.data.errors.length()").value(0));
    }

    @Test
    void testValidate_Error_SyntaxIssue() throws Exception {
        String requestBody = """
                {
                    "templateId": "v2",
                    "templateHtml": "{% if broken %}"
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.errors[0]").exists());
    }

    @Test
    void testPolicy_Success() throws Exception {
        mockMvc.perform(get("/api/mailtemplate/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.policyVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.maxTemplateBytes").value(65536))
                .andExpect(jsonPath("$.data.maxVariables").value(512))
                .andExpect(jsonPath("$.data.maxIncludeDepth").value(5))
                .andExpect(jsonPath("$.data.maxConditionalDepth").value(10))
                .andExpect(jsonPath("$.data.maxPluralBranches").value(10))
                .andExpect(jsonPath("$.data.urlAllowlist").isArray())
                .andExpect(jsonPath("$.data.attachmentAllowlist").isArray());
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        String requestBody = """
                {
                    "templateId": "s1",
                    "templateHtml": "Test {{ x }}",
                    "variables": {"x": "value"}
                }
                """;

        var result = mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("policyVersion"));
        assertTrue(data.has("templateId"));
        assertTrue(data.has("renderedHtml"));
        assertTrue(data.has("outputBytesHtml"));
        assertTrue(data.has("renderSteps"));
    }

    @Test
    void testResponseStructure_Error() throws Exception {
        String requestBody = """
                {
                    "templateId": "e1",
                    "templateHtml": "Missing {{ missing }}"
                }
                """;

        var result = mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
    }

    @Test
    void testRender_Success_Plural() throws Exception {
        String requestBody = """
                {
                    "templateId": "pl1",
                    "templateHtml": "{% plural count %}{% case zero %}0{% case one %}1{% case other %}{{ count }}{% endplural %}",
                    "variables": {"count": 5}
                }
                """;

        mockMvc.perform(post("/api/mailtemplate/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.renderedHtml").value("5"));
    }
}
