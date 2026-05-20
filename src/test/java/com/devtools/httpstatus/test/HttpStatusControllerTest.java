package com.devtools.httpstatus.test;

import com.devtools.httpstatus.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(HttpStatusController.class)
@Import(HttpStatusService.class)
class HttpStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGetByCode_Success() throws Exception {
        mockMvc.perform(get("/api/http-status/code/200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.reasonPhrase").value("OK"));
    }

    @Test
    void testGetByCode_NotFound() throws Exception {
        mockMvc.perform(get("/api/http-status/code/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.registered").value(false));
    }

    @Test
    void testGetByCategory() throws Exception {
        mockMvc.perform(get("/api/http-status/category/CLIENT_ERROR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void testSearch() throws Exception {
        mockMvc.perform(get("/api/http-status/search").param("keyword", "error"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    void testBatchLookup() throws Exception {
        mockMvc.perform(post("/api/http-status/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[200, 404, 999]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].isRegistered").value(true))
                .andExpect(jsonPath("$[1].isRegistered").value(true))
                .andExpect(jsonPath("$[2].isRegistered").value(false))
                .andExpect(jsonPath("$[2].unregisteredMarker").value("UNREGISTERED"));
    }

    @Test
    void testRegisterCustomCode_Success() throws Exception {
        String body = "[{\"code\":599,\"reasonPhrase\":\"Custom Error\",\"category\":\"CUSTOM\",\"isIanaRegistered\":false,\"aliases\":[],\"i18nMessages\":{},\"confidenceLevel\":0.8,\"operatorHint\":\"Custom operator hint\",\"version\":1}]";
        mockMvc.perform(post("/api/http-status/register")
                        .param("failOnConflict", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.addedCount").value(1));
    }

    @Test
    void testRegisterCustomCode_Conflict() throws Exception {
        String body = "[{\"code\":200,\"reasonPhrase\":\"Custom OK\",\"category\":\"CUSTOM\",\"isIanaRegistered\":false,\"aliases\":[],\"i18nMessages\":{},\"confidenceLevel\":0.8,\"operatorHint\":\"Custom operator hint\",\"version\":1}]";
        mockMvc.perform(post("/api/http-status/register")
                        .param("failOnConflict", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.conflictCount").value(1));
    }

    @Test
    void testExport() throws Exception {
        mockMvc.perform(get("/api/http-status/export")
                        .param("limit", "10")
                        .param("offset", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries").isArray())
                .andExpect(jsonPath("$.totalCount").exists());
    }

    @Test
    void testGetVersion() throws Exception {
        mockMvc.perform(get("/api/http-status/version"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").exists());
    }
}
