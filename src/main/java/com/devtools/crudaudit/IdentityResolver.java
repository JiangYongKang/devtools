package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：身份解析器接口，定义获取当前调用方身份的能力。
 * 浅拷贝与深路径写入：返回值为不可变字符串或对象。
 * 时钟单调与最坏情况：O(1) 解析。
 * 线程安全：实现类应保证线程安全。
 */
public interface IdentityResolver {

    /**
     * 字段覆盖顺序：获取当前身份 ID。
     * 浅拷贝与深路径写入：返回字符串不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：必须线程安全。
     */
    String getCurrentIdentity();

    /**
     * 字段覆盖顺序：获取身份来源类型（USER/SYSTEM/ANONYMOUS）。
     * 浅拷贝与深路径写入：返回字符串不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：必须线程安全。
     */
    String getAuthSource();

    /**
     * 字段覆盖顺序：是否已认证。
     * 浅拷贝与深路径写入：返回基本类型。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：必须线程安全。
     */
    boolean isAuthenticated();

    /**
     * 字段覆盖顺序：测试用固定身份解析器，支持进程内单测替身。
     * 浅拷贝与深路径写入：所有字段为不可变字符串或基本类型。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：volatile 保证可见性，无锁读取安全。
     * 只读策略快照：认证状态和身份可通过 set 方法调整（测试专用）。
     */
    class FixedIdentityResolver implements IdentityResolver {

        private volatile String identity;
        private volatile String authSource;
        private volatile boolean authenticated;

        /**
         * 字段覆盖顺序：默认匿名身份。
         * 浅拷贝与深路径写入：字符串不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 字段。
         */
        public FixedIdentityResolver() {
            this(null, AuditConfig.AUTH_SOURCE_ANONYMOUS, false);
        }

        /**
         * 字段覆盖顺序：使用指定身份初始化。
         * 浅拷贝与深路径写入：字符串不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 字段。
         */
        public FixedIdentityResolver(String identity, String authSource, boolean authenticated) {
            this.identity = identity;
            this.authSource = authSource != null ? authSource : AuditConfig.AUTH_SOURCE_ANONYMOUS;
            this.authenticated = authenticated;
        }

        @Override
        public String getCurrentIdentity() {
            return identity;
        }

        @Override
        public String getAuthSource() {
            return authSource;
        }

        @Override
        public boolean isAuthenticated() {
            return authenticated;
        }

        /**
         * 字段覆盖顺序：设置身份信息。
         * 浅拷贝与深路径写入：字符串不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 写入，测试专用。
         */
        public void setIdentity(String identity, String authSource, boolean authenticated) {
            this.identity = identity;
            this.authSource = authSource != null ? authSource : AuditConfig.AUTH_SOURCE_ANONYMOUS;
            this.authenticated = authenticated;
        }

        /**
         * 字段覆盖顺序：设置为已认证用户。
         * 浅拷贝与深路径写入：字符串不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 写入。
         */
        public void setUser(String userId) {
            this.identity = userId;
            this.authSource = AuditConfig.AUTH_SOURCE_USER;
            this.authenticated = true;
        }

        /**
         * 字段覆盖顺序：设置为系统身份。
         * 浅拷贝与深路径写入：使用常量字符串。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 写入。
         */
        public void setSystem() {
            this.identity = AuditConfig.SYSTEM_IDENTITY;
            this.authSource = AuditConfig.AUTH_SOURCE_SYSTEM;
            this.authenticated = true;
        }

        /**
         * 字段覆盖顺序：设置为匿名。
         * 浅拷贝与深路径写入：字符串不可变。
         * 时钟单调与最坏情况：O(1)。
         * 线程安全：volatile 写入。
         */
        public void setAnonymous() {
            this.identity = null;
            this.authSource = AuditConfig.AUTH_SOURCE_ANONYMOUS;
            this.authenticated = false;
        }
    }
}
