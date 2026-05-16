package com.devtools.i18nplaceholder;

import java.util.List;
import java.util.Map;

public record I18nPlaceholderResult(
        String effectiveLocale,
        Map<String, String> resolvedMessages,
        List<String> missingKeys,
        List<String> extraArguments,
        List<DiagnosticItem> diagnostics,
        String policyVersion,
        String resourceVersion,
        boolean success
) {
}
