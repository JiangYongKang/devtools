package com.devtools.cryptorotate;

import java.util.List;

/**
 * 批量密钥生成结果（服务层）。
 * 线程安全：record 不可变，线程安全。
 */
public record BatchKeyResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int errorCount,
        String templateVersion,
        String batchDigest,
        List<KeyResult> items
) {}
