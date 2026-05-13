package com.devtools.cfghot.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.devtools.cfghot.CfgHotService;
import com.devtools.cfghot.api.CfgHotApiRequest;
import com.devtools.cfghot.fs.InMemoryFileSystem;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
class CfgHotControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CfgHotService cfgHotService;

    private static final Path ROOT_PATH = Path.of("/tmp/cfghot-test");
    private static final String ROOT_PATH_STR = "/tmp/cfghot-test";

    @BeforeEach
    void setUp() {
    }

    @Test
    void testRegisterSuccess() throws Exception {
        InMemoryFileSystem fs = new InMemoryFileSystem();
        fs.createDirectory(ROOT_PATH);
        fs.write(ROOT_PATH.resolve("app.json"),
                "{\"name\":\"test\",\"version\":\"1.0\"}".getBytes(StandardCharsets.UTF_8));

        CfgHotApiRequest request = new CfgHotApiRequest(
                "http-test-reg-1",
                "/tmp/cfghot-test",
                "app.json",
                List.of(".json", ".yaml"),
                300L,
                1024 * 1024,
                64,
                3,
                500L
        );

        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cfghot/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.registrationId").value("http-test-reg-1"));
    }

    @Test
    void testRegisterNullInput() throws Exception {
        mockMvc.perform(post("/api/cfghot/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testRegisterNullRequest() throws Exception {
        mockMvc.perform(post("/api/cfghot/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void testRegisterMissingRegistrationId() throws Exception {
        CfgHotApiRequest request = new CfgHotApiRequest(
                null,
                "/tmp/cfghot-test",
                "app.json",
                List.of(".json"),
                300L,
                1024 * 1024,
                64,
                3,
                500L
        );

        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cfghot/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testGetRegistrations() throws Exception {
        mockMvc.perform(get("/api/cfghot/registrations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testUnregister() throws Exception {
        mockMvc.perform(delete("/api/cfghot/unregister/some-id"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));
    }
}
