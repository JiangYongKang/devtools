package com.devtools.cryptorotate;

/**
 * 弃用警告级别枚举。
 * 线程安全：枚举类线程安全，只读。
 * 弃用日历快照：此枚举为弃用日历的警告级别定义。
 */
public enum DeprecationLevel {

    /** 无弃用警告，当前推荐算法 */
    NONE,

    /** 警告级别，算法仍可用但建议迁移 */
    WARNING,

    /** 严重级别，算法即将或已被 NIST 等标准弃用 */
    CRITICAL;

    /**
     * 判断是否存在弃用警告。
     * 随机源质量假设：仅读枚举，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：布尔值。
     */
    public boolean hasWarning() {
        return this != NONE;
    }
}
