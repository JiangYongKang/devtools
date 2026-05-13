package com.devtools.pagecursor.test;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class PageCursorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testOffsetPaginationSuccessFirstPage() throws Exception {
        String requestBody = """
                {
                    "page": 0,
                    "size": 3,
                    "includeTotal": true
                }
                """;

        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.total").value(10))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").exists());
    }

    @Test
    void testCursorPaginationRoundTrip() throws Exception {
        String firstRequest = """
                {
                    "size": 3,
                    "includeTotal": true
                }
                """;

        String firstResponse = mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").exists())
                .andReturn().getResponse().getContentAsString();

        String nextCursor = extractJsonString(firstResponse, "$.nextCursor");
        assertNotNull(nextCursor);

        String secondRequest = """
                {
                    "size": 3,
                    "cursor": "%s"
                }
                """.formatted(nextCursor);

        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.page").doesNotExist());
    }

    @Test
    void testInvalidCursorReturnsError() throws Exception {
        String requestBody = """
                {
                    "size": 10,
                    "cursor": "not-a-valid-cursor-12345!!"
                }
                """;

        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CURSOR"))
                .andExpect(jsonPath("$.errorMessage").exists())
                .andExpect(jsonPath("$.maxPageSize").value(100))
                .andExpect(jsonPath("$.maxCursorBytes").value(2048))
                .andExpect(jsonPath("$.items").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void testPageSizeExceededReturnsError() throws Exception {
        String requestBody = """
                {
                    "page": 0,
                    "size": 500
                }
                """;

        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PAGE_SIZE_EXCEEDED"))
                .andExpect(jsonPath("$.detail").value(500))
                .andExpect(jsonPath("$.maxPageSize").value(100));
    }

    @Test
    void testEmptyPageReturnsNoNextCursor() throws Exception {
        String requestBody = """
                {
                    "page": 100,
                    "size": 10
                }
                """;

        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void testTotalIsOptional() throws Exception {
        String withoutTotal = """
                {
                    "page": 0,
                    "size": 5
                }
                """;
        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withoutTotal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.total").doesNotExist());

        String withTotal = """
                {
                    "page": 0,
                    "size": 5,
                    "includeTotal": true
                }
                """;
        mockMvc.perform(post("/api/pagecursor/demo/list")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withTotal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.total").value(10));
    }

    private String extractJsonString(String json, String path) {
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
            String[] segments = path.replace("$.", "").split("\\.");
            for (String seg : segments) {
                node = node.path(seg);
            }
            return node.asText();
        } catch (Exception e) {
            return null;
        }
    }
}
