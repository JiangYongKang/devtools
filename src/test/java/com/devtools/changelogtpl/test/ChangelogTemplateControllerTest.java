package com.devtools.changelogtpl.test;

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
class ChangelogTemplateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void testRenderSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "Release ${version} (${releaseDate})\n${items:feature}- ${item.content}\n${/items}");
        requestJson.put("version", "v1.0.0");
        requestJson.put("releaseDate", "2024-01-15");

        ArrayNode itemsArray = requestJson.putArray("items");
        ObjectNode item1 = objectMapper.createObjectNode();
        item1.put("category", "feature");
        item1.put("content", "New authentication system");
        itemsArray.add(item1);
        ObjectNode item2 = objectMapper.createObjectNode();
        item2.put("category", "feature");
        item2.put("content", "Performance improvements");
        itemsArray.add(item2);

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.output").exists())
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("Release v1.0.0")))
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("New authentication system")))
                .andExpect(jsonPath("$.itemCount").value(2))
                .andExpect(jsonPath("$.outputBytes").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.templateVersion").exists());
    }

    @Test
    void testRenderUnknownPlaceholderError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "Version: ${version}, Project: ${unknownProject}");
        requestJson.put("version", "v1.0.0");
        requestJson.put("releaseDate", "2024-01-15");

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNKNOWN_PLACEHOLDER"))
                .andExpect(jsonPath("$.placeholderName").value("unknownProject"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testRenderEmptyTemplateError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "   ");
        requestJson.put("version", "v1.0.0");

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_TEMPLATE"));
    }

    @Test
    void testRenderTooManyItemsError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "${items:feature}${item.content}\n${/items}");
        requestJson.put("version", "v1.0.0");
        requestJson.put("maxItemCount", 2);

        ArrayNode itemsArray = requestJson.putArray("items");
        for (int i = 0; i < 3; i++) {
            ObjectNode item = objectMapper.createObjectNode();
            item.put("category", "feature");
            item.put("content", "Item " + i);
            itemsArray.add(item);
        }

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_ITEMS"))
                .andExpect(jsonPath("$.actualSize").value(3))
                .andExpect(jsonPath("$.maxSize").value(2));
    }

    @Test
    void testRenderCircularReferenceError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "Value: ${a}");

        ObjectNode values = requestJson.putObject("values");
        values.put("a", "${b}");
        values.put("b", "${a}");

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CIRCULAR_REFERENCE"))
                .andExpect(jsonPath("$.placeholderName").exists());
    }

    @Test
    void testRenderMultipleCategoriesSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", """
                ## Features
                ${items:feature}${item.number}. ${item.content}
                ${/items}
                ## Fixes
                ${items:fix}${item.number}. ${item.content}
                ${/items}""");
        requestJson.put("version", "v2.0.0");
        requestJson.put("autoNumber", true);

        ArrayNode itemsArray = requestJson.putArray("items");

        ObjectNode feature1 = objectMapper.createObjectNode();
        feature1.put("category", "feature");
        feature1.put("content", "New UI");
        itemsArray.add(feature1);

        ObjectNode fix1 = objectMapper.createObjectNode();
        fix1.put("category", "fix");
        fix1.put("content", "Crash on startup");
        itemsArray.add(fix1);

        ObjectNode feature2 = objectMapper.createObjectNode();
        feature2.put("category", "feature");
        feature2.put("content", "Export functionality");
        itemsArray.add(feature2);

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("1. New UI")))
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("2. Export functionality")))
                .andExpect(jsonPath("$.output").value(org.hamcrest.Matchers.containsString("1. Crash on startup")))
                .andExpect(jsonPath("$.itemCount").value(3));
    }

    @Test
    void testRenderOutputTooLargeError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "${items:feature}${item.content}\n${/items}");
        requestJson.put("version", "v1.0.0");
        requestJson.put("maxOutputBytes", 100);

        ArrayNode itemsArray = requestJson.putArray("items");
        ObjectNode item = objectMapper.createObjectNode();
        item.put("category", "feature");
        item.put("content", "X".repeat(200));
        itemsArray.add(item);

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("OUTPUT_TOO_LARGE"))
                .andExpect(jsonPath("$.maxSize").value(100));
    }

    @Test
    void testResponseFieldContractSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "Hello ${name}");
        requestJson.putObject("values").put("name", "World");

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.output").value("Hello World"))
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.outputBytes").isNumber())
                .andExpect(jsonPath("$.templateVersion").isString())
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void testResponseFieldContractError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("template", "Hello ${missing}");

        mockMvc.perform(post("/api/changelogtpl/render")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNKNOWN_PLACEHOLDER"))
                .andExpect(jsonPath("$.errorMessage").isString())
                .andExpect(jsonPath("$.placeholderName").value("missing"))
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }
}
