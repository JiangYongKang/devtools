package com.devtools.ftquery;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 约束树节点（服务层数据结构）。
 * 线程安全：record 不可变，线程安全。
 * 树结构约束：子节点列表为不可变列表，防止运行时修改。
 */
public record FtQueryNode(
        FtQueryOperator operator,
        String field,
        Object value,
        List<FtQueryNode> children
) {

    /**
     * 构造逻辑节点（AND/OR）。
     * 转义完备性假设：逻辑节点不涉及字符串转义。
     * 拒绝策略：子节点为空时允许（表示空条件，可能匹配所有）。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param operator 逻辑操作符
     * @param children 子节点列表
     * @return 约束树节点
     */
    public static FtQueryNode logical(FtQueryOperator operator, List<FtQueryNode> children) {
        if (operator == null || !operator.isLogical()) {
            throw new FtQueryException("INVALID_OPERATOR",
                    "Logical node requires AND/OR/NOT operator");
        }
        if (operator == FtQueryOperator.NOT) {
            if (children == null || children.size() != 1) {
                throw new FtQueryException("INVALID_NOT",
                        "NOT operator requires exactly one child node");
            }
        }
        return new FtQueryNode(
                operator,
                null,
                null,
                children != null ? Collections.unmodifiableList(new ArrayList<>(children)) 
                        : Collections.emptyList()
        );
    }

    /**
     * 构造比较节点。
     * 转义完备性假设：字段名和值在校验时验证。
     * 拒绝策略：字段名必须在白名单中。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param operator 比较操作符
     * @param field 字段名
     * @param value 值
     * @return 约束树节点
     */
    public static FtQueryNode comparison(FtQueryOperator operator, String field, Object value) {
        if (operator == null || !operator.isComparison()) {
            throw new FtQueryException("INVALID_OPERATOR",
                    "Comparison node requires EQ/NE/GT/GTE/LT/LTE/CONTAINS/PREFIX/SUFFIX/IN operator");
        }
        if (field == null || field.isBlank()) {
            throw new FtQueryException("NULL_FIELD", "Comparison node requires field name");
        }
        return new FtQueryNode(
                operator,
                field,
                value,
                Collections.emptyList()
        );
    }

    /**
     * 构造 NOT 节点。
     * 转义完备性假设：NOT 节点仅有一个子节点。
     * 拒绝策略：子节点不能为空。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param child 子节点
     * @return NOT 节点
     */
    public static FtQueryNode not(FtQueryNode child) {
        if (child == null) {
            throw new FtQueryException("NULL_CHILD", "NOT operator requires child node");
        }
        return new FtQueryNode(
                FtQueryOperator.NOT,
                null,
                null,
                Collections.singletonList(child)
        );
    }

    /**
     * 构造 AND 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param children 子节点
     * @return AND 节点
     */
    public static FtQueryNode and(FtQueryNode... children) {
        return logical(FtQueryOperator.AND, List.of(children));
    }

    /**
     * 构造 OR 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param children 子节点
     * @return OR 节点
     */
    public static FtQueryNode or(FtQueryNode... children) {
        return logical(FtQueryOperator.OR, List.of(children));
    }

    /**
     * 构造 EQ 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return EQ 节点
     */
    public static FtQueryNode eq(String field, Object value) {
        return comparison(FtQueryOperator.EQ, field, value);
    }

    /**
     * 构造 NE 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return NE 节点
     */
    public static FtQueryNode ne(String field, Object value) {
        return comparison(FtQueryOperator.NE, field, value);
    }

    /**
     * 构造 GT 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return GT 节点
     */
    public static FtQueryNode gt(String field, Object value) {
        return comparison(FtQueryOperator.GT, field, value);
    }

    /**
     * 构造 GTE 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return GTE 节点
     */
    public static FtQueryNode gte(String field, Object value) {
        return comparison(FtQueryOperator.GTE, field, value);
    }

    /**
     * 构造 LT 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return LT 节点
     */
    public static FtQueryNode lt(String field, Object value) {
        return comparison(FtQueryOperator.LT, field, value);
    }

    /**
     * 构造 LTE 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return LTE 节点
     */
    public static FtQueryNode lte(String field, Object value) {
        return comparison(FtQueryOperator.LTE, field, value);
    }

    /**
     * 构造 CONTAINS 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return CONTAINS 节点
     */
    public static FtQueryNode contains(String field, Object value) {
        return comparison(FtQueryOperator.CONTAINS, field, value);
    }

    /**
     * 构造 PREFIX 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return PREFIX 节点
     */
    public static FtQueryNode prefix(String field, Object value) {
        return comparison(FtQueryOperator.PREFIX, field, value);
    }

    /**
     * 构造 SUFFIX 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param value 值
     * @return SUFFIX 节点
     */
    public static FtQueryNode suffix(String field, Object value) {
        return comparison(FtQueryOperator.SUFFIX, field, value);
    }

    /**
     * 构造 IN 节点（便利方法）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param field 字段名
     * @param values 值列表
     * @return IN 节点
     */
    public static FtQueryNode in(String field, List<?> values) {
        return comparison(FtQueryOperator.IN, field, values);
    }
}
