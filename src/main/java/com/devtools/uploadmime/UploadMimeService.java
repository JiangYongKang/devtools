package com.devtools.uploadmime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * 上传 MIME 校验核心服务。
 * 
 * 契约：
 * - 魔数探测、策略合并、对外门面同源
 * - 禁止在适配层复制第二套冲突仲裁
 * - 判定结果在拒绝原因与可重试提示上可对账
 * 
 * 线程安全：
 * - 服务无状态，所有方法只读
 * - 底层魔数表静态初始化后冻结，不可修改
 * - 多线程并发调用安全
 * 
 * 最坏情况复杂度说明：
 * - 单次校验：O(M + E)，M 为魔数表条目数（约 15），E 为扩展名候选数（约 1-3）
 * - 近似常量时间，适合高滥用流量场景
 */
@Service
public class UploadMimeService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_HEADER = "INVALID_HEADER";
    private static final String ERROR_CODE_EXTENSION_NOT_ALLOWED = "EXTENSION_NOT_ALLOWED";
    private static final String ERROR_CODE_CONTENT_TOO_LARGE = "CONTENT_TOO_LARGE";
    private static final String ERROR_CODE_TOO_MANY_CHUNKS = "TOO_MANY_CHUNKS";
    private static final String ERROR_CODE_TYPE_CONFLICT = "TYPE_CONFLICT";
    private static final String ERROR_CODE_PROBE_DEPTH_EXCEEDED = "PROBE_DEPTH_EXCEEDED";
    private static final String ERROR_CODE_PROBE_FAILED = "PROBE_FAILED";
    private static final String ERROR_CODE_DECLARED_NOT_TRUSTED = "DECLARED_NOT_TRUSTED";

    private final UploadMimePolicy policy;

    /**
     * 默认构造函数。
     * 使用默认策略，策略版本固定便于多实例对齐
     * 最坏情况复杂度：O(1)
     */
    public UploadMimeService() {
        this.policy = UploadMimePolicy.defaultPolicy();
    }

    /**
     * 带策略构造函数。
     * 允许注入自定义策略，便于单测使用替身魔数表
     * 最坏情况复杂度：O(1)
     */
    public UploadMimeService(UploadMimePolicy policy) {
        this.policy = policy != null ? policy : UploadMimePolicy.defaultPolicy();
    }

    /**
     * 执行上传 MIME 校验。
     * 校验顺序：分块数量 -> 大小 -> 扩展名白名单 -> 魔数探测 -> 冲突仲裁
     * 头切片长度假设：headerBytes 至少 4 字节，不足则视为探测失败
     * 最坏情况复杂度：O(M + E)，M 为魔数表条目数，E 为扩展名候选数
     * 
     * @param request 校验请求
     * @return 校验结果
     */
    public UploadMimeResult check(UploadMimeRequest request) {
        List<String> violatedRules = new ArrayList<>();
        String rejectionReason = null;
        String retryHint = null;

        validateInput(request);

        if (request.chunkSummaries() != null && request.chunkSummaries().size() > policy.maxChunkCount()) {
            throw new UploadMimeException(
                    ERROR_CODE_TOO_MANY_CHUNKS,
                    "Chunk count exceeds limit: " + request.chunkSummaries().size() + " > " + policy.maxChunkCount(),
                    "Maximum chunk count is " + policy.maxChunkCount()
            );
        }

        if (request.contentLength() > policy.maxContentLengthBytes()) {
            throw new UploadMimeException(
                    ERROR_CODE_CONTENT_TOO_LARGE,
                    "Content length exceeds limit: " + request.contentLength() + " > " + policy.maxContentLengthBytes(),
                    "Maximum content length is " + policy.maxContentLengthBytes() + " bytes"
            );
        }

        String extension = UploadMimeMagicRegistry.extractExtension(request.filename());
        if (extension == null || !policy.allowedExtensions().contains(UploadMimeMagicRegistry.normalizeExtension(extension))) {
            throw new UploadMimeException(
                    ERROR_CODE_EXTENSION_NOT_ALLOWED,
                    "Extension not allowed: " + extension,
                    "Allowed extensions: " + policy.allowedExtensions()
            );
        }

        String declaredMime = UploadMimeMagicRegistry.normalizeMimeType(request.declaredContentType());
        String detectedMime = null;
        UploadMimeResult.ConflictStatus conflictStatus = UploadMimeResult.ConflictStatus.UNKNOWN;

        try {
            detectedMime = detectWithDepth(request.headerBytes(), 0, null);
        } catch (UploadMimeException e) {
            if (ERROR_CODE_PROBE_DEPTH_EXCEEDED.equals(e.getErrorCode())) {
                throw e;
            }
            throw new UploadMimeException(
                    ERROR_CODE_PROBE_FAILED,
                    "Magic number probe failed",
                    e.getMessage()
            );
        }

        if (detectedMime != null && !policy.allowedMimeTypes().contains(detectedMime)) {
            throw new UploadMimeException(
                    ERROR_CODE_EXTENSION_NOT_ALLOWED,
                    "Detected MIME type not allowed: " + detectedMime,
                    "Allowed MIME types: " + policy.allowedMimeTypes()
            );
        }

        conflictStatus = resolveConflict(declaredMime, detectedMime, extension);

        if (conflictStatus == UploadMimeResult.ConflictStatus.CONFLICT) {
            throw new UploadMimeException(
                    ERROR_CODE_TYPE_CONFLICT,
                    "Declared type conflicts with magic number detection",
                    "Declared: " + declaredMime + ", Detected: " + detectedMime
            );
        }

        if (conflictStatus == UploadMimeResult.ConflictStatus.DECLARED_ONLY) {
            throw new UploadMimeException(
                    ERROR_CODE_DECLARED_NOT_TRUSTED,
                    "Declared type not verified by magic number",
                    "Magic number detection failed, cannot trust declared type: " + declaredMime
            );
        }

        return new UploadMimeResult(
                true,
                policy.policyVersion(),
                detectedMime,
                declaredMime,
                conflictStatus,
                null,
                null,
                Collections.unmodifiableList(violatedRules)
        );
    }

    /**
     * 嵌套深度探测。
     * 防止容器内递归探测栈溢出，深度上界与 DOC 一致
     * 头切片长度假设：headerBytes 至少 4 字节
     * 最坏情况复杂度：O(D * M)，D 为探测深度上界（默认 3），M 为魔数表条目数
     * 
     * @param headerBytes 文件头字节
     * @param depth 当前探测深度
     * @return 探测到的 MIME 类型
     */
    private String detectWithDepth(byte[] headerBytes, int depth, String previousMime) {
        if (depth >= policy.maxProbeDepth()) {
            throw new UploadMimeException(
                    ERROR_CODE_PROBE_DEPTH_EXCEEDED,
                    "Probe depth exceeded: " + depth + " >= " + policy.maxProbeDepth(),
                    "Maximum probe depth is " + policy.maxProbeDepth()
            );
        }

        String mime = UploadMimeMagicRegistry.detectMimeType(headerBytes);

        if (mime == null) {
            return null;
        }

        if (isContainerType(mime) && !mime.equals(previousMime)) {
            return detectContainerInner(headerBytes, depth + 1, mime);
        }

        return mime;
    }

    /**
     * 判断是否为容器类型（压缩包、文档容器等）。
     * 用于决定是否进行嵌套探测
     * 最坏情况复杂度：O(1)
     */
    private boolean isContainerType(String mimeType) {
        return "application/zip".equals(mimeType)
                || "application/gzip".equals(mimeType)
                || "application/x-7z-compressed".equals(mimeType);
    }

    /**
     * 容器内类型探测（简化版，供单测使用）。
     * 真实实现需要解压解析，此处简化为深度递进
     * 头切片长度假设：headerBytes 至少 4 字节
     * 最坏情况复杂度：O(M)，M 为魔数表条目数
     */
    private String detectContainerInner(byte[] headerBytes, int depth, String previousMime) {
        return detectWithDepth(headerBytes, depth, previousMime);
    }

    /**
     * 冲突仲裁。
     * 魔数优先，声明不可信，冲突显式报告
     * 最坏情况复杂度：O(E)，E 为扩展名候选列表长度（通常 1-3）
     */
    private UploadMimeResult.ConflictStatus resolveConflict(
            String declaredMime,
            String detectedMime,
            String extension
    ) {
        boolean hasDeclared = declaredMime != null && !declaredMime.isEmpty();
        boolean hasDetected = detectedMime != null && !detectedMime.isEmpty();

        if (!hasDeclared && !hasDetected) {
            return UploadMimeResult.ConflictStatus.UNKNOWN;
        }

        if (hasDeclared && !hasDetected) {
            return UploadMimeResult.ConflictStatus.DECLARED_ONLY;
        }

        if (!hasDeclared && hasDetected) {
            return UploadMimeResult.ConflictStatus.MAGIC_ONLY;
        }

        if (declaredMime.equals(detectedMime)) {
            return UploadMimeResult.ConflictStatus.AGREED;
        }

        boolean isExtensionConsistent = UploadMimeMagicRegistry.areMimeAndExtensionConsistent(detectedMime, extension);
        return isExtensionConsistent ? UploadMimeResult.ConflictStatus.CONFLICT : UploadMimeResult.ConflictStatus.CONFLICT;
    }

    /**
     * 验证输入参数。
     * 短路策略：任一非法条件触发即抛出异常
     * 最坏情况复杂度：O(1)
     */
    private void validateInput(UploadMimeRequest request) {
        if (request == null) {
            throw new UploadMimeException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.filename() == null || request.filename().trim().isEmpty()) {
            throw new UploadMimeException(ERROR_CODE_NULL_INPUT, "Filename is required");
        }
        if (request.headerBytes() == null) {
            throw new UploadMimeException(ERROR_CODE_INVALID_HEADER, "Header bytes cannot be null");
        }
        if (request.headerBytes().length < 4) {
            throw new UploadMimeException(
                    ERROR_CODE_INVALID_HEADER,
                    "Header bytes too short: " + request.headerBytes().length + " < 4",
                    "Minimum header length is 4 bytes for magic number detection"
            );
        }
        if (request.contentLength() < 0) {
            throw new UploadMimeException(ERROR_CODE_NULL_INPUT, "Content length cannot be negative");
        }
    }

    /**
     * 获取当前策略。
     * 只读快照，不可修改
     * 最坏情况复杂度：O(1)
     */
    public UploadMimePolicy getPolicy() {
        return policy;
    }

    /**
     * 获取策略版本。
     * 便于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    public static String getDefaultPolicyVersion() {
        return UploadMimePolicy.DEFAULT_POLICY_VERSION;
    }

    /**
     * 获取魔数表版本。
     * 便于多实例校验结果对齐
     * 最坏情况复杂度：O(1)
     */
    public static String getDefaultMagicTableVersion() {
        return UploadMimePolicy.DEFAULT_MAGIC_TABLE_VERSION;
    }
}
