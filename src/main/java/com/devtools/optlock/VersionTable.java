package com.devtools.optlock;

import java.util.Optional;

public interface VersionTable {

    /**
     * 获取实体当前版本。
     * 数值与字符串版本比较契约：以 VersionComparer.compare 统一处理。
     * 并发下可见性：依赖底层存储的一致性保证。
     * 最坏情况访问次数：单次读取。
     *
     * @param entityKey 实体键
     * @return 当前版本（可选，缺失时返回 empty）
     */
    Optional<Object> getCurrentVersion(String entityKey);

    /**
     * 尝试比较并设置版本。
     * 数值与字符串版本比较契约：期望版本需与当前版本完全匹配才成功。
     * 并发下可见性：使用原子操作保证 CAS 语义。
     * 最坏情况写入次数：1 次成功写入或 0 次冲突时。
     *
     * @param entityKey    实体键
     * @param expectVersion 期望版本
     * @param newVersion  新版本
     * @return 是否成功
     */
    boolean compareAndSet(String entityKey, Object expectVersion, Object newVersion);

    /**
     * 强制设置版本（无比较）。
     * 用于初始化或回滚场景。
     *
     * @param entityKey 实体键
     * @param version   版本值
     */
    void set(String entityKey, Object version);

    /**
     * 删除版本记录。
     *
     * @param entityKey 实体键
     */
    void remove(String entityKey);

    /**
     * 清空所有记录。
     */
    void clear();
}
