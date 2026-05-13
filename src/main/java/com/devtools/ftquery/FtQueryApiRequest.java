package com.devtools.ftquery;

import java.util.List;

/**
 * HTTP API 请求体。
 * 线程安全：record 不可变，线程安全。
 * 树结构约束：通过嵌套的 Node 结构描述约束树。
 */
public record FtQueryApiRequest(
        String dialect,
        Node root
) {

    /**
     * HTTP API 约束树节点。
     * 线程安全：record 不可变，线程安全。
     */
    public record Node(
            String operator,
            String field,
            Object value,
            List<Node> children
    ) {}

    /**
     * 转换为服务层请求。
     * 转义完备性假设：仅数据转换，不执行转义。
     * 拒绝策略：解析失败时抛出异常。
     * 最坏情况树遍历节点数上界：O(N)，N 为节点数。
     *
     * @return 服务层构造请求
     */
    public FtQueryBuildRequest toServiceRequest() {
        FtQueryNode serviceRoot = convertNode(this.root);
        return new FtQueryBuildRequest(serviceRoot, this.dialect);
    }

    /**
     * 递归转换节点。
     * 转义完备性假设：深度优先转换。
     * 拒绝策略：解析失败时抛出异常。
     * 最坏情况树遍历节点数上界：O(N)。
     */
    private FtQueryNode convertNode(Node node) {
        if (node == null) {
            throw new FtQueryException("NULL_NODE", "Node cannot be null");
        }

        FtQueryOperator op = FtQueryOperator.fromString(node.operator());

        if (op.isLogical()) {
            if (op == FtQueryOperator.NOT) {
                if (node.children() == null || node.children().size() != 1) {
                    throw new FtQueryException("INVALID_NOT",
                            "NOT operator requires exactly one child node");
                }
                return FtQueryNode.not(convertNode(node.children().get(0)));
            } else {
                List<FtQueryNode> children = node.children() != null
                        ? node.children().stream()
                                .map(this::convertNode)
                                .toList()
                        : List.of();
                return FtQueryNode.logical(op, children);
            }
        } else {
            return FtQueryNode.comparison(op, node.field(), node.value());
        }
    }
}
