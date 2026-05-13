package com.devtools.uploadmime;

import java.util.Collections;
import java.util.Set;

/**
 * 上传 MIME 校验策略。
 * 
 * 契约：
 * - 魔数表版本、允许扩展名集合、单文件最大字节固定
 * - 嵌套压缩或容器内类型探测深度上界固定
 * - 策略热更可见性与 DOC 对齐
 * 
 * 线程安全：不可变记录，并发安全；只读魔数表快照
 */
public record UploadMimePolicy(
        String policyVersion,
        String magicTableVersion,
        Set<String> allowedExtensions,
        Set<String> allowedMimeTypes,
        long maxContentLengthBytes,
        int maxChunkCount,
        int maxProbeDepth
) {

    /**
     * 默认策略版本与 DOC 一致。
     * 常量时间构造，无动态加载
     * 最坏情况复杂度：O(1)
     */
    public static final String DEFAULT_POLICY_VERSION = "1.0.0";

    /**
     * 默认魔数表版本。
     * 便于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    public static final String DEFAULT_MAGIC_TABLE_VERSION = "2024.01";

    /**
     * 默认单文件最大字节数。
     * 与 DOC 一致，默认面向高滥用流量
     * 最坏情况复杂度：O(1)
     */
    public static final long DEFAULT_MAX_CONTENT_LENGTH = 100 * 1024 * 1024;

    /**
     * 默认单次分块元数据条数上界。
     * 防止滥用，单次请求分块数量有限
     * 最坏情况复杂度：O(1)
     */
    public static final int DEFAULT_MAX_CHUNK_COUNT = 50;

    /**
     * 默认嵌套探测深度上界。
     * 与 DOC 与错误体一致，防止递归栈溢出
     * 最坏情况复杂度：O(1)
     */
    public static final int DEFAULT_MAX_PROBE_DEPTH = 3;

    /**
     * 创建默认策略。
     * 策略版本固定，便于跨实例校验对齐
     * 最坏情况复杂度：O(1)
     */
    public static UploadMimePolicy defaultPolicy() {
        return new UploadMimePolicy(
                DEFAULT_POLICY_VERSION,
                DEFAULT_MAGIC_TABLE_VERSION,
                Collections.unmodifiableSet(UploadMimeMagicRegistry.getAllowedExtensions()),
                Collections.unmodifiableSet(UploadMimeMagicRegistry.getAllowedMimeTypes()),
                DEFAULT_MAX_CONTENT_LENGTH,
                DEFAULT_MAX_CHUNK_COUNT,
                DEFAULT_MAX_PROBE_DEPTH
        );
    }
}
