package com.devtools.ftquery;

/**
 * 构造请求（服务层）。
 * 线程安全：record 不可变，线程安全。
 */
public record FtQueryBuildRequest(
        FtQueryNode root,
        String dialect
) {

    /**
     * 构造请求（默认中性方言）。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param root 根节点
     * @return 构造请求
     */
    public static FtQueryBuildRequest of(FtQueryNode root) {
        return new FtQueryBuildRequest(root, "NEUTRAL");
    }
}
