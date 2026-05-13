package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：先设置错误码和消息，再设置可选的结构化上下文。
 * 浅拷贝与深路径写入：异常为不可变值对象，所有字段在构造时快照。
 * 时钟单调与最坏情况：构造函数 O(1)，不涉及时间或遍历。
 * 线程安全：不可变对象，天然线程安全。
 */
public class CrudAuditException extends RuntimeException {

    private final String errorCode;
    private final Long actualValue;
    private final Long limitValue;
    private final Integer actualDepth;
    private final Integer maxDepth;
    private final String fieldName;
    private final String strategyName;

    /**
     * 字段覆盖顺序：仅设置错误码和消息。
     * 浅拷贝与深路径写入：message 为字符串，按值传递。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：构造时初始化所有字段，无共享可变状态。
     */
    public CrudAuditException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.actualValue = null;
        this.limitValue = null;
        this.actualDepth = null;
        this.maxDepth = null;
        this.fieldName = null;
        this.strategyName = null;
    }

    /**
     * 字段覆盖顺序：设置错误码、消息、实际值和限制值（用于批量溢出等）。
     * 浅拷贝与深路径写入：所有参数为基本类型或不可变字符串。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：不可变对象。
     */
    public CrudAuditException(String errorCode, String message, Long actualValue, Long limitValue) {
        super(message);
        this.errorCode = errorCode;
        this.actualValue = actualValue;
        this.limitValue = limitValue;
        this.actualDepth = null;
        this.maxDepth = null;
        this.fieldName = null;
        this.strategyName = null;
    }

    /**
     * 字段覆盖顺序：设置错误码、消息、实际深度和最大深度（用于深度溢出）。
     * 浅拷贝与深路径写入：所有参数为基本类型或不可变字符串。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：不可变对象。
     */
    public CrudAuditException(String errorCode, String message, Integer actualDepth, Integer maxDepth) {
        super(message);
        this.errorCode = errorCode;
        this.actualValue = null;
        this.limitValue = null;
        this.actualDepth = actualDepth;
        this.maxDepth = maxDepth;
        this.fieldName = null;
        this.strategyName = null;
    }

    /**
     * 字段覆盖顺序：设置错误码、消息、字段名和策略名（用于策略冲突等）。
     * 浅拷贝与深路径写入：所有参数为不可变字符串。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：不可变对象。
     */
    public CrudAuditException(String errorCode, String message, String fieldName, String strategyName) {
        super(message);
        this.errorCode = errorCode;
        this.actualValue = null;
        this.limitValue = null;
        this.actualDepth = null;
        this.maxDepth = null;
        this.fieldName = fieldName;
        this.strategyName = strategyName;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getActualValue() {
        return actualValue;
    }

    public Long getLimitValue() {
        return limitValue;
    }

    public Integer getActualDepth() {
        return actualDepth;
    }

    public Integer getMaxDepth() {
        return maxDepth;
    }

    public String getFieldName() {
        return fieldName;
    }

    public String getStrategyName() {
        return strategyName;
    }
}
