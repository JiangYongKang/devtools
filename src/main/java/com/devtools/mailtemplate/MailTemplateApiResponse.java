package com.devtools.mailtemplate;

import java.util.List;

public record MailTemplateApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        Integer errorOffset,
        String errorBlockId,
        List<MailTemplateException.DiagnosticItem> diagnostics
) {

    public static <T> MailTemplateApiResponse<T> success(T data) {
        return new MailTemplateApiResponse<>(true, data, null, null, null, null, null);
    }

    public static <T> MailTemplateApiResponse<T> error(String errorCode, String errorMessage) {
        return new MailTemplateApiResponse<>(false, null, errorCode, errorMessage, null, null, null);
    }

    public static <T> MailTemplateApiResponse<T> error(String errorCode, String errorMessage,
                                                       Integer offset, String blockId) {
        return new MailTemplateApiResponse<>(false, null, errorCode, errorMessage, offset, blockId, null);
    }

    public static <T> MailTemplateApiResponse<T> error(String errorCode, String errorMessage,
                                                       List<MailTemplateException.DiagnosticItem> diagnostics) {
        return new MailTemplateApiResponse<>(false, null, errorCode, errorMessage, null, null, diagnostics);
    }
}
