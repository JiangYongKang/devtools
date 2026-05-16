package com.devtools.nestedpath.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
class NestedPathControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    private ObjectNode createTestRoot() {
        ObjectNode root = objectMapper.createObjectNode();
        ObjectNode data = root.putObject("data");
        ObjectNode profile = data.putObject("profile");
        profile.put("age", 30);
        profile.put("name", "Alice");
        ObjectNode contact = profile.putObject("contact");
        contact.put("phone", "13800138000");
        ArrayNode addresses = contact.putArray("addresses");
        ObjectNode addr1 = addresses.addObject();
        addr1.put("city", "Beijing");
        addr1.put("zip", "100000");
        ObjectNode addr2 = addresses.addObject();
        addr2.put("city", "Shanghai");
        addr2.put("zip", "200000");
        ArrayNode items = root.putArray("items");
        items.add("a");
        items.add("b");
        items.add("c");
        root.put("count", 42);
        return root;
    }

    @Test
    void testReadSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.contact.addresses[0].city");
        requestJson.put("accessMode", "MUTABLE_COPY");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("Beijing"))
                .andExpect(jsonPath("$.pathVersion").value("1.0.0"));
    }

    @Test
    void testReadTypeMismatchError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "count.nested");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TYPE_MISMATCH"))
                .andExpect(jsonPath("$.path").value("count.nested"))
                .andExpect(jsonPath("$.expected").value("Map"));
    }

    @Test
    void testReadPathMissingError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.nonexistent");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PATH_MISSING"));
    }

    @Test
    void testReadArrayIndexOutOfBoundsError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "items[10]");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ARRAY_INDEX_OUT_OF_BOUNDS"))
                .andExpect(jsonPath("$.expected").value(3))
                .andExpect(jsonPath("$.actual").value(10));
    }

    @Test
    void testReadSensitivePathDeniedError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        ObjectNode root = objectMapper.createObjectNode();
        root.put("user", "test");
        requestJson.set("root", root);
        requestJson.put("path", "user.profile");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SENSITIVE_PATH_DENIED"));
    }

    @Test
    void testReadInvalidPathSyntaxError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", ".invalid");

        mockMvc.perform(post("/api/nestedpath/read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PATH_SYNTAX"));
    }

    @Test
    void testWriteSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.age");
        requestJson.put("newValue", 35);

        mockMvc.perform(post("/api/nestedpath/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.data.profile.age").value(35))
                .andExpect(jsonPath("$.pathVersion").value("1.0.0"));
    }

    @Test
    void testWriteNullRootError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.putNull("root");
        requestJson.put("path", "data");

        mockMvc.perform(post("/api/nestedpath/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testCasWriteSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.age");
        requestJson.put("expectedValue", 30);
        requestJson.put("newValue", 35);

        mockMvc.perform(post("/api/nestedpath/casWrite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.data.profile.age").value(35));
    }

    @Test
    void testCasWriteExpectationMismatchError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.age");
        requestJson.put("expectedValue", 99);
        requestJson.put("newValue", 35);

        mockMvc.perform(post("/api/nestedpath/casWrite")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CAS_EXPECTATION_MISMATCH"))
                .andExpect(jsonPath("$.expected").value(99))
                .andExpect(jsonPath("$.actual").value(30));
    }

    @Test
    void testDeleteSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        requestJson.put("path", "data.profile.age");

        mockMvc.perform(post("/api/nestedpath/delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.data.profile.age").doesNotExist());
    }

    @Test
    void testBatchSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        ArrayNode operations = requestJson.putArray("operations");
        
        ObjectNode op1 = operations.addObject();
        op1.put("type", "READ");
        op1.put("path", "data.profile.age");
        
        ObjectNode op2 = operations.addObject();
        op2.put("type", "READ");
        op2.put("path", "items[0]");
        
        requestJson.put("failFast", false);

        mockMvc.perform(post("/api/nestedpath/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.failureCount").value(0))
                .andExpect(jsonPath("$.results[0].result").value(30))
                .andExpect(jsonPath("$.results[1].result").value("a"));
    }

    @Test
    void testBatchWithFailure() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.set("root", createTestRoot());
        ArrayNode operations = requestJson.putArray("operations");
        
        ObjectNode op1 = operations.addObject();
        op1.put("type", "READ");
        op1.put("path", "data.profile.age");
        
        ObjectNode op2 = operations.addObject();
        op2.put("type", "READ");
        op2.put("path", "nonexistent");
        
        ObjectNode op3 = operations.addObject();
        op3.put("type", "READ");
        op3.put("path", "count");
        
        requestJson.put("failFast", false);

        mockMvc.perform(post("/api/nestedpath/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.totalCount").value(3))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.failureCount").value(1))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(false))
                .andExpect(jsonPath("$.results[1].errorCode").value("PATH_MISSING"))
                .andExpect(jsonPath("$.results[2].success").value(true));
    }

    @Test
    void testBatchSizeExceededError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        ObjectNode root = objectMapper.createObjectNode();
        root.put("count", 1);
        requestJson.set("root", root);
        ArrayNode operations = requestJson.putArray("operations");
        
        for (int i = 0; i < 101; i++) {
            ObjectNode op = operations.addObject();
            op.put("type", "READ");
            op.put("path", "count");
        }

        mockMvc.perform(post("/api/nestedpath/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }
}
