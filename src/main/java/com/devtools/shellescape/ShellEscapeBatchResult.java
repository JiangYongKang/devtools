package com.devtools.shellescape;

import java.util.List;

/**
 * 批量 Shell 转义结果记录。
 *
 * <p>包含批量统计信息和逐项结果，便于审计和错误定位。
 *
 * <p>线程安全：record 类型不可变，线程安全。
 *
 * @since 1.0
 */
public record ShellEscapeBatchResult(
        /**
         * 是否全部成功。
         */
        boolean allSuccess,

        /**
         * 总条目数。
         */
        int totalCount,

        /**
         * 成功数。
         */
        int successCount,

        /**
         * 失败数。
         */
        int failureCount,

        /**
         * 逐项结果列表，保持输入顺序。
         */
        List<BatchResultItem> items
) {

    /**
     * 批量结果单项记录。
     *
     * @param index 原始输入索引（从 0 开始）
     * @param success 本项是否成功
     * @param result 成功时的转义结果
     * @param errorCode 失败时的错误码
     * @param errorMessage 失败时的错误信息
     */
    public record BatchResultItem(
            int index,
            boolean success,
            ShellEscapeResult result,
            String errorCode,
            String errorMessage
    ) {
    }
}
