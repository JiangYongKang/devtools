package com.devtools.cypherfmt;

/**
 * Cypher 查询格式化服务统一异常。
 * 错误码枚举覆盖：
 * - PARSE_FAILURE：词法/语法解析失败（未闭合括号、未闭合引号、非法 token 等）。
 * - DEPTH_REJECTED：pattern 嵌套深度超出 MAX_NESTING_DEPTH 上界。
 * - SIZE_REJECTED：查询字节数或批量条数超出 DOC 锁定上界。
 * - INVALID_FORMAT：请求体字段缺失或格式非法。
 *
 * 与任务 018 SQL 排版、087 图拓扑排序的差异：
 * - 018 使用 SQL_KEYWORD_MISMATCH / SQL_BRACKET_UNBALANCED，语义不同。
 * - 087 使用 CYCLE_DETECTED / VERTEX_NOT_FOUND，本任务无图算法相关错误码。
 * - 三包禁止跨包复写错误码含义，本类命名空间独立。
 */
public class CypherFmtException extends RuntimeException {

    public enum ErrorCode {
        PARSE_FAILURE,
        DEPTH_REJECTED,
        SIZE_REJECTED,
        INVALID_FORMAT
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final int position;

    /**
     * 中文说明：错误码、位置与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * position 为 0-based 字符偏移，-1 表示位置未知。
     */
    public CypherFmtException(ErrorCode errorCode, String message, String detail, int position) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.position = position;
    }

    public CypherFmtException(ErrorCode errorCode, String message, String detail) {
        this(errorCode, message, detail, -1);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public int getPosition() {
        return position;
    }
}
