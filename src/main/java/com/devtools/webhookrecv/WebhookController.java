package com.devtools.webhookrecv;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/webhook")
public class WebhookController {

    private final WebhookStore store;

    @Autowired
    public WebhookController(WebhookStore store) {
        this.store = store;
    }

    /**
     * 注册新端点。
     * TTL 淘汰：注册时指定 ttlMinutes，超过后端点被惰性清理。
     * 并发注册：写锁保护，支持多线程并发注册。
     * 读视图一致性：注册完成后立即可读。
     * 线程安全：WebhookStore 内部锁保护。
     */
    @PostMapping("/register")
    public ResponseEntity<?> registerEndpoint(
            @RequestBody(required = false) RegisterEndpointRequest request,
            HttpServletRequest servletRequest) {
        try {
            Long ttlMinutes = request != null ? request.ttlMinutes() : null;
            Integer maxRecords = request != null ? request.maxRecords() : null;
            String secretKey = request != null ? request.secretKey() : null;
            Boolean verifySignature = request != null ? request.verifySignature() : null;

            WebhookEndpoint endpoint = store.registerEndpoint(
                    ttlMinutes, maxRecords, secretKey, verifySignature);

            String baseUrl = getBaseUrl(servletRequest);
            return ResponseEntity.ok(RegisterEndpointResponse.from(endpoint, baseUrl));
        } catch (WebhookException e) {
            return ResponseEntity.badRequest()
                    .body(WebhookErrorResponse.create(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(WebhookErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 列出所有活跃端点。
     * TTL 淘汰：返回前惰性清理过期端点。
     * 并发安全：读锁保护。
     * 读视图一致性：返回清理后的快照列表。
     * 线程安全：WebhookStore 内部锁保护。
     */
    @GetMapping("/endpoints")
    public ResponseEntity<?> listEndpoints(HttpServletRequest servletRequest) {
        String baseUrl = getBaseUrl(servletRequest);
        List<WebhookEndpoint> endpoints = store.listEndpoints();
        return ResponseEntity.ok(ListEndpointsResponse.from(endpoints, baseUrl));
    }

    /**
     * 查询单个端点及其记录。
     * TTL 淘汰：查询时检查端点是否过期。
     * 并发安全：读锁保护。
     * 读视图一致性：返回锁保护的快照。
     * 线程安全：WebhookStore 内部锁保护。
     */
    @GetMapping("/endpoints/{endpointId}")
    public ResponseEntity<?> getEndpoint(@PathVariable String endpointId,
                                          HttpServletRequest servletRequest) {
        WebhookEndpoint endpoint = store.getEndpoint(endpointId);
        if (endpoint == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(WebhookErrorResponse.create("ENDPOINT_NOT_FOUND",
                            "Endpoint not found or expired: " + endpointId));
        }

        List<WebhookRecord> records = store.getRecords(endpointId);
        String baseUrl = getBaseUrl(servletRequest);
        return ResponseEntity.ok(EndpointInfoResponse.from(endpoint, records, baseUrl));
    }

    /**
     * 删除端点。
     * 并发安全：写锁保护。
     * 清理钩子：删除后立即释放锁资源和内存。
     * 线程安全：WebhookStore 内部锁保护。
     */
    @DeleteMapping("/endpoints/{endpointId}")
    public ResponseEntity<?> deleteEndpoint(@PathVariable String endpointId) {
        boolean deleted = store.deleteEndpoint(endpointId);
        if (deleted) {
            return ResponseEntity.ok(Collections.singletonMap("deleted", true));
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(WebhookErrorResponse.create("ENDPOINT_NOT_FOUND",
                        "Endpoint not found or expired: " + endpointId));
    }

    /**
     * 接收回调请求。
     * TTL 淘汰：接收前检查端点是否过期，过期端点返回 404。
     * 大载荷策略：超过 64KB 的 body 截断存储。
     * 重复投递与乱序：按接收顺序存储，sequence 递增，不做去重。
     * 并发安全：端点级写锁保护。
     * 读视图一致性：添加后立即可读。
     * 线程安全：WebhookStore 内部端点级锁保护。
     */
    @PostMapping("/recv/{endpointId}")
    public ResponseEntity<?> receiveCallback(@PathVariable String endpointId,
                                             HttpServletRequest servletRequest) {
        try {
            WebhookEndpoint endpoint = store.getEndpoint(endpointId);
            if (endpoint == null) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(WebhookErrorResponse.create("ENDPOINT_NOT_FOUND",
                                "Endpoint not found or expired: " + endpointId));
            }

            Map<String, String> headers = extractHeaders(servletRequest);
            String body = StreamUtils.copyToString(
                    servletRequest.getInputStream(), StandardCharsets.UTF_8);

            store.addRecord(endpointId, servletRequest.getMethod(), headers, body);

            return ResponseEntity.ok(Collections.singletonMap("received", true));
        } catch (WebhookException e) {
            if ("ENDPOINT_NOT_FOUND".equals(e.getErrorCode())) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(WebhookErrorResponse.create(e.getErrorCode(), e.getMessage()));
            }
            return ResponseEntity.badRequest()
                    .body(WebhookErrorResponse.create(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(WebhookErrorResponse.create("INTERNAL_ERROR", e.getMessage()));
        }
    }

    private String getBaseUrl(HttpServletRequest request) {
        String scheme = request.getScheme();
        String serverName = request.getServerName();
        int serverPort = request.getServerPort();
        String contextPath = request.getContextPath();

        StringBuilder url = new StringBuilder();
        url.append(scheme).append("://").append(serverName);

        if ((scheme.equals("http") && serverPort != 80)
                || (scheme.equals("https") && serverPort != 443)) {
            url.append(":").append(serverPort);
        }

        url.append(contextPath);
        return url.toString();
    }

    private Map<String, String> extractHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            headers.put(name, request.getHeader(name));
        }
        return headers;
    }
}
