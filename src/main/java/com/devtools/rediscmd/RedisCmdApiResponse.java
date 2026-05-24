package com.devtools.rediscmd;

import java.util.List;

import com.devtools.rediscmd.RedisCmdService.CommandAnnotation;
import com.devtools.rediscmd.RedisCmdService.HighRiskWitness;
import com.devtools.rediscmd.RedisCmdService.ParseFailure;

/**
 * Redis 命令注释分析响应 DTO。
 * 与 Service 层 AnalysisResult 一一对应；Controller 负责转换。
 *
 * 字段稳定性：字段顺序与命名在 DOC 中锁定，版本升级须变更 COMMAND_TABLE_VERSION。
 */
public record RedisCmdApiResponse(
        String requestId,
        String commandTableVersion,
        int totalLines,
        int annotatedCount,
        int highRiskCount,
        int parseFailureCount,
        List<CommandAnnotation> annotations,
        List<HighRiskWitness> highRiskWitnesses,
        List<ParseFailure> parseFailures,
        boolean success) {
}
