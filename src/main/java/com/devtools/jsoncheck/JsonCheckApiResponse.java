package com.devtools.jsoncheck;

/**
 * JSON 校验 API 统一响应包装。
 *
 * <p>记录：不可变数据类，保持与项目其他模块一致的响应结构。
 *
 * @param success          业务成功标志
 * @param data             成功时的校验结果
 * @param errorCode        错误码（失败时非 null）
 * @param errorMessage     错误描述（失败时非 null）
 * @param lineNumber       行号（1-based，失败时可能为 null）
 * @param columnNumber     列号（1-based，失败时可能为 null）
 * @param offset           字符偏移（0-based，失败时可能为 null）
 * @param offendingSnippet 错误上下文片段（失败时可能为 null）
 *
 * @param <T> 数据类型
 *
 * @since 1.0
 */
public record JsonCheckApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        Integer lineNumber,
        Integer columnNumber,
        Long offset,
        String offendingSnippet
) {

    /**
     * 创建成功响应。
     *
     * <p>成功时所有错误字段为 null。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：不适用。
     * <p>时间阶数：O(1)
     *
     * @param data 成功数据
     * @return 成功响应
     */
    public static <T> JsonCheckApiResponse<T> success(T data) {
        return new JsonCheckApiResponse<>(true, data, null, null, null, null, null, null);
    }

    /**
     * 创建失败响应。
     *
     * <p>失败时 success 为 false，data 为 null。
     * 定位字段按解析器所能提供的粒度填充，缺失项为 null。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：不适用。
     * <p>时间阶数：O(1)
     *
     * @param errorCode        稳定错误码
     * @param errorMessage     人类可读描述
     * @param lineNumber       行号（1-based）
     * @param columnNumber     列号（1-based）
     * @param offset           字符偏移（0-based）
     * @param offendingSnippet 错误上下文片段
     * @return 失败响应
     */
    public static <T> JsonCheckApiResponse<T> error(
            String errorCode,
            String errorMessage,
            Integer lineNumber,
            Integer columnNumber,
            Long offset,
            String offendingSnippet
    ) {
        return new JsonCheckApiResponse<>(
                false, null, errorCode, errorMessage, lineNumber, columnNumber, offset, offendingSnippet
        );
    }

    /**
     * 从异常创建失败响应。
     *
     * <p>直接提取异常中的定位信息。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：不适用。
     * <p>时间阶数：O(1)
     *
     * @param e 校验异常
     * @return 失败响应
     */
    public static <T> JsonCheckApiResponse<T> error(JsonCheckException e) {
        return error(
                e.getErrorCode(),
                e.getMessage(),
                e.getLineNumber(),
                e.getColumnNumber(),
                e.getOffset(),
                e.getOffendingSnippet()
        );
    }
}
