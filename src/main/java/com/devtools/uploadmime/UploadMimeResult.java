package com.devtools.uploadmime;

import java.util.List;

/**
 * 上传 MIME 校验结果。
 * 
 * 契约：
 * - 判定结果在拒绝原因与可重试提示上可对账
 * - 冲突时显式报告，禁止静默采信客户端声明
 * 
 * 线程安全：不可变记录，并发安全
 */
public record UploadMimeResult(
        boolean allowed,
        String policyVersion,
        String detectedMimeType,
        String declaredMimeType,
        ConflictStatus conflictStatus,
        String rejectionReason,
        String retryHint,
        List<String> violatedRules
) {

    /**
     * 冲突状态。
     * 魔数优先，声明不可信，二者冲突显式报告
     * 最坏情况复杂度：O(1) 枚举比较
     */
    public enum ConflictStatus {
        AGREED,
        DECLARED_ONLY,
        MAGIC_ONLY,
        CONFLICT,
        UNKNOWN
    }
}
