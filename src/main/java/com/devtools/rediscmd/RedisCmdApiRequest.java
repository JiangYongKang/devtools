package com.devtools.rediscmd;

import java.util.Set;

import com.devtools.rediscmd.RedisCmdService.HighRiskLevel;

/**
 * Redis 命令注释分析请求 DTO。
 * 与 HTTP 请求体一一对应；字段语义在 DOC 中锁定。
 *
 * 与任务 052 分布式缓存的请求隔离：
 * - 本 DTO 不包含缓存操作参数；
 * - 不跨包复写 052 的键名约定为命令语义。
 */
public record RedisCmdApiRequest(
        String requestId,
        String commandText,
        boolean failOnHighRisk,
        Set<HighRiskLevel> blockHighRiskLevels) {
}
