package com.devtools.i18nplaceholder.test;

import static org.junit.jupiter.api.Assertions.*;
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
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class I18nPlaceholderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testResolve_Success_SimplePlaceholder() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["greeting"],
                    "arguments": {
                        "greeting": {"name": "Alice"}
                    },
                    "resources": {
                        "en": {
                            "greeting": "Hello, {name}!"
                        }
                    },
                    "resourceVersion": "1.0.0"
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resolvedMessages.greeting").value("Hello, Alice!"))
                .andExpect(jsonPath("$.data.batchSuccess").value(true))
                .andExpect(jsonPath("$.data.effectiveLocale").value(""));
    }

    @Test
    void testResolve_Success_PluralSelector() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["items"],
                    "arguments": {
                        "items": {"count": 5}
                    },
                    "resources": {
                        "en": {
                            "items": "{count, plural, one {# item} other {# items}}"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resolvedMessages.items").value("5 items"));
    }

    @Test
    void testResolve_Error_MissingKey() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["missing.key", "existing"],
                    "arguments": {},
                    "resources": {
                        "en": {
                            "existing": "I exist"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.batchSuccess").value(false))
                .andExpect(jsonPath("$.data.missingKeys[0]").value("missing.key"))
                .andExpect(jsonPath("$.data.resolvedMessages.existing").value("I exist"));
    }

    @Test
    void testResolve_Error_SyntaxError() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["bad"],
                    "arguments": {"bad": {"x": 1}},
                    "resources": {
                        "en": {
                            "bad": "{x, unknown, one {a} other {b}}"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.batchSuccess").value(false))
                .andExpect(jsonPath("$.diagnostics[0].code").value("SYNTAX_ERROR"));
    }

    @Test
    void testResolve_Error_MissingArgument() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["greeting"],
                    "arguments": {},
                    "resources": {
                        "en": {
                            "greeting": "Hello, {name}!"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.batchSuccess").value(false))
                .andExpect(jsonPath("$.diagnostics[0].code").value("MISSING_ARGUMENT"));
    }

    @Test
    void testResolve_Success_FallbackChain() throws Exception {
        String requestBody = """
                {
                    "locale": "zh-CN",
                    "keys": ["greeting", "root.msg"],
                    "arguments": {
                        "greeting": {"name": "张三"}
                    },
                    "resources": {
                        "zh": {
                            "greeting": "你好，{name}！"
                        },
                        "": {
                            "root.msg": "Root message"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resolvedMessages.greeting").value("你好，张三！"))
                .andExpect(jsonPath("$.data.resolvedMessages['root.msg']").value("Root message"));
    }

    @Test
    void testGetPolicy() throws Exception {
        mockMvc.perform(get("/api/i18nplaceholder/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.policyVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.syntaxVersion").value("i18nph-v1"))
                .andExpect(jsonPath("$.data.maxBatchKeys").value(100))
                .andExpect(jsonPath("$.data.maxMessageLength").value(10000))
                .andExpect(jsonPath("$.data.maxNestingDepth").value(10))
                .andExpect(jsonPath("$.data.supportedSelectors").isArray())
                .andExpect(jsonPath("$.data.pluralBranchKeys").isArray())
                .andExpect(jsonPath("$.data.genderBranchKeys").isArray());
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["msg"],
                    "arguments": {},
                    "resources": {
                        "en": {
                            "msg": "Hello"
                        }
                    }
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.has("diagnostics"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("effectiveLocale"));
        assertTrue(data.has("resolvedMessages"));
        assertTrue(data.has("missingKeys"));
        assertTrue(data.has("extraArguments"));
        assertTrue(data.has("policyVersion"));
        assertTrue(data.has("resourceVersion"));
        assertTrue(data.has("batchSuccess"));
    }

    @Test
    void testResolve_Success_GenderSelector() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": ["user.action"],
                    "arguments": {
                        "user.action": {"gender": "female"}
                    },
                    "resources": {
                        "en": {
                            "user.action": "{gender, gender, male {He} female {She} other {They}}"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resolvedMessages['user.action']").value("She"));
    }

    @Test
    void testResolve_EmptyKeys() throws Exception {
        String requestBody = """
                {
                    "locale": "en",
                    "keys": [],
                    "resources": {}
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.resolvedMessages").isEmpty())
                .andExpect(jsonPath("$.data.batchSuccess").value(true));
    }

    @Test
    void testResolve_Warning_EmptyLocale() throws Exception {
        String requestBody = """
                {
                    "locale": "",
                    "keys": ["msg"],
                    "arguments": {},
                    "resources": {
                        "": {
                            "msg": "Root message"
                        }
                    }
                }
                """;

        mockMvc.perform(post("/api/i18nplaceholder/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diagnostics[0].code").value("EMPTY_LOCALE_WARNING"));
    }
}
