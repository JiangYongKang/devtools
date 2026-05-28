package com.devtools.walletlimit;

/**
 * 钱包限额频控领域异常。
 * 所有错误场景通过本异常统一抛出，Controller 负责映射为 HTTP 状态码与错误体。
 */
public class WalletLimitException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public WalletLimitException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    /**
     * 中文说明：错误码枚举，与 DOC 中错误体一一对应。
     * - LIMIT_EXCEEDED：超限阻断，须返回超限 witness
     * - ACCOUNT_FROZEN：账户已冻结，禁止静默放行，须返回阻断 witness
     * - DIMENSION_MISSING：维度配置缺失，可索引定位失败项
     * - RULE_VERSION_MISMATCH：规则版本冲突
     * - CARRIER_FAILED：计数载体失效
     * - BATCH_SIZE_EXCEEDED：批量条数超限
     * - INVALID_REQUEST：请求格式非法
     * - WINDOW_EXCEEDED：窗口长度超界
     * - FREEZE_TTL_EXCEEDED：冻结 TTL 超界
     */
    public enum ErrorCode {
        LIMIT_EXCEEDED,
        ACCOUNT_FROZEN,
        DIMENSION_MISSING,
        RULE_VERSION_MISMATCH,
        CARRIER_FAILED,
        BATCH_SIZE_EXCEEDED,
        INVALID_REQUEST,
        WINDOW_EXCEEDED,
        FREEZE_TTL_EXCEEDED
    }
}
