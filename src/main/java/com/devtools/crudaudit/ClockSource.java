package com.devtools.crudaudit;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * 字段覆盖顺序：时钟源接口，定义获取当前时间的能力。
 * 浅拷贝与深路径写入：Instant 和 ZoneId 为不可变对象。
 * 时钟单调与最坏情况：O(1) 获取时间。
 * 线程安全：实现类应保证线程安全。
 */
public interface ClockSource {

    /**
     * 字段覆盖顺序：返回当前时间戳。
     * 浅拷贝与深路径写入：返回 Instant 不可变对象。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：必须线程安全。
     */
    Instant now();

    /**
     * 字段覆盖顺序：返回时区 ID。
     * 浅拷贝与深路径写入：返回 ZoneId 不可变对象。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：必须线程安全。
     */
    ZoneId zone();

    /**
     * 字段覆盖顺序：默认实现使用系统时钟，UTC 时区。
     * 浅拷贝与深路径写入：所有返回值不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：基于 System 时钟，线程安全。
     * 只读策略快照：时区在构造时固定。
     */
    class SystemClockSource implements ClockSource {

        private final ZoneId zoneId;

        /**
         * 字段覆盖顺序：默认 UTC 时区。
         * 浅拷贝与深路径写入：ZoneId 不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：构造时初始化，无可变状态。
         */
        public SystemClockSource() {
            this.zoneId = ZoneId.of(AuditConfig.DEFAULT_TIMEZONE);
        }

        /**
         * 字段覆盖顺序：使用指定时区。
         * 浅拷贝与深路径写入：ZoneId 不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：构造时初始化。
         */
        public SystemClockSource(ZoneId zoneId) {
            this.zoneId = zoneId != null ? zoneId : ZoneId.of(AuditConfig.DEFAULT_TIMEZONE);
        }

        @Override
        public Instant now() {
            return Instant.now();
        }

        @Override
        public ZoneId zone() {
            return zoneId;
        }
    }

    /**
     * 字段覆盖顺序：测试用固定时钟源，支持进程内单测替身。
     * 浅拷贝与深路径写入：Instant 和 ZoneId 不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：使用 volatile 保证可见性，无锁读取安全。
     * 只读策略快照：时区不可变，时间可通过 setNow 调整（测试专用）。
     */
    class FixedClockSource implements ClockSource {

        private volatile Instant fixedInstant;
        private final ZoneId zoneId;

        /**
         * 字段覆盖顺序：初始时间为 1970-01-01，UTC 时区。
         * 浅拷贝与深路径写入：所有值不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 字段可见性保证。
         */
        public FixedClockSource() {
            this(Instant.EPOCH, ZoneId.of(AuditConfig.DEFAULT_TIMEZONE));
        }

        /**
         * 字段覆盖顺序：使用指定初始时间和时区。
         * 浅拷贝与深路径写入：参数为不可变对象。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 字段。
         */
        public FixedClockSource(Instant fixedInstant, ZoneId zoneId) {
            this.fixedInstant = fixedInstant != null ? fixedInstant : Instant.EPOCH;
            this.zoneId = zoneId != null ? zoneId : ZoneId.of(AuditConfig.DEFAULT_TIMEZONE);
        }

        @Override
        public Instant now() {
            return fixedInstant;
        }

        @Override
        public ZoneId zone() {
            return zoneId;
        }

        /**
         * 字段覆盖顺序：设置新的固定时间。
         * 浅拷贝与深路径写入：Instant 不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 写入，测试专用。
         */
        public void setNow(Instant instant) {
            this.fixedInstant = instant != null ? instant : Instant.EPOCH;
        }

        /**
         * 字段覆盖顺序：推进固定时间。
         * 浅拷贝与深路径写入：返回新的 Instant。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：基于 getAndSet 逻辑，volatile 可见。
         */
        public void advanceMillis(long millis) {
            this.fixedInstant = fixedInstant.plusMillis(millis);
        }

        /**
         * 字段覆盖顺序：获取时区偏移秒数。
         * 浅拷贝与深路径写入：ZoneOffset 不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：无共享可变状态。
         */
        public ZoneOffset getOffset() {
            return zoneId.getRules().getOffset(fixedInstant);
        }
    }
}
