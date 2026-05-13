package com.devtools.ftquery;

import java.util.List;

/**
 * 目标方言序列化器接口。
 * 线程安全：实现应为无状态或线程安全。
 * 序列化约束：相同输入产生相同输出（确定性）。
 */
public interface FtQuerySerializer {

    /**
     * 序列化约束树。
     * 转义完备性假设：实现应根据字段类型应用适当的转义。
     * 拒绝策略：输出长度超过限制时抛出异常。
     * 最坏情况树遍历节点数上界：O(N)，N 为节点数。
     *
     * @param root 根节点
     * @return 序列化后的查询字符串
     * @throws FtQueryException 序列化失败
     */
    String serialize(FtQueryNode root);

    /**
     * 获取方言名称。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 方言名称
     */
    String getDialectName();
}
