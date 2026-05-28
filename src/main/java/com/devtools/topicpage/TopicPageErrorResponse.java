package com.devtools.topicpage;

/**
 * 专题页面编排 HTTP 错误体。
 * 与 DOC 字段表对齐：success=false，errorCode、message、detail 三个必填字段。
 * 与其他任务错误体字段命名一致但命名空间独立。
 */
public record TopicPageErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail) {

    /**
     * 中文说明：从异常构造错误体；detail 用于调用方定位，禁止包含敏感信息。
     */
    public static TopicPageErrorResponse of(TopicPageException ex) {
        return new TopicPageErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
