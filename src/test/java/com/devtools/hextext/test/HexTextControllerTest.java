package com.devtools.hextext.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.hextext.HexTextEncodeRequest;
import com.devtools.hextext.HexTextDecodeRequest;

@SpringBootTest
@AutoConfigureMockMvc
class HexTextControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testEncodeSuccess() throws Exception {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("Hello");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/encode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("48656c6c6f"))
                .andExpect(jsonPath("$.data.inputBytes").value(5))
                .andExpect(jsonPath("$.data.outputBytes").value(10))
                .andExpect(jsonPath("$.data.mode").value("ENCODE"));
    }

    @Test
    void testEncodeWithOptions() throws Exception {
        HexTextEncodeRequest request = new HexTextEncodeRequest("Hello", "SPACE", "UPPER", null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/encode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("48 65 6C 6C 6F"));
    }

    @Test
    void testDecodeSuccess() throws Exception {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6c6f");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("Hello"))
                .andExpect(jsonPath("$.data.mode").value("DECODE"));
    }

    @Test
    void testDecodeWithSeparator() throws Exception {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48-65-6c-6c-6f",
                "HYPHEN",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("Hello"));
    }

    @Test
    void testEncodeErrorEmptyInput() throws Exception {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/encode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testDecodeErrorInvalidHexChar() throws Exception {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6g6f");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_HEX_CHAR"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testDecodeErrorOddLength() throws Exception {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6c6");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ODD_LENGTH_REJECTED"));
    }

    @Test
    void testDecodeErrorInvalidUtf8() throws Exception {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("e4bda080");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UTF8_DECODE_FAILED"));
    }

    @Test
    void testEncodeUtf8Chinese() throws Exception {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("你好");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/encode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("e4bda0e5a5bd"));
    }

    @Test
    void testDecodeUtf8Chinese() throws Exception {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("e4bda0e5a5bd");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/hextext/decode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value("你好"));
    }
}
