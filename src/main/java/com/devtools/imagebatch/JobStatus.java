package com.devtools.imagebatch;

/**
 * 批处理任务状态枚举。
 * 
 * 契约：
 * - 面向运营与风控，语义明确可查询
 * - 排队、进行中、部分失败、终态与取消中语义
 * - 取消后已提交子项的终态可推演
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum JobStatus {

    /**
     * 任务已提交，等待调度。
     * 子项尚未开始处理
     */
    QUEUED,

    /**
     * 任务正在处理中。
     * 至少有一个子项正在处理
     */
    IN_PROGRESS,

    /**
     * 任务正在取消中。
     * 取消请求已接收，等待正在处理的子项完成或中断
     */
    CANCELLING,

    /**
     * 任务成功完成。
     * 所有子项均处理成功
     */
    SUCCEEDED,

    /**
     * 任务部分失败。
     * 部分子项失败，部分成功
     */
    PARTIAL_FAILED,

    /**
     * 任务失败。
     * 所有子项均失败或任务被取消
     */
    FAILED,

    /**
     * 任务已取消。
     * 取消完成，已提交子项状态已确定
     */
    CANCELLED;

    /**
     * 判断是否为终态。
     * 终态后状态不再变化
     * 最坏情况复杂度：O(1)
     */
    public boolean isTerminal() {
        return this == SUCCEEDED || this == PARTIAL_FAILED || this == FAILED || this == CANCELLED;
    }

    /**
     * 判断是否可取消。
     * 仅非终态可取消
     * 最坏情况复杂度：O(1)
     */
    public boolean canCancel() {
        return this == QUEUED || this == IN_PROGRESS;
    }
}
