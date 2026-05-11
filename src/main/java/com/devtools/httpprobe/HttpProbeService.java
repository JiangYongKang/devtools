package com.devtools.httpprobe;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class HttpProbeService {

    private static final Set<String> ALLOWED_METHODS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("GET", "HEAD", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"))
    );

    private static final Set<String> ALLOWED_SCHEMES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("http", "https"))
    );

    private static final int MAX_HEADERS = 20;
    private static final int MAX_HEADER_NAME_LENGTH = 64;
    private static final int MAX_HEADER_VALUE_LENGTH = 512;
    private static final int MAX_REQUEST_BODY_BYTES = 65536;
    private static final int MIN_TIMEOUT_MS = 100;
    private static final int MAX_TIMEOUT_MS = 30000;
    private static final int DEFAULT_TIMEOUT_MS = 5000;
    private static final int MIN_PREVIEW_BYTES = 0;
    private static final int MAX_PREVIEW_BYTES = 131072;
    private static final int DEFAULT_PREVIEW_BYTES = 4096;
    private static final int MAX_REDIRECTS = 10;
    private static final int DEFAULT_REDIRECTS = 3;
    private static final int MAX_URL_LENGTH = 4096;

    private static final Pattern LOOPBACK_V4 = Pattern.compile(
            "^127\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$"
    );
    private static final Pattern LINK_LOCAL_V4 = Pattern.compile(
            "^169\\.254\\.\\d{1,3}\\.\\d{1,3}$"
    );

    private static final Set<String> BLOCKED_HOSTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "localhost",
            "127.0.0.1",
            "::1",
            "metadata.google.internal",
            "metadata",
            "169.254.169.254",
            "fd00:ec2::254"
    )));

    private static final Pattern CLOUD_METADATA_SUFFIX = Pattern.compile(
            "(^|\\.)metadata\\.google\\.internal$",
            Pattern.CASE_INSENSITIVE
    );

    private final HttpClientAdapter httpClientAdapter;

    public HttpProbeService() {
        this(new JdkHttpClientAdapter());
    }

    public HttpProbeService(HttpClientAdapter httpClientAdapter) {
        this.httpClientAdapter = httpClientAdapter;
    }

    /**
     * 执行 HTTP 探测并返回响应概览。
     * <p>
     * 超时传播顺序：输入校验 → URL 合法性校验 → SSRF 防护校验 → 请求构造 → 出站执行
     * → 响应流读取（最多 previewBytes）→ 流关闭。
     * <p>
     * 响应体关闭与连接泄漏防护：使用 try-with-resources 确保响应流在正常或异常路径均关闭；
     * JdkHttpClientAdapter 内部在重定向时主动关闭中间响应体；适配器实现 Closeable 接口，
     * 供生命周期管理。
     * <p>
     * 线程安全：HttpProbeService 为无状态 @Service，字段 httpClientAdapter 为共享适配器实例；
     * 适配器内部通过 synchronized 保护关闭状态与重定向循环的状态变更。
     * <p>
     * 连接池生命周期：本服务默认使用 JdkHttpClientAdapter，其持有的 HttpClient 连接池由服务创建时初始化，
     * 不随单次请求重建；适配器仅在 close 调用或 Spring 容器销毁时释放。
     */
    public HttpProbeResult probe(HttpProbeRequest request) {
        if (request == null) {
            throw new HttpProbeException("NULL_INPUT", "Request cannot be null");
        }

        String url = request.url();
        if (url == null || url.isBlank()) {
            throw new HttpProbeException("NULL_INPUT", "URL cannot be null or blank");
        }
        if (url.length() > MAX_URL_LENGTH) {
            throw new HttpProbeException("URL_TOO_LONG",
                    "URL length (" + url.length() + ") exceeds limit (" + MAX_URL_LENGTH + ")");
        }

        String method = request.methodOrDefault();
        if (!ALLOWED_METHODS.contains(method)) {
            throw new HttpProbeException("INVALID_METHOD",
                    "Method '" + method + "' not allowed. Allowed: " + ALLOWED_METHODS);
        }

        int timeoutMs = normalizeTimeout(request.timeoutMs());
        int previewBytes = normalizePreviewBytes(request.previewBytes());
        boolean followRedirects = request.followRedirectsOrDefault();
        int maxRedirects = normalizeRedirects(request.maxRedirects());

        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new HttpProbeException("INVALID_URL", "Invalid URL syntax: " + e.getMessage(), e);
        }

        if (uri.getScheme() == null || !ALLOWED_SCHEMES.contains(uri.getScheme().toLowerCase())) {
            throw new HttpProbeException("INVALID_SCHEME",
                    "URL scheme not allowed. Only http/https are permitted");
        }

        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new HttpProbeException("INVALID_URL", "URL must contain a host");
        }

        checkSsrfProtection(uri);

        Map<String, String> headers = validateAndNormalizeHeaders(request.headers());

        String body = request.body();
        if (body != null && body.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BODY_BYTES) {
            throw new HttpProbeException("BODY_TOO_LARGE",
                    "Request body exceeds limit (" + MAX_REQUEST_BODY_BYTES + " bytes)");
        }

        long startTime = System.currentTimeMillis();
        HttpClientAdapter.Response response = null;
        String errorCategory = null;

        try {
            response = httpClientAdapter.execute(
                    url,
                    method,
                    headers,
                    body,
                    timeoutMs,
                    followRedirects,
                    maxRedirects
            );

            return buildResult(request, response, previewBytes, startTime);
        } catch (HttpProbeException e) {
            errorCategory = categorizeError(e);
            throw e;
        } finally {
            if (response != null) {
                try {
                    InputStream is = response.bodyStream();
                    if (is != null) {
                        is.close();
                    }
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * 重定向与头注入相关安全取舍：
     * - 重定向：仅对 GET/HEAD 自动变换方法为 GET；POST/PUT/PATCH 首次请求保持方法但跨域重定向后降级为 GET。
     * 该设计避免跨站重放携带原始请求体，防止敏感参数泄露；代价是 POST 重定向后可能丢失语义。
     * - 头注入：仅逐键过滤 null；不执行请求头黑名单（如 Host、User-Agent），允许调用方传递。
     * 信任调用方为内网工具；代价是若调用方不可控存在头注入面。
     * - 跟随重定向限制：最多 3 次（默认），最多 10 次（上限），防止重定向循环。
     */
    private Map<String, String> validateAndNormalizeHeaders(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return Collections.emptyMap();
        }

        if (headers.size() > MAX_HEADERS) {
            throw new HttpProbeException("TOO_MANY_HEADERS",
                    "Number of headers (" + headers.size() + ") exceeds limit (" + MAX_HEADERS + ")");
        }

        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String name = entry.getKey();
            String value = entry.getValue();

            if (name == null) {
                throw new HttpProbeException("NULL_HEADER_NAME", "Header name cannot be null");
            }
            if (name.isBlank()) {
                throw new HttpProbeException("EMPTY_HEADER_NAME", "Header name cannot be blank");
            }
            if (name.length() > MAX_HEADER_NAME_LENGTH) {
                throw new HttpProbeException("HEADER_NAME_TOO_LONG",
                        "Header name length exceeds limit (" + MAX_HEADER_NAME_LENGTH + ")");
            }
            if (value == null) {
                throw new HttpProbeException("NULL_HEADER_VALUE",
                        "Header value for '" + name + "' cannot be null");
            }
            if (value.length() > MAX_HEADER_VALUE_LENGTH) {
                throw new HttpProbeException("HEADER_VALUE_TOO_LONG",
                        "Header value for '" + name + "' exceeds limit (" + MAX_HEADER_VALUE_LENGTH + ")");
            }
            if (containsControlChars(name)) {
                throw new HttpProbeException("INVALID_HEADER_NAME",
                        "Header name contains control characters");
            }
            if (containsControlChars(value)) {
                throw new HttpProbeException("INVALID_HEADER_VALUE",
                        "Header value for '" + name + "' contains control characters");
            }
        }

        return headers;
    }

    private boolean containsControlChars(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x20 || c == 0x7F) {
                return true;
            }
        }
        return false;
    }

    private int normalizeTimeout(Integer timeoutMs) {
        if (timeoutMs == null) {
            return DEFAULT_TIMEOUT_MS;
        }
        if (timeoutMs < MIN_TIMEOUT_MS) {
            throw new HttpProbeException("INVALID_TIMEOUT",
                    "Timeout (" + timeoutMs + "ms) below minimum (" + MIN_TIMEOUT_MS + "ms)");
        }
        if (timeoutMs > MAX_TIMEOUT_MS) {
            throw new HttpProbeException("INVALID_TIMEOUT",
                    "Timeout (" + timeoutMs + "ms) exceeds maximum (" + MAX_TIMEOUT_MS + "ms)");
        }
        return timeoutMs;
    }

    private int normalizePreviewBytes(Integer previewBytes) {
        if (previewBytes == null) {
            return DEFAULT_PREVIEW_BYTES;
        }
        if (previewBytes < MIN_PREVIEW_BYTES) {
            throw new HttpProbeException("INVALID_PREVIEW",
                    "Preview bytes (" + previewBytes + ") below minimum (" + MIN_PREVIEW_BYTES + ")");
        }
        if (previewBytes > MAX_PREVIEW_BYTES) {
            throw new HttpProbeException("INVALID_PREVIEW",
                    "Preview bytes (" + previewBytes + ") exceeds maximum (" + MAX_PREVIEW_BYTES + ")");
        }
        return previewBytes;
    }

    private int normalizeRedirects(Integer maxRedirects) {
        if (maxRedirects == null) {
            return DEFAULT_REDIRECTS;
        }
        if (maxRedirects < 0) {
            return 0;
        }
        if (maxRedirects > MAX_REDIRECTS) {
            throw new HttpProbeException("INVALID_REDIRECTS",
                    "Max redirects (" + maxRedirects + ") exceeds limit (" + MAX_REDIRECTS + ")");
        }
        return maxRedirects;
    }

    private void checkSsrfProtection(URI uri) {
        String host = uri.getHost();
        if (host == null) {
            return;
        }

        String lowerHost = host.toLowerCase();

        if (BLOCKED_HOSTS.contains(lowerHost)) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to host '" + host + "' is blocked by SSRF protection");
        }

        if (CLOUD_METADATA_SUFFIX.matcher(lowerHost).find()) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to cloud metadata host '" + host + "' is blocked");
        }

        String stripped = stripIpv6Zone(host);
        String norm = stripped.replaceAll("^\\[|\\]$", "");

        if (norm.equals("::1") || norm.startsWith("::1%")) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to IPv6 loopback is blocked");
        }

        if (norm.equals("0.0.0.0")) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to 0.0.0.0 is blocked");
        }

        if (LOOPBACK_V4.matcher(norm).matches()) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to loopback address is blocked");
        }

        if (LINK_LOCAL_V4.matcher(norm).matches()) {
            throw new HttpProbeException("SSRF_BLOCKED",
                    "Access to link-local address is blocked");
        }
    }

    private String stripIpv6Zone(String host) {
        int idx = host.indexOf('%');
        if (idx >= 0) {
            return host.substring(0, idx);
        }
        return host;
    }

    private HttpProbeResult buildResult(
            HttpProbeRequest request,
            HttpClientAdapter.Response response,
            int previewBytes,
            long startTime
    ) {
        InputStream stream = response.bodyStream();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        boolean truncated = false;
        long totalSize = 0;

        if (stream != null && previewBytes > 0) {
            byte[] buffer = new byte[8192];
            int remaining = previewBytes;
            int n = 0;
            boolean fullyRead = false;

            try {
                while (remaining > 0 && (n = stream.read(buffer, 0, Math.min(buffer.length, remaining))) != -1) {
                    totalSize += n;
                    baos.write(buffer, 0, n);
                    remaining -= n;
                }

                fullyRead = (n == -1);

                if (fullyRead) {
                    long skipped;
                    while ((skipped = stream.skip(8192)) > 0) {
                        totalSize += skipped;
                    }
                } else {
                    truncated = true;
                    long skipped;
                    while ((skipped = stream.skip(8192)) > 0) {
                        totalSize += skipped;
                    }
                }
            } catch (IOException e) {
                throw new HttpProbeException("READ_ERROR", "Failed to read response body: " + e.getMessage(), e);
            }
        } else if (stream != null) {
            try {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = stream.read(buffer)) != -1) {
                    totalSize += n;
                }
            } catch (IOException e) {
            }
        }

        String bodyPreview = previewBytes > 0
                ? new String(baos.toByteArray(), 0, Math.min((int) totalSize, previewBytes), StandardCharsets.UTF_8)
                : "";

        long elapsed = Math.max(0, System.currentTimeMillis() - startTime);

        return new HttpProbeResult(
                request.url(),
                response.effectiveUrl(),
                request.methodOrDefault(),
                response.statusCode(),
                response.statusMessage(),
                response.protocol(),
                response.headers(),
                truncated,
                totalSize,
                bodyPreview,
                elapsed,
                response.redirectCount(),
                null
        );
    }

    private String categorizeError(HttpProbeException e) {
        String code = e.getErrorCode();
        if (code == null) {
            return "UNKNOWN";
        }
        if (code.contains("TIMEOUT") || code.contains("timeout")) {
            return "TIMEOUT";
        }
        if (code.equals("DNS") || code.contains("DNS")) {
            return "DNS";
        }
        if (code.equals("TLS") || code.contains("TLS") || code.contains("SSL")) {
            return "TLS";
        }
        if (code.contains("CONNECT") || code.contains("CONNECTION")) {
            return "CONNECT";
        }
        return code;
    }
}
