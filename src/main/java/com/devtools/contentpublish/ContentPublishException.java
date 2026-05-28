package com.devtools.contentpublish;

import lombok.Getter;

/**
 * 内容发布治理领域异常。
 * 所有错误场景通过本异常统一抛出，Controller 负责映射为 HTTP 状态码与错误体。
 */
@Getter
public class ContentPublishException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public ContentPublishException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    /**
     * 中文说明：错误码枚举，与 DOC 中错误体一一对应。
     * - BLOCK_NOT_CLOSED：存在未闭合阻断项，须返回阻断 witness
     * - VERSION_CONFLICT：diff/闸门规则版本不匹配
     * - VERSION_SPAN_EXCEEDED：版本跨度超上界
     * - DIFF_TRUNCATED：diff 摘要截断
     * - PARSE_FAILED：版本解析失败，不可解析
     * - BATCH_SIZE_EXCEEDED：批量条数超限
     * - INVALID_REQUEST：请求格式非法
     * - IDEMPOTENT_CONFLICT：幂等键冲突
     * - VERSION_UNPARSABLE：版本快照不可解析（对应解析失败分支）
     * - HISTORY_VERSIONS_EXCEEDED：历史版本数超上界
     */
    public enum ErrorCode {
        BLOCK_NOT_CLOSED,
        VERSION_CONFLICT,
        VERSION_SPAN_EXCEEDED,
        DIFF_TRUNCATED,
        PARSE_FAILED,
        BATCH_SIZE_EXCEEDED,
        INVALID_REQUEST,
        IDEMPOTENT_CONFLICT,
        VERSION_UNPARSABLE,
        HISTORY_VERSIONS_EXCEEDED
    }
}
