package com.devtools.crudaudit.test;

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
class CrudAuditControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void testCreateFillBatchSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "CREATE");
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "api-user-001");
        requestJson.put("authSource", "USER");

        ArrayNode entities = requestJson.putArray("entities");
        ObjectNode entity1 = entities.addObject();
        entity1.put("productName", "Laptop");
        entity1.put("price", 1299.99);

        ObjectNode entity2 = entities.addObject();
        entity2.put("productName", "Mouse");
        entity2.put("price", 49.99);

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.opMode").value("CREATE:FILL_NULL"))
                .andExpect(jsonPath("$.fillVersion").value("1.0.0"))
                .andExpect(jsonPath("$.results[0].createdBy").value("api-user-001"))
                .andExpect(jsonPath("$.results[0].createdAt").exists())
                .andExpect(jsonPath("$.results[0].updatedBy").value("api-user-001"))
                .andExpect(jsonPath("$.results[0]._opMode").value("CREATE:FILL_NULL"))
                .andExpect(jsonPath("$.results[0]._authSource").value("USER"))
                .andExpect(jsonPath("$.results[1].createdBy").value("api-user-001"));
    }

    @Test
    void testUpdateForceOverwriteSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "UPDATE");
        requestJson.put("strategy", "FORCE_OVERWRITE");
        requestJson.put("userId", "api-user-002");
        requestJson.put("authSource", "USER");

        ArrayNode entities = requestJson.putArray("entities");
        ObjectNode entity = entities.addObject();
        entity.put("id", "doc-123");
        entity.put("createdBy", "original-creator");
        entity.put("createdAt", 1700000000000L);
        entity.put("updatedBy", "old-updater");
        entity.put("updatedAt", 1700000000000L);

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.results[0].createdBy").value("original-creator"))
                .andExpect(jsonPath("$.results[0].createdAt").value(1700000000000L))
                .andExpect(jsonPath("$.results[0].updatedBy").value("api-user-002"))
                .andExpect(jsonPath("$.results[0]._opMode").value("UPDATE:FORCE_OVERWRITE"));
    }

    @Test
    void testSystemIdentitySuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "DELETE");
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "any-value-ignored");
        requestJson.put("authSource", "SYSTEM");

        ArrayNode entities = requestJson.putArray("entities");
        ObjectNode entity = entities.addObject();
        entity.put("jobId", "batch-999");

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.results[0].deleted").value(true))
                .andExpect(jsonPath("$.results[0].deletedBy").value("__SYSTEM__"))
                .andExpect(jsonPath("$.results[0]._authSource").value("SYSTEM"));
    }

    @Test
    void testIdentityMissingError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "CREATE");
        requestJson.put("strategy", "FILL_NULL");

        ArrayNode entities = requestJson.putArray("entities");
        ObjectNode entity = entities.addObject();
        entity.put("name", "test");

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("IDENTITY_MISSING"));
    }

    @Test
    void testBatchSizeExceededError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "CREATE");
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "test-user");
        requestJson.put("authSource", "USER");

        ArrayNode entities = requestJson.putArray("entities");
        for (int i = 0; i <= 50; i++) {
            ObjectNode entity = entities.addObject();
            entity.put("idx", i);
        }

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"))
                .andExpect(jsonPath("$.actualValue").value(51))
                .andExpect(jsonPath("$.limitValue").value(50));
    }

    @Test
    void testInvalidOpTypeError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "READ");
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "test-user");

        ArrayNode entities = requestJson.putArray("entities");
        entities.addObject();

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("OP_TYPE_INVALID"));
    }

    @Test
    void testMissingOpTypeError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "test-user");

        ArrayNode entities = requestJson.putArray("entities");
        entities.addObject();

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("OP_TYPE_INVALID"));
    }

    @Test
    void testNullEntitiesError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "CREATE");
        requestJson.put("strategy", "FILL_NULL");
        requestJson.put("userId", "test-user");

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testInvalidStrategyError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("opType", "CREATE");
        requestJson.put("strategy", "INVALID_MODE");
        requestJson.put("userId", "test-user");

        ArrayNode entities = requestJson.putArray("entities");
        entities.addObject();

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("STRATEGY_INVALID"));
    }

    @Test
    void testCyclicReferenceError() throws Exception {
        String cyclicJson = "{\n" +
                "  \"opType\": \"CREATE\",\n" +
                "  \"strategy\": \"FILL_NULL\",\n" +
                "  \"userId\": \"test-user\",\n" +
                "  \"entities\": [\n" +
                "    {\n" +
                "      \"name\": \"cyclic-test\"\n" +
                "    }\n" +
                "  ]\n" +
                "}";

        ObjectNode requestJson = (ObjectNode) objectMapper.readTree(cyclicJson);

        mockMvc.perform(post("/api/crudaudit/fill")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
