package com.devtools.ftquery;

/**
 * 约束树支持的操作符枚举。
 * 线程安全：枚举不可变，线程安全。
 * 操作符切片约束：仅文档中列出的操作符被允许，未知操作符在校验阶段拒绝。
 */
public enum FtQueryOperator {

    AND,
    OR,
    NOT,
    EQ,
    NE,
    GT,
    GTE,
    LT,
    LTE,
    CONTAINS,
    PREFIX,
    SUFFIX,
    IN;

    /**
     * 判断是否为布尔逻辑操作符。
     * 转义完备性假设：逻辑操作符不直接参与字符串转义。
     * 拒绝策略：未知操作符抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 是否为布尔逻辑操作符
     */
    public boolean isLogical() {
        return this == AND || this == OR || this == NOT;
    }

    /**
     * 判断是否为字段比较操作符。
     * 转义完备性假设：比较操作符的右侧值需要根据字段类型转义。
     * 拒绝策略：未知操作符抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 是否为字段比较操作符
     */
    public boolean isComparison() {
        return !isLogical();
    }

    /**
     * 从字符串解析操作符。
     * 转义完备性假设：输入字符串在解析前不进行 Unicode 规范化。
     * 拒绝策略：大小写不敏感匹配，未知操作符抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param op 操作符字符串
     * @return 操作符枚举
     * @throws FtQueryException 未知操作符
     */
    public static FtQueryOperator fromString(String op) {
        if (op == null) {
            throw new FtQueryException("NULL_OPERATOR", "Operator cannot be null");
        }
        try {
            return FtQueryOperator.valueOf(op.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new FtQueryException("UNKNOWN_OPERATOR", "Unknown operator: " + op);
        }
    }
}
