package com.devtools.recopool;

/**
 * 推荐池曝光计数业务异常。
 * 错误码与 DOC 错误体字段一一对应，禁止混为同一输出而不带可信度字段。
 * 「未曝光」与「计数失败降级允许」通过不同错误码区分，且均含 credibility 可信度字段。
 */
public class RecoPoolException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public enum ErrorCode {
        /** 中文说明：去重键非法——长度超限或格式错误。 */
        INVALID_DEDUP_KEY,
        /** 中文说明：超上限阻断——曝光计数超过窗口上限。 */
        EXPOSURE_LIMIT_EXCEEDED,
        /** 中文说明：去重冲突——相同去重键已在窗口内曝光。 */
        DEDUP_CONFLICT,
        /** 中文说明：规则版本冲突——请求版本与服务版本不匹配。 */
        VERSION_MISMATCH,
        /** 中文说明：Redis 模拟失败——内存替身异常，用于测试降级场景。 */
        REDIS_SIMULATED_FAILURE,
        /** 中文说明：批量大小超限——超过 MAX_BATCH_ITEMS。 */
        SIZE_REJECTED,
        /** 中文说明：无效请求格式——null 或字段缺失。 */
        INVALID_FORMAT,
        /** 中文说明：池容量超限——推荐池已满，需淘汰后新增。 */
        POOL_CAPACITY_EXCEEDED
    }

    public RecoPoolException(ErrorCode errorCode, String message, String detail) {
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
