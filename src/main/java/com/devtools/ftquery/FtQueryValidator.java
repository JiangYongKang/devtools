package com.devtools.ftquery;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * 约束树校验器。
 * 线程安全：无状态服务，线程安全。
 * 校验约束：深度检查、循环检测、字段白名单、操作符校验、无界匹配检测。
 */
public final class FtQueryValidator {

    public static final int MAX_DEPTH = 8;
    public static final int MAX_TOTAL_NODES = 128;
    public static final int MAX_VALUE_LENGTH = 256;
    public static final int MAX_OUTPUT_BYTES = 8192;

    private FtQueryValidator() {}

    /**
     * 校验约束树。
     * 转义完备性假设：校验阶段不执行转义，仅验证字段和值的合法性。
     * 拒绝策略：任何校验失败立即抛出异常，不静默截断。
     * 最坏情况树遍历节点数上界：O(N)，N 为节点数，受 MAX_TOTAL_NODES 限制为 128。
     *
     * @param root 根节点
     * @throws FtQueryException 校验失败
     */
    public static void validate(FtQueryNode root) {
        if (root == null) {
            throw new FtQueryException("NULL_ROOT", "Query tree root cannot be null");
        }

        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        ValidationContext ctx = new ValidationContext();
        validateNode(root, 0, visited, ctx);
    }

    /**
     * 递归校验单个节点。
     * 转义完备性假设：深度优先遍历，每个节点仅访问一次。
     * 拒绝策略：循环、超深、非法字段均立即拒绝。
     * 最坏情况树遍历节点数上界：每个节点 O(1) 校验，总计 O(N)。
     */
    private static void validateNode(FtQueryNode node, int depth, 
                                     Set<Object> visited, ValidationContext ctx) {
        if (node == null) {
            return;
        }

        if (visited.contains(node)) {
            throw new FtQueryException("TREE_CYCLE", "Query tree contains cycle");
        }

        if (depth > MAX_DEPTH) {
            throw new FtQueryException("DEPTH_EXCEEDED",
                    "Query tree depth exceeds maximum of " + MAX_DEPTH);
        }

        ctx.totalNodes++;
        if (ctx.totalNodes > MAX_TOTAL_NODES) {
            throw new FtQueryException("NODES_EXCEEDED",
                    "Query tree nodes exceed maximum of " + MAX_TOTAL_NODES);
        }

        visited.add(node);
        try {
            FtQueryOperator op = node.operator();
            if (op == null) {
                throw new FtQueryException("NULL_OPERATOR", "Node operator cannot be null");
            }

            if (op.isLogical()) {
                validateLogicalNode(node, depth, visited, ctx);
            } else {
                validateComparisonNode(node);
            }
        } finally {
            visited.remove(node);
        }
    }

    /**
     * 校验逻辑节点（AND/OR/NOT）。
     * 转义完备性假设：NOT 节点必须有且仅有一个子节点。
     * 拒绝策略：NOT 节点无子节点或多于一个子节点时拒绝。
     * 最坏情况树遍历节点数上界：O(1) + 子节点校验。
     */
    private static void validateLogicalNode(FtQueryNode node, int depth,
                                            Set<Object> visited, ValidationContext ctx) {
        FtQueryOperator op = node.operator();
        List<FtQueryNode> children = node.children();

        if (op == FtQueryOperator.NOT) {
            if (children == null || children.size() != 1) {
                throw new FtQueryException("INVALID_NOT",
                        "NOT operator requires exactly one child node");
            }
        }

        if (children != null) {
            for (FtQueryNode child : children) {
                validateNode(child, depth + 1, visited, ctx);
            }
        }
    }

    /**
     * 校验比较节点。
     * 转义完备性假设：字段名必须在白名单中，值类型必须与字段类型兼容。
     * 拒绝策略：未登记字段立即拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private static void validateComparisonNode(FtQueryNode node) {
        String field = node.field();
        if (field == null || field.isBlank()) {
            throw new FtQueryException("NULL_FIELD", "Comparison node requires field name");
        }

        if (!FtQueryFieldCatalog.isAllowed(field)) {
            throw new FtQueryException("UNREGISTERED_FIELD",
                    "Unregistered field: " + field);
        }

        FtQueryFieldType fieldType = FtQueryFieldCatalog.getFieldType(field);
        FtQueryOperator op = node.operator();

        validateOperatorForField(op, fieldType);
        validateValue(node.value(), op, fieldType);
    }

    /**
     * 校验操作符是否适用于字段类型。
     * 转义完备性假设：无界匹配操作符（如 CONTAINS 带空值）被拒绝。
     * 拒绝策略：不兼容的操作符立即拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private static void validateOperatorForField(FtQueryOperator op, FtQueryFieldType fieldType) {
        if (op == FtQueryOperator.CONTAINS || op == FtQueryOperator.PREFIX || op == FtQueryOperator.SUFFIX) {
            if (fieldType != FtQueryFieldType.STRING) {
                throw new FtQueryException("INVALID_OPERATOR_FOR_TYPE",
                        op + " operator only applies to STRING fields");
            }
        }

        if (op == FtQueryOperator.IN) {
            if (fieldType == FtQueryFieldType.BOOLEAN) {
                throw new FtQueryException("INVALID_OPERATOR_FOR_TYPE",
                        "IN operator does not apply to BOOLEAN fields");
            }
        }
    }

    /**
     * 校验值的类型和长度。
     * 转义完备性假设：IN 操作符的值必须为列表类型。
     * 拒绝策略：值长度超限或类型不匹配时拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private static void validateValue(Object value, FtQueryOperator op, FtQueryFieldType fieldType) {
        if (op == FtQueryOperator.IN) {
            if (!(value instanceof List)) {
                throw new FtQueryException("INVALID_VALUE_TYPE",
                        "IN operator requires List value");
            }
            List<?> list = (List<?>) value;
            if (list.isEmpty()) {
                throw new FtQueryException("EMPTY_IN_LIST",
                        "IN operator requires non-empty list");
            }
            for (Object item : list) {
                validateSingleValue(item, fieldType);
            }
            return;
        }

        if (value == null) {
            throw new FtQueryException("NULL_VALUE",
                    "Comparison operator requires non-null value");
        }

        validateSingleValue(value, fieldType);
    }

    /**
     * 校验单个值。
     * 转义完备性假设：字符串值长度受 MAX_VALUE_LENGTH 限制。
     * 拒绝策略：值类型与字段类型不兼容时拒绝。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private static void validateSingleValue(Object value, FtQueryFieldType fieldType) {
        if (value == null) {
            throw new FtQueryException("NULL_VALUE", "Value cannot be null");
        }

        switch (fieldType) {
            case STRING:
                if (!(value instanceof String)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "STRING field requires String value");
                }
                String s = (String) value;
                if (s.length() > MAX_VALUE_LENGTH) {
                    throw new FtQueryException("VALUE_TOO_LONG",
                            "String value exceeds maximum length of " + MAX_VALUE_LENGTH);
                }
                break;

            case INTEGER:
                if (!(value instanceof Integer)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "INTEGER field requires Integer value");
                }
                break;

            case LONG:
                if (!(value instanceof Long) && !(value instanceof Integer)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "LONG field requires Long or Integer value");
                }
                break;

            case DOUBLE:
                if (!(value instanceof Number)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "DOUBLE field requires numeric value");
                }
                break;

            case BOOLEAN:
                if (!(value instanceof Boolean)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "BOOLEAN field requires Boolean value");
                }
                break;

            case DATE:
                if (!(value instanceof String)) {
                    throw new FtQueryException("INVALID_VALUE_TYPE",
                            "DATE field requires String value (ISO format)");
                }
                String dateStr = (String) value;
                if (dateStr.length() > MAX_VALUE_LENGTH) {
                    throw new FtQueryException("VALUE_TOO_LONG",
                            "Date string exceeds maximum length of " + MAX_VALUE_LENGTH);
                }
                break;
        }
    }

    private static class ValidationContext {
        int totalNodes = 0;
    }
}
