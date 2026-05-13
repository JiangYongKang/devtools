package com.devtools.crudaudit;

import java.util.List;
import java.util.Map;

/**
 * 字段覆盖顺序：HTTP API 请求体，按 JSON 反序列化顺序赋值。
 * 浅拷贝与深路径写入：record 不可变，所有字段为引用类型，浅拷贝。
 * 时钟单调与最坏情况：O(1) 构造。
 * 线程安全：record 不可变，天然线程安全。
 * 只读策略快照：反序列化后固定，不受外部修改影响。
 */
public record CrudAuditApiRequest(
        List<Map<String, Object>> entities,
        String opType,
        String strategy,
        String userId,
        String authSource
) {
}
