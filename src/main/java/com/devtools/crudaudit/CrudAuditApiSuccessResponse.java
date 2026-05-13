package com.devtools.crudaudit;

import java.util.List;
import java.util.Map;

/**
 * 字段覆盖顺序：成功响应体，success=true。
 * 浅拷贝与深路径写入：record 不可变，结果列表为引用。
 * 时钟单调与最坏情况：O(1) 构造。
 * 线程安全：record 不可变，天然线程安全。
 */
public record CrudAuditApiSuccessResponse(
        boolean success,
        List<Map<String, Object>> results,
        int totalCount,
        int successCount,
        String opMode,
        String timezone,
        String fillVersion
) {

    /**
     * 字段覆盖顺序：从服务结果创建成功响应。
     * 浅拷贝与深路径写入：结果列表引用传递。
     * 时钟单调与最坏情况：O(1) 构造。
     * 线程安全：参数已不可变。
     */
    public static CrudAuditApiSuccessResponse create(
            List<Map<String, Object>> results,
            String opType,
            String strategy
    ) {
        int successCount = 0;
        for (Map<String, Object> r : results) {
            if (r != null) {
                successCount++;
            }
        }
        String opMode = opType + ":" + (strategy != null ? strategy : "FILL_NULL");
        return new CrudAuditApiSuccessResponse(
                true,
                results,
                results.size(),
                successCount,
                opMode,
                AuditConfig.DEFAULT_TIMEZONE,
                AuditConfig.VERSION
        );
    }
}
