package com.devtools.optlock;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 内存版本表实现。
 * 线程安全：使用 ConcurrentHashMap + 细粒度锁保证线程安全。
 * 数值与字符串版本比较契约：通过 VersionComparer.compareEquals 进行值比较，
 *   Integer(1) 与 Long(1L) 视为相等，避免 AtomicReference.compareAndSet 的引用相等问题。
 * 最坏情况访问次数：
 *   - getCurrentVersion: 1 次读取
 *   - compareAndSet: 1 次锁获取 + 1 次比较 + 1 次写入（成功时）
 */
public class InMemoryVersionTable implements VersionTable {

    private final ConcurrentHashMap<String, Object> versionMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantLock> lockMap = new ConcurrentHashMap<>();

    /**
     * 获取当前版本。
     * 数值与字符串版本比较契约：返回原始对象，由调用方通过 VersionComparer 统一比较。
     * 并发下可见性：ConcurrentHashMap 保证可见性。
     * 最坏情况访问次数：1 次读取。
     *
     * @param entityKey 实体键
     * @return 当前版本（可选，缺失时返回 empty）
     */
    @Override
    public Optional<Object> getCurrentVersion(String entityKey) {
        return Optional.ofNullable(versionMap.get(entityKey));
    }

    /**
     * 比较并设置版本。
     * 数值与字符串版本比较契约：通过 VersionComparer.compareEquals 进行值比较，
     *   Integer(1) == Long(1L) 视为相等，Integer(1) != String("1") 视为不相等。
     * 并发下可见性：使用细粒度锁保证同一键的操作互斥。
     * 最坏情况写入次数：1 次写入（成功时），冲突时 0 次。
     *
     * @param entityKey    实体键
     * @param expectVersion 期望版本
     * @param newVersion  新版本
     * @return 是否成功
     */
    @Override
    public boolean compareAndSet(String entityKey, Object expectVersion, Object newVersion) {
        ReentrantLock lock = lockMap.computeIfAbsent(entityKey, k -> new ReentrantLock());
        lock.lock();
        try {
            Object current = versionMap.get(entityKey);
            if (!VersionComparer.compareEquals(current, expectVersion)) {
                return false;
            }
            if (newVersion == null) {
                versionMap.remove(entityKey);
            } else {
                versionMap.put(entityKey, newVersion);
            }
            return true;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 强制设置版本（无比较）。
     * 并发下可见性：使用细粒度锁保证互斥。
     *
     * @param entityKey 实体键
     * @param version   版本值
     */
    @Override
    public void set(String entityKey, Object version) {
        ReentrantLock lock = lockMap.computeIfAbsent(entityKey, k -> new ReentrantLock());
        lock.lock();
        try {
            if (version == null) {
                versionMap.remove(entityKey);
            } else {
                versionMap.put(entityKey, version);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void remove(String entityKey) {
        ReentrantLock lock = lockMap.computeIfAbsent(entityKey, k -> new ReentrantLock());
        lock.lock();
        try {
            versionMap.remove(entityKey);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void clear() {
        versionMap.clear();
        lockMap.clear();
    }
}
