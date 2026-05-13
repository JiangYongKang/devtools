package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：字段名枚举，定义审计字段的固定名称。
 * 浅拷贝与深路径写入：枚举为不可变值，按引用传递无拷贝。
 * 时钟单调与最坏情况：O(1)。
 * 线程安全：枚举天然线程安全，只读策略快照。
 */
public enum AuditFieldConfig {

    CREATED_BY("createdBy"),
    UPDATED_BY("updatedBy"),
    CREATED_AT("createdAt"),
    UPDATED_AT("updatedAt"),
    DELETED("deleted"),
    DELETED_BY("deletedBy"),
    DELETED_AT("deletedAt"),
    OP_MODE("_opMode"),
    TZ_OFFSET("_tzOffset"),
    AUTH_SOURCE("_authSource"),
    FILL_VERSION("_fillVersion");

    private final String fieldName;

    /**
     * 字段覆盖顺序：设置字段名常量。
     * 浅拷贝与深路径写入：字符串按值传递。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：枚举构造在类加载时完成。
     */
    AuditFieldConfig(String fieldName) {
        this.fieldName = fieldName;
    }

    public String fieldName() {
        return fieldName;
    }
}
