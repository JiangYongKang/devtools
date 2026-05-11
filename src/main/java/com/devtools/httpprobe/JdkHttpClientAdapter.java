package com.devtools.httpprobe;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

public class JdkHttpClientAdapter implements HttpClientAdapter, Closeable {

    private static final String ERROR_CATEGORY_CONNECT = "CONNECT";
    private static final String ERROR_CATEGORY_DNS = "DNS";
    private static final String ERROR_CATEGORY_TLS = "TLS";
    private static final String ERROR_CATEGORY_TRANSPORT = "TRANSPORT";

    private final HttpClient httpClient;
    private final Object lifecycleLock = new Object();
    private volatile boolean closed = false;

    public JdkHttpClientAdapter() {
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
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
        synchronized (lifecycleLock) {
            if (closed) {
                throw new HttpProbeException("CLIENT_CLOSED", "HTTP client adapter has been closed");
            }
        }

        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new HttpProbeException("INVALID_URL", "Invalid URL syntax: " + e.getMessage(), e);
        }

        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofMillis(timeoutMs));

        if (headers != null && !headers.isEmpty()) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    requestBuilder.header(entry.getKey(), entry.getValue());
                }
            }
        }

        HttpRequest.BodyPublisher bodyPublisher;
        if (body != null && !body.isEmpty() && !"GET".equals(method) && !"HEAD".equals(method)) {
            bodyPublisher = HttpRequest.BodyPublishers.ofString(body);
        } else {
            bodyPublisher = HttpRequest.BodyPublishers.noBody();
        }

        switch (method) {
            case "GET":
                requestBuilder.GET();
                break;
            case "HEAD":
                requestBuilder.method("HEAD", HttpRequest.BodyPublishers.noBody());
                break;
            case "POST":
                requestBuilder.POST(bodyPublisher);
                break;
            case "PUT":
                requestBuilder.PUT(bodyPublisher);
                break;
            case "DELETE":
                requestBuilder.DELETE();
                break;
            case "OPTIONS":
                requestBuilder.method("OPTIONS", HttpRequest.BodyPublishers.noBody());
                break;
            case "PATCH":
                requestBuilder.method("PATCH", bodyPublisher);
                break;
            default:
                requestBuilder.method(method, bodyPublisher);
        }

        HttpRequest request = requestBuilder.build();

        String currentUrl = url;
        int redirectCount = 0;
        int remainingRedirects = followRedirects ? maxRedirects : 0;

        while (true) {
            CompletableFuture<java.net.http.HttpResponse<InputStream>> future =
                    httpClient.sendAsync(request, java.net.http.HttpResponse.BodyHandlers.ofInputStream());

            java.net.http.HttpResponse<InputStream> response;
            try {
                response = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new HttpProbeException("INTERRUPTED", "Request interrupted", e);
            } catch (TimeoutException | ExecutionException e) {
                future.cancel(true);
                throw wrapException(e, timeoutMs);
            }

            int status = response.statusCode();
            boolean isRedirect = (status >= 301 && status <= 303) || status == 307 || status == 308;

            if (!isRedirect || remainingRedirects <= 0) {
                return new JdkResponse(response, currentUrl, redirectCount);
            }

            String location = response.headers().firstValue("Location").orElse(null);
            if (location == null || location.isEmpty()) {
                return new JdkResponse(response, currentUrl, redirectCount);
            }

            try {
                InputStream bodyStream = response.body();
                if (bodyStream != null) {
                    try {
                        bodyStream.close();
                    } catch (IOException ignored) {
                    }
                }
            } catch (Exception ignored) {
            }

            URI locationUri;
            try {
                locationUri = URI.create(location);
            } catch (IllegalArgumentException e) {
                throw new HttpProbeException("INVALID_REDIRECT", "Invalid redirect location: " + location, e);
            }

            if (!locationUri.isAbsolute()) {
                try {
                    locationUri = URI.create(currentUrl).resolve(locationUri);
                } catch (IllegalArgumentException e) {
                    throw new HttpProbeException("INVALID_REDIRECT", "Cannot resolve redirect location: " + location, e);
                }
            }

            currentUrl = locationUri.toString();
            redirectCount++;
            remainingRedirects--;

            HttpRequest.Builder nextRequestBuilder = HttpRequest.newBuilder()
                    .uri(locationUri)
                    .timeout(Duration.ofMillis(timeoutMs));

            if (headers != null && !headers.isEmpty()) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        nextRequestBuilder.header(entry.getKey(), entry.getValue());
                    }
                }
            }

            if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method)) {
                nextRequestBuilder.GET();
            } else {
                nextRequestBuilder.method(method, HttpRequest.BodyPublishers.noBody());
            }

            request = nextRequestBuilder.build();
        }
    }

    private HttpProbeException wrapException(Throwable e, int timeoutMs) {
        Throwable cause = e;
        if (e instanceof ExecutionException || e instanceof CompletionException) {
            cause = e.getCause() != null ? e.getCause() : e;
        }

        if (cause instanceof TimeoutException || cause instanceof HttpTimeoutException ||
                cause instanceof SocketTimeoutException) {
            return new HttpProbeException("REQUEST_TIMEOUT",
                    "Request timed out after " + timeoutMs + "ms", e) {
                @Override
                public String getErrorCode() {
                    return "REQUEST_TIMEOUT";
                }
            };
        }

        if (cause instanceof HttpConnectTimeoutException) {
            return new HttpProbeException("CONNECT_TIMEOUT",
                    "Connection timed out after " + timeoutMs + "ms", e);
        }

        if (cause instanceof ConnectException) {
            String msg = cause.getMessage() != null ? cause.getMessage().toLowerCase() : "";
            if (msg.contains("connection refused")) {
                return new HttpProbeException("CONNECTION_REFUSED", "Connection refused by target server", e);
            }
            if (msg.contains("no route") || msg.contains("network unreachable")) {
                return new HttpProbeException("NETWORK_UNREACHABLE", "Network unreachable", e);
            }
            return new HttpProbeException(ERROR_CATEGORY_CONNECT, "Connection failed: " + cause.getMessage(), e);
        }

        String msg = cause.getMessage() != null ? cause.getMessage().toLowerCase() : "";

        if (cause instanceof java.net.UnknownHostException) {
            return new HttpProbeException(ERROR_CATEGORY_DNS, "DNS resolution failed: " + cause.getMessage(), e);
        }

        if (msg.contains("ssl") || msg.contains("tls") || msg.contains("certificate") ||
                msg.contains("handshake") || cause instanceof javax.net.ssl.SSLException) {
            return new HttpProbeException(ERROR_CATEGORY_TLS, "TLS/SSL error: " + cause.getMessage(), e);
        }

        if (msg.contains("dns") || msg.contains("unknown host") || msg.contains("resolv")) {
            return new HttpProbeException(ERROR_CATEGORY_DNS, "DNS resolution failed: " + cause.getMessage(), e);
        }

        return new HttpProbeException(ERROR_CATEGORY_TRANSPORT, "Transport error: " + cause.getMessage(), e);
    }

    @Override
    public void close() {
        synchronized (lifecycleLock) {
            if (!closed) {
                closed = true;
                if (httpClient != null) {
                    try {
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    private static class JdkResponse implements Response {
        private final java.net.http.HttpResponse<InputStream> response;
        private final String effectiveUrl;
        private final int redirectCount;
        private volatile Map<String, List<String>> cachedHeaders;
        private final Object headerLock = new Object();

        public JdkResponse(java.net.http.HttpResponse<InputStream> response, String effectiveUrl, int redirectCount) {
            this.response = response;
            this.effectiveUrl = effectiveUrl;
            this.redirectCount = redirectCount;
        }

        @Override
        public int statusCode() {
            return response.statusCode();
        }

        @Override
        public String statusMessage() {
            int status = response.statusCode();
            return switch (status) {
                case 200 -> "OK";
                case 201 -> "Created";
                case 204 -> "No Content";
                case 301 -> "Moved Permanently";
                case 302 -> "Found";
                case 304 -> "Not Modified";
                case 400 -> "Bad Request";
                case 401 -> "Unauthorized";
                case 403 -> "Forbidden";
                case 404 -> "Not Found";
                case 500 -> "Internal Server Error";
                default -> "HTTP " + status;
            };
        }

        @Override
        public String protocol() {
            return response.version().toString();
        }

        @Override
        public Map<String, List<String>> headers() {
            if (cachedHeaders == null) {
                synchronized (headerLock) {
                    if (cachedHeaders == null) {
                        Map<String, List<String>> map = new LinkedHashMap<>();
                        response.headers().map().forEach((k, v) -> {
                            if (k != null && !v.isEmpty()) {
                                map.put(k, Collections.unmodifiableList(v.stream().limit(3).collect(Collectors.toList())));
                            }
                        });
                        cachedHeaders = Collections.unmodifiableMap(map);
                    }
                }
            }
            return cachedHeaders;
        }

        @Override
        public InputStream bodyStream() {
            return response.body();
        }

        @Override
        public String effectiveUrl() {
            return effectiveUrl;
        }

        @Override
        public int redirectCount() {
            return redirectCount;
        }
    }
}
