package com.devtools.jsoncheck;

/**
 * JSON 语法校验异常类。
 *
 * <p>包含错误码、人类可读描述、定位信息及上下文片段。
 * 用于向调用方精确传递错误位置与原因。
 *
 * @since 1.0
 */
public class JsonCheckException extends RuntimeException {

    private final String errorCode;
    private final Integer lineNumber;
    private final Integer columnNumber;
    private final Long offset;
    private final String offendingSnippet;

    /**
     * 构造校验异常。
     *
     * <p>所有定位字段为 1-based，便于 IDE 插件直接跳转。
     * 片段截取以错误位置为中心，便于人工快速定位问题。
     *
     * <p>错误恢复点：抛出后不再继续解析，首个错误即终止。
     * <p>流式扫描：不适用，异常仅承载解析器已定位的结果。
     * <p>时间阶数：O(1)
     *
     * @param errorCode        稳定错误码
     * @param message          人类可读描述
     * @param lineNumber       行号（1-based，可为 null）
     * @param columnNumber     列号（1-based，可为 null）
     * @param offset           字符偏移（0-based，可为 null）
     * @param offendingSnippet 错误上下文片段（可为 null）
     */
    public JsonCheckException(
            String errorCode,
            String message,
            Integer lineNumber,
            Integer columnNumber,
            Long offset,
            String offendingSnippet
    ) {
        super(message);
        this.errorCode = errorCode;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
        this.offset = offset;
        this.offendingSnippet = offendingSnippet;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public Integer getColumnNumber() {
        return columnNumber;
    }

    public Long getOffset() {
        return offset;
    }

    public String getOffendingSnippet() {
        return offendingSnippet;
    }
}
