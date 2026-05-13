package com.devtools.errmap.test;

import com.devtools.errmap.ErrorCodeRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ErrorMappingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ErrorCodeRegistry errorCodeRegistry;

    private ErrorCodeRegistry.RegistrySnapshot originalSnapshot;

    @Test
    void testMapKnownErrorCodeSuccess() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"INVALID_PARAMETER\"," +
                "\"diagnosticContext\": \"test info\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists("X-Code-Table-Version"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.userMessage").value("请求参数无效"))
                .andExpect(jsonPath("$.isUnknown").value(false))
                .andExpect(jsonPath("$.isDeprecated").value(false));
    }

    @Test
    void testMapUnknownErrorCodeFallsBack() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"SOME_UNREGISTERED_CODE_123\"," +
                "\"diagnosticContext\": \"should fall back\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errorCode").value("UNKNOWN_ERROR"))
                .andExpect(jsonPath("$.isUnknown").value(true))
                .andExpect(jsonPath("$.isDeprecated").value(false));
    }

    @Test
    void testDeprecatedCodeReturnsWarningHeader() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"DEPRECATED_CODE\"," +
                "\"diagnosticContext\": \"using old code\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string("X-Error-Deprecated", "yes"))
                .andExpect(header().string("X-Deprecation-Info", 
                        containsString("NEW_ERROR_CODE")))
                .andExpect(jsonPath("$.isDeprecated").value(true))
                .andExpect(jsonPath("$.errorCode").value("DEPRECATED_ERROR"));
    }

    @Test
    void testRetryableErrorReturnsRetryHeader() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"RATE_LIMIT_EXCEEDED\"," +
                "\"diagnosticContext\": \"rate limit\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().is(429))
                .andExpect(header().string("X-Error-Retryable", "yes"))
                .andExpect(header().string("X-Error-Idempotent", "yes"))
                .andExpect(jsonPath("$.errorCode").value("TOO_MANY_REQUESTS"));
    }

    @Test
    void testDiagnosticTruncationInResponse() throws Exception {
        StringBuilder longDiag = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            longDiag.append("diagnostic-data-");
        }

        String requestBody = "{" +
                "\"internalCode\": \"NOT_FOUND\"," +
                "\"diagnosticContext\": \"" + longDiag.toString() + "\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.diagnosticTruncated").value(true))
                .andExpect(jsonPath("$.diagnostic", containsString("[TRUNCATED]")));
    }

    @Test
    void testLoadSnapshotAndVersionSwitching() throws Exception {
        ErrorCodeRegistry.RegistrySnapshot saved = errorCodeRegistry.getSnapshot();
        try {
            mockMvc.perform(get("/api/errmap/version"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.version").value("v1"));

            String snapshotBody = "{" +
                    "\"version\": \"v2-controller-test\"," +
                    "\"mappings\": {" +
                    "  \"NEW_V2_CODE\": {" +
                    "    \"externalCode\": \"V2_ERROR\"," +
                    "    \"httpStatus\": 400," +
                    "    \"retryable\": false," +
                    "    \"idempotent\": true," +
                    "    \"userMessage\": \"V2 版本错误\"" +
                    "  }" +
                    "}," +
                    "\"externalToInternal\": {\"V2_ERROR\": \"NEW_V2_CODE\"}" +
                    "}";

            mockMvc.perform(post("/api/errmap/load-snapshot")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(snapshotBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.version").value("v2-controller-test"));

            mockMvc.perform(get("/api/errmap/version"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.version").value("v2-controller-test"));

            String mapRequestBody = "{" +
                    "\"internalCode\": \"NEW_V2_CODE\"," +
                    "\"diagnosticContext\": \"v2 test\"" +
                    "}";

            mockMvc.perform(post("/api/errmap/map")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapRequestBody))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("V2_ERROR"))
                    .andExpect(header().string("X-Code-Table-Version", "v2-controller-test"));
        } finally {
            Map<String, String> reverseMap = new java.util.HashMap<>();
            for (Map.Entry<String, ErrorCodeRegistry.MappingEntry> entry : saved.getMappings().entrySet()) {
                reverseMap.put(entry.getValue().getExternalCode(), entry.getKey());
            }
            errorCodeRegistry.loadSnapshot(
                    saved.getVersion(),
                    saved.getMappings(),
                    reverseMap
            );
        }
    }

    @Test
    void testSimulateExceptionMapping() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"TIMEOUT\"," +
                "\"message\": \"test timeout\"" +
                "}";

        mockMvc.perform(post("/api/errmap/simulate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.errorCode").value("GATEWAY_TIMEOUT"))
                .andExpect(header().string("X-Error-Retryable", "yes"));
    }

    @Test
    void testResponseFieldsContract() throws Exception {
        String requestBody = "{" +
                "\"internalCode\": \"INTERNAL_ERROR\"," +
                "\"diagnosticContext\": \"field check test\"" +
                "}";

        mockMvc.perform(post("/api/errmap/map")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").exists())
                .andExpect(jsonPath("$.errorCode").exists())
                .andExpect(jsonPath("$.userMessage").exists())
                .andExpect(jsonPath("$.diagnostic").exists())
                .andExpect(jsonPath("$.diagnosticTruncated").exists())
                .andExpect(jsonPath("$.isUnknown").exists())
                .andExpect(jsonPath("$.isDeprecated").exists())
                .andExpect(jsonPath("$.codeTableVersion").exists())
                .andExpect(jsonPath("$.internalCode").exists());
    }
}
