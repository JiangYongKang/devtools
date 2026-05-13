package com.devtools.ftquery;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 中性目标方言序列化器（用于单测和通用场景）。
 * 线程安全：无状态服务，线程安全。
 * 序列化约束：输出确定性，便于跨引擎回归与注入测试对齐。
 */
public class FtQueryNeutralSerializer implements FtQuerySerializer {

    /**
     * 序列化约束树为中性方言格式。
     * 转义完备性假设：字符串值应用完整转义表，字段名小写规范化。
     * 拒绝策略：输出长度超过 MAX_OUTPUT_BYTES 时抛出异常。
     * 最坏情况树遍历节点数上界：O(N)，N 为节点数。
     *
     * @param root 根节点
     * @return 序列化后的查询字符串
     * @throws FtQueryException 序列化失败或输出超限
     */
    @Override
    public String serialize(FtQueryNode root) {
        if (root == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        serializeNode(root, sb);
        
        String result = sb.toString();
        int byteLen = result.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (byteLen > FtQueryValidator.MAX_OUTPUT_BYTES) {
            throw new FtQueryException("OUTPUT_EXCEEDED",
                    "Serialized output exceeds maximum of " + 
                    FtQueryValidator.MAX_OUTPUT_BYTES + " bytes");
        }

        return result;
    }

    @Override
    public String getDialectName() {
        return "NEUTRAL";
    }

    /**
     * 递归序列化单个节点。
     * 转义完备性假设：逻辑节点按固定顺序序列化子节点。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1) + 子节点序列化。
     */
    private void serializeNode(FtQueryNode node, StringBuilder sb) {
        FtQueryOperator op = node.operator();

        if (op.isLogical()) {
            serializeLogicalNode(node, sb);
        } else {
            serializeComparisonNode(node, sb);
        }
    }

    /**
     * 序列化逻辑节点。
     * 转义完备性假设：NOT 节点仅有一个子节点。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1) + 子节点序列化。
     */
    private void serializeLogicalNode(FtQueryNode node, StringBuilder sb) {
        FtQueryOperator op = node.operator();
        List<FtQueryNode> children = node.children();

        if (op == FtQueryOperator.NOT) {
            sb.append("NOT (");
            if (children != null && !children.isEmpty()) {
                serializeNode(children.get(0), sb);
            }
            sb.append(")");
            return;
        }

        String joinOp = op == FtQueryOperator.AND ? " AND " : " OR ";
        sb.append("(");
        if (children != null && !children.isEmpty()) {
            for (int i = 0; i < children.size(); i++) {
                if (i > 0) {
                    sb.append(joinOp);
                }
                serializeNode(children.get(i), sb);
            }
        }
        sb.append(")");
    }

    /**
     * 序列化比较节点。
     * 转义完备性假设：根据字段类型应用适当的转义和格式化。
     * 拒绝策略：值类型与字段类型不兼容时抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private void serializeComparisonNode(FtQueryNode node, StringBuilder sb) {
        String field = FtQueryEscaper.escapeFieldName(node.field());
        FtQueryOperator op = node.operator();
        Object value = node.value();
        FtQueryFieldType fieldType = FtQueryFieldCatalog.getFieldType(field);

        sb.append(field);
        sb.append(" ");
        sb.append(opToString(op));
        sb.append(" ");
        sb.append(formatValue(value, op, fieldType));
    }

    /**
     * 操作符到字符串映射（确定性）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private String opToString(FtQueryOperator op) {
        return switch (op) {
            case EQ -> "==";
            case NE -> "!=";
            case GT -> ">";
            case GTE -> ">=";
            case LT -> "<";
            case LTE -> "<=";
            case CONTAINS -> "CONTAINS";
            case PREFIX -> "PREFIX";
            case SUFFIX -> "SUFFIX";
            case IN -> "IN";
            default -> op.name();
        };
    }

    /**
     * 格式化值。
     * 转义完备性假设：字符串和日期类型用引号包裹并转义。
     * 拒绝策略：IN 操作符的值必须为列表。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private String formatValue(Object value, FtQueryOperator op, FtQueryFieldType fieldType) {
        if (op == FtQueryOperator.IN) {
            List<?> list = (List<?>) value;
            return "[" + list.stream()
                    .map(v -> formatSingleValue(v, fieldType))
                    .collect(Collectors.joining(", ")) + "]";
        }
        return formatSingleValue(value, fieldType);
    }

    /**
     * 格式化单个值。
     * 转义完备性假设：STRING/DATE 类型应用完整转义表。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private String formatSingleValue(Object value, FtQueryFieldType fieldType) {
        return switch (fieldType) {
            case STRING -> "\"" + FtQueryEscaper.escapeString((String) value) + "\"";
            case INTEGER, LONG, DOUBLE -> String.valueOf(value);
            case BOOLEAN -> ((Boolean) value).toString();
            case DATE -> FtQueryEscaper.formatDate((String) value);
        };
    }
}
