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

class HttpProbeServiceTest {

    @Test
    void testSuccessfulProbe() {
        String body = "{\"status\":\"ok\",\"data\":[1,2,3]}";
        Map<String, List<String>> headers = Map.of(
                "content-type", List.of("application/json"),
                "server", List.of("TestServer/1.0")
        );

        HttpClientAdapter.Response mockResponse = MockHttpClientAdapter.simpleResponse(
                "https://example.com/api/status",
                200,
                body,
                headers
        );

        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(mockResponse));

        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/api/status",
                "GET",
                Map.of("Authorization", "Bearer test-token"),
                null,
                null,
                null,
                null,
                null
        );

        HttpProbeResult result = service.probe(request);

        assertEquals("https://example.com/api/status", result.targetUrl());
        assertEquals("https://example.com/api/status", result.effectiveUrl());
        assertEquals("GET", result.method());
        assertEquals(200, result.statusCode());
        assertEquals("OK", result.statusMessage());
        assertEquals("HTTP/1.1", result.protocol());
        assertFalse(result.bodyTruncated());
        assertTrue(result.bodySizeBytes() >= body.length());
        assertTrue(result.bodyPreview().contains("\"status\":\"ok\""));
        assertTrue(result.requestTimeMs() >= 0);
        assertEquals(0, result.redirectCount());
        assertNull(result.errorCategory());
        assertTrue(result.headers().containsKey("content-type"));
    }

    @Test
    void testBodyTruncation() {
        StringBuilder largeBody = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            largeBody.append("line").append(i).append(": ").append("x".repeat(100)).append("\n");
        }
        String fullBody = largeBody.toString();

        HttpClientAdapter.Response mockResponse = MockHttpClientAdapter.simpleResponse(
                "https://example.com/large",
                200,
                fullBody,
                Collections.emptyMap()
        );

        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(mockResponse));

        int previewLimit = 100;
        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/large",
                "GET",
                null,
                null,
                null,
                previewLimit,
                null,
                null
        );

        HttpProbeResult result = service.probe(request);

        assertTrue(result.bodyTruncated());
        assertEquals(fullBody.length(), result.bodySizeBytes());
        assertEquals(previewLimit, result.bodyPreview().length());
    }

    @Test
    void testInvalidUrl() {
        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(
                (HttpClientAdapter.Response) null
        ));

        HttpProbeRequest request1 = new HttpProbeRequest(
                "http://example.com/path with spaces",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e1 = assertThrows(HttpProbeException.class, () -> service.probe(request1));
        assertEquals("INVALID_URL", e1.getErrorCode());

        HttpProbeRequest request2 = new HttpProbeRequest(
                "ftp://example.com/file",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e2 = assertThrows(HttpProbeException.class, () -> service.probe(request2));
        assertEquals("INVALID_SCHEME", e2.getErrorCode());
    }

    @Test
    void testSsrfProtection() {
        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(
                (HttpClientAdapter.Response) null
        ));

        HttpProbeRequest localhost = new HttpProbeRequest(
                "http://localhost:8080/admin",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e1 = assertThrows(HttpProbeException.class, () -> service.probe(localhost));
        assertEquals("SSRF_BLOCKED", e1.getErrorCode());

        HttpProbeRequest loopback = new HttpProbeRequest(
                "http://127.0.0.1:8080/admin",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e2 = assertThrows(HttpProbeException.class, () -> service.probe(loopback));
        assertEquals("SSRF_BLOCKED", e2.getErrorCode());

        HttpProbeRequest linkLocal = new HttpProbeRequest(
                "http://169.254.169.254/latest/meta-data/",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e3 = assertThrows(HttpProbeException.class, () -> service.probe(linkLocal));
        assertEquals("SSRF_BLOCKED", e3.getErrorCode());
    }

    @Test
    void testInvalidParameters() {
        HttpProbeService service = new HttpProbeService(new MockHttpClientAdapter(
                (HttpClientAdapter.Response) null
        ));

        HttpProbeRequest invalidMethod = new HttpProbeRequest(
                "https://example.com/",
                "TRACE",
                null,
                null,
                null,
                null,
                null,
                null
        );
        HttpProbeException e1 = assertThrows(HttpProbeException.class, () -> service.probe(invalidMethod));
        assertEquals("INVALID_METHOD", e1.getErrorCode());

        HttpProbeRequest tooShortTimeout = new HttpProbeRequest(
                "https://example.com/",
                null,
                null,
                null,
                1,
                null,
                null,
                null
        );
        HttpProbeException e2 = assertThrows(HttpProbeException.class, () -> service.probe(tooShortTimeout));
        assertEquals("INVALID_TIMEOUT", e2.getErrorCode());

        HttpProbeRequest tooLongTimeout = new HttpProbeRequest(
                "https://example.com/",
                null,
                null,
                null,
                60000,
                null,
                null,
                null
        );
        HttpProbeException e3 = assertThrows(HttpProbeException.class, () -> service.probe(tooLongTimeout));
        assertEquals("INVALID_TIMEOUT", e3.getErrorCode());
    }
}
