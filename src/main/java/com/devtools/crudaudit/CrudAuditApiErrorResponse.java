package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：错误响应体，success=false。
 * 浅拷贝与深路径写入：record 不可变，所有字段为基本类型或字符串。
 * 时钟单调与最坏情况：O(1) 构造。
 * 线程安全：record 不可变，天然线程安全。
 */
public record CrudAuditApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        Long actualValue,
        Long limitValue,
        Integer actualDepth,
        Integer maxDepth,
        String fieldName,
        String strategyName,
        String fillVersion
) {

    /**
     * 字段覆盖顺序：创建简单错误响应。
     * 浅拷贝与深路径写入：字符串不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：无共享状态。
     */
    public static CrudAuditApiErrorResponse create(String errorCode, String errorMessage) {
        return new CrudAuditApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                null,
                null,
                null,
                null,
                null,
                null,
                AuditConfig.VERSION
        );
    }

    /**
     * 字段覆盖顺序：从异常创建错误响应。
     * 浅拷贝与深路径写入：异常字段已不可变。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：异常为不可变快照。
     */
    public static CrudAuditApiErrorResponse create(CrudAuditException e) {
        return new CrudAuditApiErrorResponse(
                false,
                e.getErrorCode(),
                e.getMessage(),
                e.getActualValue(),
                e.getLimitValue(),
                e.getActualDepth(),
                e.getMaxDepth(),
                e.getFieldName(),
                e.getStrategyName(),
                AuditConfig.VERSION
        );
    }
}
