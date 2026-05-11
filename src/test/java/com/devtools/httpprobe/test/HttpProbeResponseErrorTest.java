package com.devtools.httpprobe.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.httpprobe.HttpClientAdapter;
import com.devtools.httpprobe.HttpProbeException;
import com.devtools.httpprobe.HttpProbeRequest;
import com.devtools.httpprobe.HttpProbeResult;
import com.devtools.httpprobe.HttpProbeService;

class HttpProbeResponseErrorTest {

    @Test
    void testNon2xxResponse() {
        String errorBody = "{\"error\":\"Not Found\",\"details\":\"Resource does not exist\"}";
        Map<String, List<String>> headers = Map.of(
                "content-type", List.of("application/json"),
                "x-request-id", List.of("req-12345")
        );

        HttpClientAdapter.Response mockResponse = MockHttpClientAdapter.simpleResponse(
                "https://example.com/api/missing",
                404,
                errorBody,
                headers
        );

        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(mockResponse));

        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/api/missing",
                "GET",
                Map.of("Accept", "application/json"),
                null,
                null,
                null,
                null,
                null
        );

        HttpProbeResult result = service.probe(request);

        assertEquals(404, result.statusCode());
        assertEquals("HTTP 404", result.statusMessage());
        assertTrue(result.bodyPreview().contains("\"error\":\"Not Found\""));
        assertNull(result.errorCategory());
    }

    @Test
    void testServerErrorResponse() {
        String errorBody = "<html><body><h1>500 Internal Server Error</h1></body></html>";

        HttpClientAdapter.Response mockResponse = MockHttpClientAdapter.simpleResponse(
                "https://example.com/api/crash",
                500,
                errorBody,
                Collections.emptyMap()
        );

        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(mockResponse));

        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/api/crash",
                "POST",
                Map.of("Content-Type", "application/json"),
                "{\"id\":1}",
                null,
                null,
                null,
                null
        );

        HttpProbeResult result = service.probe(request);

        assertEquals(500, result.statusCode());
        assertEquals("HTTP 500", result.statusMessage());
        assertEquals("POST", result.method());
        assertTrue(result.bodyPreview().contains("Internal Server Error"));
    }

    @Test
    void testTimeoutErrorCategory() {
        HttpProbeException timeoutException = new HttpProbeException(
                "REQUEST_TIMEOUT",
                "Request timed out after 5000ms"
        );

        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(timeoutException));

        HttpProbeRequest request = new HttpProbeRequest(
                "https://slow.example.com/",
                null,
                null,
                null,
                5000,
                null,
                null,
                null
        );

        HttpProbeException thrown = assertThrows(HttpProbeException.class, () -> service.probe(request));
        assertTrue(thrown.getMessage().contains("timed out"));
        assertTrue(thrown.getErrorCode().contains("TIMEOUT"));
    }

    @Test
    void testHeaderValidation() {
        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(
                (HttpClientAdapter.Response) null
        ));

        String invalidName = "Content-Type\r\nX-Injected: attack";
        HttpProbeRequest request1 = new HttpProbeRequest(
                "https://example.com/",
                "GET",
                Map.of(invalidName, "text/plain"),
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e1 = assertThrows(HttpProbeException.class, () -> service.probe(request1));
        assertTrue(e1.getErrorCode().startsWith("INVALID_HEADER"));

        String longValue = "x".repeat(600);
        HttpProbeRequest request2 = new HttpProbeRequest(
                "https://example.com/",
                "GET",
                Map.of("X-Custom", longValue),
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e2 = assertThrows(HttpProbeException.class, () -> service.probe(request2));
        assertEquals("HEADER_VALUE_TOO_LONG", e2.getErrorCode());
    }

    @Test
    void testNullAndEmptyInputs() {
        HttpClientAdapter.Response mockResponse = MockHttpClientAdapter.simpleResponse(
                "https://example.com/",
                200,
                "ok",
                Collections.emptyMap()
        );
        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(mockResponse));

        HttpProbeRequest nullUrl = new HttpProbeRequest(
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e1 = assertThrows(HttpProbeException.class, () -> service.probe(nullUrl));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        HttpProbeRequest blankUrl = new HttpProbeRequest(
                "   ",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e2 = assertThrows(HttpProbeException.class, () -> service.probe(blankUrl));
        assertEquals("NULL_INPUT", e2.getErrorCode());

        HttpProbeException e3 = assertThrows(HttpProbeException.class, () -> service.probe(null));
        assertEquals("NULL_INPUT", e3.getErrorCode());
    }
}
