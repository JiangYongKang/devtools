package com.devtools.paydispute;

/**
 * 支付争议举证材料打包领域异常。
 * 错误码枚举与 HTTP 状态码映射由 Controller 层统一处理。
 *
 * 错误码说明：
 * - INVALID_REQUEST: 请求格式非法（null、缺必填字段等）
 * - MATERIAL_TYPE_ILLEGAL: 材料类型不在锁定子集内
 * - GAP_BLOCKED: 缺失必选材料且禁止部分缺失提交
 * - MATERIAL_UNREACHABLE: 材料不可达（占位存储读取失败）
 * - VERSION_CONFLICT: 打包规则版本与 ACTIVE 版本不一致
 * - INDEX_WRITE_FAILED: 索引写入失败（占位）
 * - BATCH_SIZE_EXCEEDED: 批量条数超出上界
 * - MATERIAL_COUNT_EXCEEDED: 单争议材料数超出上界
 * - METADATA_SIZE_EXCEEDED: 材料元数据字节超出上界
 * - IDEMPOTENT_CONFLICT: 幂等键冲突（同键不同请求内容）
 */
public class PayDisputeException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public PayDisputeException(ErrorCode errorCode, String message, String detail) {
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

    public enum ErrorCode {
        INVALID_REQUEST,
        MATERIAL_TYPE_ILLEGAL,
        GAP_BLOCKED,
        MATERIAL_UNREACHABLE,
        VERSION_CONFLICT,
        INDEX_WRITE_FAILED,
        BATCH_SIZE_EXCEEDED,
        MATERIAL_COUNT_EXCEEDED,
        METADATA_SIZE_EXCEEDED,
        IDEMPOTENT_CONFLICT
    }
}
