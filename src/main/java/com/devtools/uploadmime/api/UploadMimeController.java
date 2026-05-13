package com.devtools.uploadmime.api;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.devtools.uploadmime.UploadMimeException;
import com.devtools.uploadmime.UploadMimeMagicRegistry;
import com.devtools.uploadmime.UploadMimePolicy;
import com.devtools.uploadmime.UploadMimeRequest;
import com.devtools.uploadmime.UploadMimeResult;
import com.devtools.uploadmime.UploadMimeService;

/**
 * 上传 MIME 校验 HTTP 控制器。
 * 
 * 契约：
 * - 所有业务逻辑委托给 UploadMimeService，不重复维护规则表
 * - 查表逻辑单源，HTTP 层仅做参数转换和响应封装
 * - 冲突仲裁与 Service 层保持一致
 * 
 * 线程安全：无状态，并发安全
 */
@RestController
@RequestMapping("/api/uploadmime")
public class UploadMimeController {

    private final UploadMimeService uploadMimeService;

    @Autowired
    public UploadMimeController(UploadMimeService uploadMimeService) {
        this.uploadMimeService = uploadMimeService;
    }

    /**
     * 执行上传 MIME 校验。
     * Base64 解码头字节，转换为 Service 层请求
     * 头切片长度假设：headerBytesBase64 解码后至少 4 字节
     * 最坏情况复杂度：O(M + E)，M 为魔数表条目数，E 为扩展名候选数
     */
    @PostMapping("/check")
    public ResponseEntity<UploadMimeApiResponse<UploadMimeApiResponse.CheckResult>> check(
            @RequestBody UploadMimeApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(UploadMimeApiResponse.error("NULL_INPUT", "Request cannot be null"));
            }

            byte[] headerBytes = decodeHeaderBytes(request.headerBytesBase64());

            List<UploadMimeRequest.ChunkSummary> chunkSummaries = null;
            if (request.chunkSummaries() != null) {
                chunkSummaries = new ArrayList<>();
                for (UploadMimeApiRequest.ChunkSummary cs : request.chunkSummaries()) {
                    chunkSummaries.add(new UploadMimeRequest.ChunkSummary(
                            cs.index() != null ? cs.index() : 0,
                            cs.chunkSize() != null ? cs.chunkSize() : 0L,
                            cs.chunkDigest()
                    ));
                }
            }

            UploadMimeRequest serviceRequest = new UploadMimeRequest(
                    request.filename(),
                    request.declaredContentType(),
                    request.contentLength() != null ? request.contentLength() : 0L,
                    headerBytes,
                    chunkSummaries
            );

            UploadMimeResult result = uploadMimeService.check(serviceRequest);

            UploadMimeApiResponse.CheckResult apiResult = new UploadMimeApiResponse.CheckResult(
                    result.allowed(),
                    result.policyVersion(),
                    result.detectedMimeType(),
                    result.declaredMimeType(),
                    result.conflictStatus() != null ? result.conflictStatus().name() : null,
                    result.rejectionReason(),
                    result.retryHint(),
                    result.violatedRules()
            );

            return ResponseEntity.ok(UploadMimeApiResponse.success(apiResult));
        } catch (UploadMimeException e) {
            return ResponseEntity.badRequest()
                    .body(UploadMimeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UploadMimeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 获取策略元信息。
     * 用于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    @GetMapping("/policy")
    public ResponseEntity<UploadMimeApiResponse<UploadMimeApiResponse.PolicyMeta>> getPolicy() {
        UploadMimePolicy policy = uploadMimeService.getPolicy();
        List<String> allowedExtList = new ArrayList<>(policy.allowedExtensions());
        allowedExtList.sort(String::compareTo);

        UploadMimeApiResponse.PolicyMeta meta = new UploadMimeApiResponse.PolicyMeta(
                policy.policyVersion(),
                policy.magicTableVersion(),
                policy.maxContentLengthBytes(),
                policy.maxChunkCount(),
                policy.maxProbeDepth(),
                allowedExtList
        );

        return ResponseEntity.ok(UploadMimeApiResponse.success(meta));
    }

    /**
     * Base64 解码头字节。
     * 解码失败抛出非法参数异常
     * 最坏情况复杂度：O(N)，N 为 Base64 字符串长度
     */
    private byte[] decodeHeaderBytes(String headerBytesBase64) {
        if (headerBytesBase64 == null || headerBytesBase64.trim().isEmpty()) {
            throw new IllegalArgumentException("headerBytesBase64 is required");
        }
        try {
            return Base64.getDecoder().decode(headerBytesBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid Base64 encoding for headerBytes");
        }
    }
}
