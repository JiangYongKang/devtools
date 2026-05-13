package com.devtools.uploadmime;

import java.util.List;

/**
 * 上传 MIME 校验请求。
 * 
 * 契约：
 * - 单次分块元数据条数有上界，默认面向高滥用流量
 * - 声明类型不可信，须与魔数交叉校验
 * 
 * 线程安全：不可变记录，并发安全
 */
public record UploadMimeRequest(
        String filename,
        String declaredContentType,
        long contentLength,
        byte[] headerBytes,
        List<ChunkSummary> chunkSummaries
) {

    /**
     * 分块摘要。
     * 用于边车病毒扫描联调和多段上传校验
     * 最坏情况复杂度：O(1) 构造
     */
    public record ChunkSummary(
            int index,
            long chunkSize,
            String chunkDigest
    ) {
    }
}
