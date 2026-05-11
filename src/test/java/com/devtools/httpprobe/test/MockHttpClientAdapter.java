package com.devtools.httpprobe.test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.devtools.httpprobe.HttpClientAdapter;
import com.devtools.httpprobe.HttpProbeException;

public class MockHttpClientAdapter implements HttpClientAdapter {

    private final Response fixedResponse;
    private final Exception exceptionToThrow;

    public MockHttpClientAdapter(Response fixedResponse) {
        this.fixedResponse = fixedResponse;
        this.exceptionToThrow = null;
    }

    public MockHttpClientAdapter(Exception exceptionToThrow) {
        this.fixedResponse = null;
        this.exceptionToThrow = exceptionToThrow;
    }

    @Override
    public Response execute(
            String url,
            String method,
            Map<String, String> headers,
            String body,
            int timeoutMs,
            boolean followRedirects,
            int maxRedirects
    ) {
        if (exceptionToThrow != null) {
            if (exceptionToThrow instanceof HttpProbeException) {
                throw (HttpProbeException) exceptionToThrow;
            }
            throw new HttpProbeException("MOCK_ERROR", exceptionToThrow.getMessage(), exceptionToThrow);
        }
        return fixedResponse;
    }

    @Override
    public void close() {
    }

    public static Response simpleResponse(
            String url,
            int status,
            String body,
            Map<String, List<String>> headers
    ) {
        byte[] bodyBytes = body != null ? body.getBytes(StandardCharsets.UTF_8) : new byte[0];
        return new Response() {
            @Override
            public int statusCode() {
                return status;
            }

            @Override
            public String statusMessage() {
                return status >= 200 && status < 300 ? "OK" : "HTTP " + status;
            }

            @Override
            public String protocol() {
                return "HTTP/1.1";
            }

            @Override
            public Map<String, List<String>> headers() {
                return headers != null ? headers : Collections.emptyMap();
            }

            @Override
            public InputStream bodyStream() {
                return new ByteArrayInputStream(bodyBytes);
            }

            @Override
            public String effectiveUrl() {
                return url;
            }

            @Override
            public int redirectCount() {
                return 0;
            }
        };
    }
}
