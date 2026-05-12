package com.devtools.sensword.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.sensword.SensWordApiRequest;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class SensWordControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testDetectSuccessWithHit() throws Exception {
        SensWordApiRequest request = new SensWordApiRequest(
                "这里有敏感词一需要检测",
                "v1",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/sensword/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hasHit").value(true))
                .andExpect(jsonPath("$.data.hits[0].matchedText").exists());
    }

    @Test
    void testDetectSuccessNoHit() throws Exception {
        SensWordApiRequest request = new SensWordApiRequest(
                "这是完全正常的文本内容",
                "v1",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/sensword/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hasHit").value(false));
    }

    @Test
    void testReplaceSuccessWithCharacterMode() throws Exception {
        SensWordApiRequest request = new SensWordApiRequest(
                "这里有敏感词一需要替换",
                "v1",
                "CHARACTER",
                '*',
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/sensword/replace")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.hasHit").value(true))
                .andExpect(jsonPath("$.data.replacedText").exists());
    }

    @Test
    void testErrorEmptyText() throws Exception {
        SensWordApiRequest request = new SensWordApiRequest(
                "",
                "v1",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/sensword/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_TEXT"));
    }

    @Test
    void testErrorNullRequestBody() throws Exception {
        mockMvc.perform(post("/api/sensword/detect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void testReplaceWithTemplateMode() throws Exception {
        SensWordApiRequest request = new SensWordApiRequest(
                "这里有敏感词一",
                "v1",
                "TEMPLATE",
                null,
                "[HIDDEN]"
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/sensword/replace")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.replacedText").value("这里有[HIDDEN]"));
    }
}
