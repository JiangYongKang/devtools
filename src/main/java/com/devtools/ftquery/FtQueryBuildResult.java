package com.devtools.ftquery;

/**
 * 构造结果（服务层）。
 * 线程安全：record 不可变，线程安全。
 */
public record FtQueryBuildResult(
        String dialect,
        String query,
        int nodeCount,
        int outputBytes
) {}
