package com.devtools.dbmigrate.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.dbmigrate.api.DbMigrateController;
import com.devtools.dbmigrate.api.DbMigrateRegisterRequest;

import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
class DbMigrateControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testValidateSuccess() throws Exception {
        DbMigrateController.DbMigrateValidateRequest request =
                new DbMigrateController.DbMigrateValidateRequest("V1.2.3__init.sql");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/dbmigrate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.version").value("1.2.3"))
                .andExpect(jsonPath("$.data.description").value("init"));
    }

    @Test
    void testValidatePathTraversal() throws Exception {
        DbMigrateController.DbMigrateValidateRequest request =
                new DbMigrateController.DbMigrateValidateRequest("../V1__escape.sql");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/dbmigrate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PATH_TRAVERSAL_DETECTED"));
    }

    @Test
    void testValidateTemplateViolation() throws Exception {
        DbMigrateController.DbMigrateValidateRequest request =
                new DbMigrateController.DbMigrateValidateRequest("invalid_script.sql");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/dbmigrate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_NAME_TEMPLATE"));
    }

    @Test
    void testValidateBatchSuccess() throws Exception {
        DbMigrateController.DbMigrateBatchValidateRequest request =
                new DbMigrateController.DbMigrateBatchValidateRequest(
                        List.of(
                                "V2__users.sql",
                                "V1__init.sql"
                        )
                );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/dbmigrate/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].version").value("1"))
                .andExpect(jsonPath("$.data[1].version").value("2"));
    }

    @Test
    void testGetTemplate() throws Exception {
        mockMvc.perform(get("/api/dbmigrate/template"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.maxPathDepth").value(3))
                .andExpect(jsonPath("$.data.maxBatchSize").value(100))
                .andExpect(jsonPath("$.data.allowedExtensions[0]").value("sql"));
    }

    @Test
    void testNullInputValidate() throws Exception {
        DbMigrateController.DbMigrateValidateRequest request =
                new DbMigrateController.DbMigrateValidateRequest(null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/dbmigrate/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }
}
