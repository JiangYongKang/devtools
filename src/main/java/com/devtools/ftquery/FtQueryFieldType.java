package com.devtools.ftquery;

/**
 * 字段类型枚举。
 * 线程安全：枚举不可变，线程安全。
 * 字段类型约束：决定右侧值的序列化与转义策略。
 */
public enum FtQueryFieldType {

    STRING,
    INTEGER,
    LONG,
    DOUBLE,
    BOOLEAN,
    DATE;

    /**
     * 判断是否为数值类型。
     * 转义完备性假设：数值类型不需要引号转义。
     * 拒绝策略：非数值字符串在校验阶段拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 是否为数值类型
     */
    public boolean isNumeric() {
        return this == INTEGER || this == LONG || this == DOUBLE;
    }

    /**
     * 判断是否需要字符串转义。
     * 转义完备性假设：STRING 类型需要应用完整转义表。
     * 拒绝策略：未登记字段在校验阶段拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 是否需要字符串转义
     */
    public boolean requiresStringEscape() {
        return this == STRING || this == DATE;
    }

    /**
     * 从字符串解析字段类型。
     * 转义完备性假设：输入字符串不进行额外规范化。
     * 拒绝策略：大小写不敏感匹配，未知类型抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param type 类型字符串
     * @return 字段类型枚举
     * @throws FtQueryException 未知字段类型
     */
    public static FtQueryFieldType fromString(String type) {
        if (type == null) {
            throw new FtQueryException("NULL_FIELD_TYPE", "Field type cannot be null");
        }
        try {
            return FtQueryFieldType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new FtQueryException("UNKNOWN_FIELD_TYPE", "Unknown field type: " + type);
        }
    }
}
