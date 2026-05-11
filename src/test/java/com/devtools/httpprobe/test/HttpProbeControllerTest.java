package com.devtools.httpprobe.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import com.devtools.httpprobe.HttpProbeController;
import com.devtools.httpprobe.HttpProbeException;
import com.devtools.httpprobe.HttpProbeRequest;
import com.devtools.httpprobe.HttpProbeResult;
import com.devtools.httpprobe.HttpProbeService;

class HttpProbeControllerTest {

    private HttpProbeService mockService;
    private HttpProbeController controller;

    @BeforeEach
    void setUp() {
        mockService = mock(HttpProbeService.class);
        controller = new HttpProbeController(mockService);
    }

    @Test
    void testProbeSuccess() {
        HttpProbeResult expectedResult = new HttpProbeResult(
                "https://example.com/api/test",
                "https://example.com/api/test",
                "GET",
                200,
                "OK",
                "HTTP/1.1",
                Map.of("content-type", List.of("application/json")),
                false,
                42,
                "{\"status\":\"ok\"}",
                123,
                0,
                null
        );

        when(mockService.probe(any(HttpProbeRequest.class))).thenReturn(expectedResult);

        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/api/test",
                "GET",
                Map.of("Accept", "application/json"),
                null,
                5000,
                4096,
                true,
                3
        );

        ResponseEntity<HttpProbeController.ApiResponse<HttpProbeResult>> response =
                controller.probe(request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(200, response.getBody().data().statusCode());
        assertEquals("{\"status\":\"ok\"}", response.getBody().data().bodyPreview());

        verify(mockService, times(1)).probe(any(HttpProbeRequest.class));
    }

    @Test
    void testProbeHttpProbeException() {
        HttpProbeException exception = new HttpProbeException(
                "SSRF_BLOCKED",
                "Access to host 'localhost' is blocked"
        );

        when(mockService.probe(any(HttpProbeRequest.class))).thenThrow(exception);

        HttpProbeRequest request = new HttpProbeRequest(
                "http://localhost/admin",
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        ResponseEntity<HttpProbeController.ApiResponse<HttpProbeResult>> response =
                controller.probe(request);

        assertNotNull(response);
        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertNull(response.getBody().data());
        assertEquals("SSRF_BLOCKED", response.getBody().errorCode());
        assertTrue(response.getBody().errorMessage().contains("blocked"));

        verify(mockService, times(1)).probe(any(HttpProbeRequest.class));
    }

    @Test
    void testProbeNon2xxResponseReturnsSuccess() {
        HttpProbeResult non2xxResult = new HttpProbeResult(
                "https://example.com/missing",
                "https://example.com/missing",
                "GET",
                404,
                "HTTP 404",
                "HTTP/1.1",
                Collections.emptyMap(),
                false,
                50,
                "Not Found",
                50,
                0,
                null
        );

        when(mockService.probe(any(HttpProbeRequest.class))).thenReturn(non2xxResult);

        HttpProbeRequest request = new HttpProbeRequest(
                "https://example.com/missing",
                "GET",
                null,
                null,
                null,
                null,
                null,
                null
        );

        ResponseEntity<HttpProbeController.ApiResponse<HttpProbeResult>> response =
                controller.probe(request);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(404, response.getBody().data().statusCode());

        verify(mockService, times(1)).probe(any(HttpProbeRequest.class));
    }
}
