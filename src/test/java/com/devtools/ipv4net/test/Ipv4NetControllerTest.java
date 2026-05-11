package com.devtools.ipv4net.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.ipv4net.Ipv4NetRequest;

@SpringBootTest
@AutoConfigureMockMvc
class Ipv4NetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testCalculateSuccess() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, 24);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.networkAddress").value("192.168.1.0"))
                .andExpect(jsonPath("$.data.broadcastAddress").value("192.168.1.255"))
                .andExpect(jsonPath("$.data.firstUsableHost").value("192.168.1.1"))
                .andExpect(jsonPath("$.data.lastUsableHost").value("192.168.1.254"))
                .andExpect(jsonPath("$.data.totalHosts").value(256))
                .andExpect(jsonPath("$.data.usableHosts").value(254))
                .andExpect(jsonPath("$.data.isPrivateNetwork").value(true));
    }

    @Test
    void testCalculateWithNetmask() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("10.0.5.10", "255.255.0.0", null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.networkAddress").value("10.0.0.0"))
                .andExpect(jsonPath("$.data.broadcastAddress").value("10.0.255.255"))
                .andExpect(jsonPath("$.data.prefixLength").value(16));
    }

    @Test
    void testCalculateErrorInvalidIp() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("invalid-ip", null, 24);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_IP"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testCalculateErrorHostBitsAllZero() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.0", null, 24);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("HOST_BITS_ALL_ZERO"));
    }

    @Test
    void testCalculateErrorInvalidPrefix() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, 33);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PREFIX"));
    }

    @Test
    void testCalculateErrorNonContinuousNetmask() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", "255.255.0.255", null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NON_CONTINUOUS_NETMASK"));
    }

    @Test
    void testCalculateSlash32() throws Exception {
        Ipv4NetRequest request = new Ipv4NetRequest("8.8.8.8", null, 32);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ipv4net/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.networkAddress").value("8.8.8.8"))
                .andExpect(jsonPath("$.data.totalHosts").value(1));
    }
}
