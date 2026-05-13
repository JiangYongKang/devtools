package com.devtools.uploadmime.api;

import java.util.List;

/**
 * 上传 MIME 校验 HTTP API 请求。
 * 
 * 契约：
 * - 字段定义与 DOC 一致
 * - 单次分块元数据条数有上界
 * 
 * 线程安全：不可变记录，并发安全
 */
public record UploadMimeApiRequest(
        String filename,
        String declaredContentType,
        Long contentLength,
        String headerBytesBase64,
        List<ChunkSummary> chunkSummaries
) {

    /**
     * 分块摘要。
     * 用于边车病毒扫描联调和多段上传校验
     * 最坏情况复杂度：O(1) 构造
     */
    public record ChunkSummary(
            Integer index,
            Long chunkSize,
            String chunkDigest
    ) {
    }
}
