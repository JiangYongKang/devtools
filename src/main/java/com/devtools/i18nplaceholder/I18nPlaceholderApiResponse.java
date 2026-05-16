package com.devtools.i18nplaceholder;

import java.util.List;
import java.util.Map;

public record I18nPlaceholderApiResponse(
        boolean success,
        Data data,
        String errorCode,
        String errorMessage,
        String errorDetail,
        List<DiagnosticItem> diagnostics
) {
    public record Data(
            String effectiveLocale,
            Map<String, String> resolvedMessages,
            List<String> missingKeys,
            List<String> extraArguments,
            String policyVersion,
            String resourceVersion,
            boolean batchSuccess
    ) {
    }

    public static I18nPlaceholderApiResponse success(Data data, List<DiagnosticItem> diagnostics) {
        return new I18nPlaceholderApiResponse(true, data, null, null, null, diagnostics);
    }

    public static I18nPlaceholderApiResponse error(String errorCode, String errorMessage,
                                                    String errorDetail, List<DiagnosticItem> diagnostics) {
        return new I18nPlaceholderApiResponse(false, null, errorCode, errorMessage, errorDetail, diagnostics);
    }
}
