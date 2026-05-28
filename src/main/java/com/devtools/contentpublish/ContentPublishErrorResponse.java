package com.devtools.contentpublish;

/**
 * 内容发布治理错误响应 DTO。
 * 与异常一一对应，包含 success=false、errorCode、message、detail。
 * 阻断未闭合、版本冲突、diff 截断、解析失败等场景须返回附加数据字段。
 */
public record ContentPublishErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        ErrorExtra extra
) {

    /**
     * 中文说明：从异常构造错误响应。
     * 无附加数据时 extra 为 null。
     */
    public static ContentPublishErrorResponse of(ContentPublishException ex) {
        return new ContentPublishErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                null
        );
    }

    /**
     * 中文说明：错误附加数据。
     * 用于阻断未闭合时返回 witness、版本冲突时返回期望/实际版本、diff 截断时返回截断字节数等。
     */
    public record ErrorExtra(
            Integer unclosedBlockCount,
            String expectedVersion,
            String actualVersion,
            Integer truncatedBytes,
            Integer truncatedFieldCount,
            String unparseableSide,
            String parseError,
            Integer versionSpan,
            Integer maxVersionSpan,
            Integer batchIndex
    ) {
    }
}
