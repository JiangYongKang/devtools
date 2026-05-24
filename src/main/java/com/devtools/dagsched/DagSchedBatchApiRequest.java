package com.devtools.dagsched;

import java.util.List;

/**
 * 批量 DAG 调度分析请求。
 * 并发批量解析：只读输入快照，不做写操作，结果按输入顺序稳定返回。
 */
public record DagSchedBatchApiRequest(
        List<DagSchedApiRequest> items) {
}
