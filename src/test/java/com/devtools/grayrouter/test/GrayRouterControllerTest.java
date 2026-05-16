package com.devtools.grayrouter.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.devtools.grayrouter.GrayRouterConfig;
import com.devtools.grayrouter.GrayRouterService;
import com.devtools.grayrouter.GrayRouterSnapshot;
import com.devtools.grayrouter.api.GrayRouterController;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.*;

@ExtendWith(MockitoExtension.class)
class GrayRouterControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;
    private GrayRouterService service;

    private static final String NAMESPACE = "api_test";
    private static final String VERSION = "v1";
    private static final String SALT = "api_test_salt";

    @InjectMocks
    private GrayRouterController controller;

    @BeforeEach
    void setUp() {
        service = new GrayRouterService();
        controller = new GrayRouterController(service);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testRouteEndpointSuccess() throws Exception {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("group_a", 6000);
        percentages.put("group_b", 4000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("payment_experiment", new GrayRouterConfig(
                "payment_experiment", NAMESPACE, VERSION, SALT,
                percentages, null, null, "group_a"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        requestBody.put("version", VERSION);
        List<Map<String, String>> items = new ArrayList<>();
        items.add(Map.of("routeKey", "payment_experiment", "stickyKey", "user_123"));
        items.add(Map.of("routeKey", "payment_experiment", "stickyKey", "user_456"));
        requestBody.put("items", items);

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.results[0].target").exists());
    }

    @Test
    void testRouteEndpointWithWhitelistPriority() throws Exception {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("control", 10000);
        percentages.put("treatment", 0);

        List<String> whitelist = List.of("beta_user_001");

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("new_ui", new GrayRouterConfig(
                "new_ui", NAMESPACE, VERSION, SALT,
                percentages, whitelist, null, "treatment"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        requestBody.put("version", VERSION);
        List<Map<String, String>> items = new ArrayList<>();
        items.add(Map.of("routeKey", "new_ui", "stickyKey", "beta_user_001"));
        items.add(Map.of("routeKey", "new_ui", "stickyKey", "normal_user"));
        requestBody.put("items", items);

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results[0].target").value("treatment"))
                .andExpect(jsonPath("$.data.results[0].reasonCode").value("WHITELIST_MATCH"))
                .andExpect(jsonPath("$.data.results[1].target").value("control"))
                .andExpect(jsonPath("$.data.results[1].reasonCode").value("PERCENTAGE_BUCKET"));
    }

    @Test
    void testRouteEndpointNullRequest() throws Exception {
        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testRouteEndpointMissingVersion() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        List<Map<String, String>> items = new ArrayList<>();
        items.add(Map.of("routeKey", "test", "stickyKey", "user1"));
        requestBody.put("items", items);

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testRouteEndpointEmptyItems() throws Exception {
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        requestBody.put("version", VERSION);
        requestBody.put("items", List.of());

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testRouteEndpointUnknownRoute() throws Exception {
        Map<String, GrayRouterConfig> routes = new HashMap<>();
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        requestBody.put("version", VERSION);
        List<Map<String, String>> items = new ArrayList<>();
        items.add(Map.of("routeKey", "nonexistent", "stickyKey", "user1"));
        requestBody.put("items", items);

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.results[0].errorCode").value("UNKNOWN_ROUTE"));
    }

    @Test
    void testRouteEndpointBoundaryPercentage() throws Exception {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("edge_case_1", 0);
        percentages.put("edge_case_2", 10000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("boundary_test", new GrayRouterConfig(
                "boundary_test", NAMESPACE, VERSION, SALT,
                percentages, null, null, "edge_case_2"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("namespace", NAMESPACE);
        requestBody.put("version", VERSION);
        List<Map<String, String>> items = new ArrayList<>();
        items.add(Map.of("routeKey", "boundary_test", "stickyKey", "any_user"));
        requestBody.put("items", items);

        mockMvc.perform(post("/api/grayrouter/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results[0].target").value("edge_case_2"));
    }
}
