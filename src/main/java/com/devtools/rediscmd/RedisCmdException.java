package com.devtools.rediscmd;

/**
 * Redis 命令解析异常。
 * 错误码与 HTTP 状态码映射在 Controller 层完成，Service 层仅抛出带上下文的异常。
 *
 * 与任务 052 分布式缓存的异常隔离：
 * - 本任务异常仅在 com.devtools.rediscmd 包内传播；
 * - 不捕获 052 包的 Redis 连接异常，本任务不连接真实实例。
 */
public class RedisCmdException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码枚举，对应 DOC 中声明的各类错误体。
     * INVALID_FORMAT：解析失败（畸形行、非法引号、RESP 二进制片段）；
     * HIGH_RISK_BLOCKED：高危阻断模式下检测到 FLUSH/KEYS/CONFIG 等命令；
     * SIZE_REJECTED：体量超限（命令条数、批量条数、行长度）；
     * MASKING_ERROR：掩码处理异常（理论上不应发生）。
     */
    public enum ErrorCode {
        INVALID_FORMAT,
        HIGH_RISK_BLOCKED,
        SIZE_REJECTED,
        MASKING_ERROR
    }

    /**
     * 中文说明：构造异常，携带错误码、用户可读消息与技术细节。
     */
    public RedisCmdException(ErrorCode errorCode, String message, String detail) {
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
}
