package com.devtools.dagsched;

import java.util.Map;

/**
 * DAG 调度分析请求。
 * 仅承载输入参数，不做语义解析，解析单源委托 Parser。
 */
public record DagSchedApiRequest(
        String dagId,
        String depText,
        Map<String, Integer> nodeDurationsMinutes,
        boolean failOnCycle,
        boolean includeEmptyTiers) {
}
