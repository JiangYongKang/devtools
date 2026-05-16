package com.devtools.imagebatch;

/**
 * 子项处理状态枚举。
 * 
 * 契约：
 * - 与父任务状态关联，可聚合
 * - 取消后已提交子项的终态可推演
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum ItemStatus {

    /**
     * 子项排队中。
     * 尚未开始处理
     */
    QUEUED,

    /**
     * 子项处理中。
     */
    PROCESSING,

    /**
     * 子项成功。
     */
    SUCCEEDED,

    /**
     * 子项失败。
     */
    FAILED,

    /**
     * 子项被跳过。
     * 因父任务取消或前置条件不满足而未处理
     */
    SKIPPED,

    /**
     * 子项被取消。
     * 处理中被中断
     */
    CANCELLED;

    /**
     * 判断是否为终态。
     * 最坏情况复杂度：O(1)
     */
    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == SKIPPED || this == CANCELLED;
    }
}
