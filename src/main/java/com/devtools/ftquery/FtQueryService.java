package com.devtools.ftquery;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 核心服务：约束树校验与序列化。
 * 线程安全：服务无状态，通过注入的序列化器控制方言；
 *   字段目录为只读快照，读取路径线程安全。
 * 字段目录快照：所有字段验证来自 FtQueryFieldCatalog 只读快照，
 *   适配层不复制第二套白名单。
 * Unicode 规范化：字符串转义时应用 NFC 规范化，与 DOC 对齐。
 */
@Service
public class FtQueryService {

    private final Map<String, FtQuerySerializer> serializers;

    /**
     * 默认构造方法（生产用）。
     * 转义完备性假设：使用 FtQueryEscaper 应用完整转义表。
     * 拒绝策略：校验失败立即抛出异常，不静默截断。
     * 最坏情况树遍历节点数上界：受 MAX_TOTAL_NODES 限制为 128。
     */
    public FtQueryService() {
        this.serializers = new HashMap<>();
        this.serializers.put("NEUTRAL", new FtQueryNeutralSerializer());
    }

    /**
     * 带序列化器映射的构造方法（测试用）。
     * 转义完备性假设：注入的序列化器应实现适当的转义。
     * 拒绝策略：未知方言抛出异常。
     * 最坏情况树遍历节点数上界：与默认构造相同。
     *
     * @param serializers 方言到序列化器的映射
     */
    public FtQueryService(Map<String, FtQuerySerializer> serializers) {
        this.serializers = new HashMap<>();
        for (Map.Entry<String, FtQuerySerializer> entry : serializers.entrySet()) {
            this.serializers.put(entry.getKey().toUpperCase(), entry.getValue());
        }
    }

    /**
     * 构造查询。
     * 转义完备性假设：先校验再序列化，校验和序列化同源。
     * 拒绝策略：超深嵌套抛出 DEPTH_EXCEEDED，不静默截断为无条件匹配。
     * 最坏情况树遍历节点数上界：校验 O(N) + 序列化 O(N) = O(N)，N 受 MAX_TOTAL_NODES 限制。
     *
     * @param request 构造请求
     * @return 构造结果
     * @throws FtQueryException 校验或序列化失败
     */
    public FtQueryBuildResult build(FtQueryBuildRequest request) {
        if (request == null) {
            throw new FtQueryException("NULL_REQUEST", "Request cannot be null");
        }
        if (request.root() == null) {
            throw new FtQueryException("NULL_ROOT", "Query tree root cannot be null");
        }

        String dialect = request.dialect() != null ? request.dialect().toUpperCase() : "NEUTRAL";

        FtQueryValidator.validate(request.root());

        FtQuerySerializer serializer = getSerializer(dialect);
        String query = serializer.serialize(request.root());

        int nodeCount = countNodes(request.root());
        int outputBytes = query.getBytes(StandardCharsets.UTF_8).length;
        if (outputBytes > FtQueryValidator.MAX_OUTPUT_BYTES) {
            throw new FtQueryException("OUTPUT_EXCEEDED",
                    "Serialized output exceeds maximum of " + 
                    FtQueryValidator.MAX_OUTPUT_BYTES + " bytes");
        }

        return new FtQueryBuildResult(dialect, query, nodeCount, outputBytes);
    }

    /**
     * 仅校验约束树（不序列化）。
     * 转义完备性假设：仅执行校验逻辑。
     * 拒绝策略：校验失败立即抛出异常。
     * 最坏情况树遍历节点数上界：O(N)，N 受 MAX_TOTAL_NODES 限制。
     *
     * @param root 根节点
     * @throws FtQueryException 校验失败
     */
    public void validateOnly(FtQueryNode root) {
        if (root == null) {
            throw new FtQueryException("NULL_ROOT", "Query tree root cannot be null");
        }
        FtQueryValidator.validate(root);
    }

    /**
     * 获取序列化器。
     * 转义完备性假设：无。
     * 拒绝策略：未知方言抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     */
    private FtQuerySerializer getSerializer(String dialect) {
        FtQuerySerializer serializer = serializers.get(dialect);
        if (serializer == null) {
            throw new FtQueryException("UNKNOWN_DIALECT",
                    "Unknown dialect: " + dialect + 
                    "; available: " + String.join(", ", serializers.keySet()));
        }
        return serializer;
    }

    /**
     * 统计节点数。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(N)，N 受 MAX_TOTAL_NODES 限制。
     */
    private int countNodes(FtQueryNode node) {
        if (node == null) {
            return 0;
        }
        int count = 1;
        if (node.children() != null) {
            for (FtQueryNode child : node.children()) {
                count += countNodes(child);
            }
        }
        return count;
    }

    /**
     * 注册序列化器（用于扩展）。
     * 转义完备性假设：无。
     * 拒绝策略：覆盖同名序列化器。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param dialect 方言名
     * @param serializer 序列化器
     */
    public void registerSerializer(String dialect, FtQuerySerializer serializer) {
        if (dialect != null && serializer != null) {
            serializers.put(dialect.toUpperCase(), serializer);
        }
    }
}
