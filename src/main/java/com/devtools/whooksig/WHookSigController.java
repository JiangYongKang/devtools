package com.devtools.whooksig;

import com.devtools.whooksig.api.WHookSigApiResponse;
import com.devtools.whooksig.api.WHookSigVerifyResultData;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/whooksig")
public class WHookSigController {

    private final WHookSigService service;

    @Autowired
    public WHookSigController(WHookSigService service) {
        this.service = service;
    }

    /**
     * 验证回调签名。
     * 常量时间比对义务：委托给 WHookSigService，最终使用 MessageDigest.isEqual。
     * 原始体引用生命周期：原始体从请求流读取，验证完成后不传递给下游（验证失败时）。
     * 最坏情况规范化扫描时间上界：委托给核心验证器，O(n)。
     * 线程安全：无状态控制器，线程安全。
     * 密钥轮换契约：使用服务层的多版本密钥支持。
     */
    @PostMapping("/verify/{configId}")
    public ResponseEntity<WHookSigApiResponse<WHookSigVerifyResultData>> verify(
            @PathVariable String configId,
            HttpServletRequest request
    ) {
        try {
            Map<String, String> headers = extractHeaders(request);
            byte[] rawBody = StreamUtils.copyToByteArray(request.getInputStream());

            WHookSigVerificationResult result = service.verify(configId, headers, rawBody);

            if (result.valid()) {
                String bodyDigest = computeBodyDigest(rawBody);
                return ResponseEntity.ok(WHookSigApiResponse.success(
                        WHookSigVerifyResultData.of(true, result.matchedKeyVersion(), bodyDigest)
                ));
            } else {
                return ResponseEntity.badRequest()
                        .body(WHookSigApiResponse.error(result.errorCode(), result.errorMessage()));
            }

        } catch (WHookSigException e) {
            return ResponseEntity.badRequest()
                    .body(WHookSigApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(WHookSigApiResponse.error("INTERNAL_ERROR", e.getMessage()));
        }
    }

    /**
     * 提取请求头。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：O(n)，n 为请求头数量。
     * 线程安全：无状态，线程安全。
     */
    private Map<String, String> extractHeaders(HttpServletRequest request) {
        Map<String, String> headers = new HashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            headers.put(name, request.getHeader(name));
        }
        return Collections.unmodifiableMap(headers);
    }

    /**
     * 计算体摘要（SHA-256 hex）。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：仅在本方法中使用，不持久化。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：无状态，线程安全。
     */
    private String computeBodyDigest(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawBody);
            return bytesToHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return null;
        }
    }

    /**
     * 字节数组转十六进制字符串。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：O(n)，n 为字节数组长度。
     * 线程安全：无状态，线程安全。
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
