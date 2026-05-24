package com.devtools.tfdiag.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.tfdiag.TfDiagApiRequest;
import com.devtools.tfdiag.TfDiagController;
import com.devtools.tfdiag.TfDiagService;
import com.fasterxml.jackson.databind.ObjectMapper;

@WebMvcTest(TfDiagController.class)
@Import(TfDiagService.class)
class TfDiagControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String URL = "/api/tf-diag/analyze";
    private static final String BATCH_URL = "/api/tf-diag/analyze/batch";

    @Test
    void testAnalyzeResourceChainSuccess() throws Exception {
        String hcl = """
            resource "aws_vpc" "main" {
              cidr_block = "10.0.0.0/16"
            }
            resource "aws_subnet" "private" {
              vpc_id = aws_vpc.main.id
            }
            resource "aws_instance" "web" {
              subnet_id = aws_subnet.private.id
            }
            """;

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-001", hcl, false, false, true, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value("api-test-001"))
                .andExpect(jsonPath("$.resourceCount").value(3))
                .andExpect(jsonPath("$.edgeCount").value(2))
                .andExpect(jsonPath("$.hasCycle").value(false))
                .andExpect(jsonPath("$.hasUnresolved").value(false))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dotGraph").exists());
    }

    @Test
    void testAnalyzeCycleDetection() throws Exception {
        String hcl = """
            resource "aws_security_group" "a" {
              depends_on = [aws_security_group.b]
            }
            resource "aws_security_group" "b" {
              depends_on = [aws_security_group.a]
            }
            """;

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-002", hcl, false, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasCycle").value(true))
                .andExpect(jsonPath("$.cycleWitnesses.length()").value(1))
                .andExpect(jsonPath("$.cycleWitnesses[0].cycle.length()").value(3));
    }

    @Test
    void testAnalyzeFailOnCycle() throws Exception {
        String hcl = """
            resource "aws_sns_topic" "a" {
              depends_on = [aws_sns_topic.b]
            }
            resource "aws_sns_topic" "b" {
              depends_on = [aws_sns_topic.a]
            }
            """;

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-003", hcl, true, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("CYCLE_DETECTED"));
    }

    @Test
    void testAnalyzeUnresolvedReference() throws Exception {
        String hcl = "resource \"aws_instance\" \"web\" { subnet_id = aws_subnet.missing.id }";

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-004", hcl, false, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnresolved").value(true))
                .andExpect(jsonPath("$.unresolvedReferences.length()").value(1))
                .andExpect(jsonPath("$.unresolvedReferences[0].reference").value("aws_subnet.missing.id"));
    }

    @Test
    void testAnalyzeFailOnUnresolved() throws Exception {
        String hcl = "resource \"aws_instance\" \"web\" { subnet_id = aws_subnet.missing.id }";

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-005", hcl, false, true, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNRESOLVED_REFERENCE"));
    }

    @Test
    void testAnalyzeNullRequest() throws Exception {
        String body = "null";
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    @Test
    void testAnalyzeNullHclContent() throws Exception {
        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-006", null, false, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    @Test
    void testBatchAnalysisWithPartialFailures() throws Exception {
        String validHcl = "resource \"aws_s3_bucket\" \"data\" { }";
        String unresolvedHcl = "resource \"aws_instance\" \"web\" { subnet_id = aws_subnet.missing.id }";

        List<TfDiagApiRequest> items = new ArrayList<>();
        items.add(new TfDiagApiRequest("batch-001", validHcl, false, true, false, null));
        items.add(null);
        items.add(new TfDiagApiRequest("batch-003", unresolvedHcl, false, true, false, null));
        items.add(new TfDiagApiRequest("batch-004", validHcl, false, false, false, null));

        Map<String, Object> bodyMap = new HashMap<>();
        bodyMap.put("items", items);
        String body = mapper.writeValueAsString(bodyMap);

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(4))
                .andExpect(jsonPath("$.results[0].resourceCount").value(1))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.results[2]").doesNotExist())
                .andExpect(jsonPath("$.results[3].resourceCount").value(1))
                .andExpect(jsonPath("$.partialFailures.length()").value(2))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[1].index").value(2));
    }

    @Test
    void testBatchNullRequest() throws Exception {
        String body = "null";
        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_FORMAT"));
    }

    @Test
    void testParserVersion() throws Exception {
        String hcl = "resource \"aws_s3_bucket\" \"test\" { }";

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-007", hcl, false, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parserVersion").value("tfdiag-parser-v1.0.0"));
    }

    @Test
    void testEdgesSortedDeterministically() throws Exception {
        String hcl = """
            resource "aws_vpc" "main" { }
            resource "aws_subnet" "a" { vpc_id = aws_vpc.main.id }
            resource "aws_subnet" "b" { vpc_id = aws_vpc.main.id }
            resource "aws_subnet" "c" { vpc_id = aws_vpc.main.id }
            """;

        TfDiagApiRequest req = new TfDiagApiRequest(
                "api-test-008", hcl, false, false, false, null);
        String body = mapper.writeValueAsString(req);

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edges.length()").value(3))
                .andExpect(jsonPath("$.edges[0].from").value("aws_subnet.a"))
                .andExpect(jsonPath("$.edges[1].from").value("aws_subnet.b"))
                .andExpect(jsonPath("$.edges[2].from").value("aws_subnet.c"));
    }
}
