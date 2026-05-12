package com.devtools.unitconv.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.unitconv.UnitConvApiRequest;

@SpringBootTest
@AutoConfigureMockMvc
class UnitConvControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testConvertSiDecimalSuccess() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1",
                "GB",
                "MB",
                "HALF_UP",
                2
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.formattedValue").value("1000"))
                .andExpect(jsonPath("$.data.sourceUnitCanonical").value("GB"))
                .andExpect(jsonPath("$.data.targetUnitCanonical").value("MB"));
    }

    @Test
    void testConvertIecBinarySuccess() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1",
                "GiB",
                "MiB",
                "HALF_UP",
                2
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.formattedValue").value("1024"))
                .andExpect(jsonPath("$.data.sourceUnitCanonical").value("GiB"))
                .andExpect(jsonPath("$.data.targetUnitCanonical").value("MiB"));
    }

    @Test
    void testErrorInvalidUnit() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1",
                "INVALID_UNIT",
                "MB",
                "HALF_UP",
                2
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_UNIT"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testErrorNullValue() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                null,
                "GB",
                "MB",
                "HALF_UP",
                2
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testErrorBitToByteForbidden() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "8",
                "b",
                "B",
                "HALF_UP",
                2
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_UNIT"));
    }

    @Test
    void testSiToIecCrossConversion() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1",
                "GB",
                "GiB",
                "HALF_UP",
                6
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.formattedValue").exists());
    }

    @Test
    void testDifferentRoundingModes() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1.5",
                "GB",
                "MB",
                "FLOOR",
                0
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.formattedValue").value("1500"));
    }

    @Test
    void testDefaultRoundingModeAndDecimalPlaces() throws Exception {
        UnitConvApiRequest request = new UnitConvApiRequest(
                "1",
                "GB",
                "MB",
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/unitconv/convert")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.formattedValue").value("1000"));
    }
}
