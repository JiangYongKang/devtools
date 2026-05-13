package com.devtools.maskjson.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

@SpringBootTest
@AutoConfigureMockMvc
class MaskJsonControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void testMaskNestedFieldSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        
        ObjectNode input = requestJson.putObject("inputJson");
        input.put("userId", "U001");
        ObjectNode profile = input.putObject("profile");
        profile.put("phone", "13900139000");
        profile.put("email", "test@example.com");

        ArrayNode rules = requestJson.putArray("rules");
        ObjectNode rule = rules.addObject();
        rule.put("keyName", "phone");
        rule.put("pathPattern", "profile");
        rule.put("strategy", "KEEP_PREFIX_SUFFIX");
        rule.put("prefixLength", 3);
        rule.put("suffixLength", 4);

        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.maskedJsonString").value(
                        org.hamcrest.Matchers.containsString("\"phone\":\"139****9000\"")))
                .andExpect(jsonPath("$.maskedFieldCount").value(1))
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void testRuleConflictError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        
        ObjectNode input = requestJson.putObject("inputJson");
        input.put("phone", "13900139000");

        ArrayNode rules = requestJson.putArray("rules");
        
        ObjectNode rule1 = rules.addObject();
        rule1.put("keyName", "phone");
        rule1.put("strategy", "KEEP_PREFIX_SUFFIX");

        ObjectNode rule2 = rules.addObject();
        rule2.put("keyName", "phone");
        rule2.put("strategy", "FULL_MASK");

        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("RULE_CONFLICT"))
                .andExpect(jsonPath("$.conflictingKey").value("phone"))
                .andExpect(jsonPath("$.firstRule").exists())
                .andExpect(jsonPath("$.secondRule").exists());
    }

    @Test
    void testNullInputError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        ArrayNode rules = requestJson.putArray("rules");
        
        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testDepthExceededError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        
        ObjectNode level4 = objectMapper.createObjectNode();
        level4.put("deep", "value");
        ObjectNode level3 = objectMapper.createObjectNode();
        level3.set("level4", level4);
        ObjectNode level2 = objectMapper.createObjectNode();
        level2.set("level3", level3);
        ObjectNode level1 = objectMapper.createObjectNode();
        level1.set("level2", level2);
        ObjectNode input = objectMapper.createObjectNode();
        input.set("level1", level1);
        
        requestJson.set("inputJson", input);
        requestJson.put("maxDepth", 2);

        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DEPTH_EXCEEDED"))
                .andExpect(jsonPath("$.actualDepth").value(3))
                .andExpect(jsonPath("$.maxDepth").value(2));
    }

    @Test
    void testInputTooLargeError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        
        ObjectNode input = requestJson.putObject("inputJson");
        String largeValue = "abcdefghij".repeat(100);
        input.put("largeField", largeValue);
        requestJson.put("maxInputSizeBytes", 100);

        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INPUT_TOO_LARGE"))
                .andExpect(jsonPath("$.actualSize").exists())
                .andExpect(jsonPath("$.maxSize").value(100));
    }

    @Test
    void testWhitelistWithRules() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        
        ObjectNode input = requestJson.putObject("inputJson");
        input.put("userId", "U001");
        input.put("phone", "13900139000");
        input.put("deviceId", "device-xyz");

        ArrayNode rules = requestJson.putArray("rules");
        ObjectNode rule1 = rules.addObject();
        rule1.put("keyName", "phone");
        rule1.put("strategy", "FULL_MASK");
        
        ObjectNode rule2 = rules.addObject();
        rule2.put("keyName", "deviceId");
        rule2.put("strategy", "IRREVERSIBLE_HASH");
        rule2.put("salt", "test-salt");
        rule2.put("irreversible", true);

        ArrayNode whitelist = requestJson.putArray("whitelist");
        whitelist.add("phone");

        mockMvc.perform(post("/api/maskjson/mask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.maskedJsonString").value(
                        org.hamcrest.Matchers.containsString("\"phone\":\"13900139000\"")))
                .andExpect(jsonPath("$.maskedFieldCount").value(1));
    }
}
