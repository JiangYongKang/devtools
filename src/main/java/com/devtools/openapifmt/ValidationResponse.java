package com.devtools.openapifmt;

import java.util.List;

public record ValidationResponse(
        boolean success,
        String version,
        String formattedDocument,
        List<String> formattedDocuments,
        List<Diagnostic> syntaxErrors,
        List<Diagnostic> semanticWarnings,
        int totalDiagnostics,
        boolean truncated,
        List<Integer> failedFileIndexes,
        ChangeSummary changeSummary,
        List<GatewayMapping> gatewayMappings
) {

    public record ChangeSummary(
            int pathsAdded,
            int pathsRemoved,
            int pathsModified,
            int schemasAdded,
            int schemasRemoved,
            int schemasModified
    ) {}

    public record GatewayMapping(
            String path,
            String method,
            String operationId,
            String authSuggestion,
            String routeSuggestion,
            double confidence
    ) {}

    public static ValidationResponse success(String formattedDocument, List<Diagnostic> warnings, String version) {
        return new ValidationResponse(
                true,
                version,
                formattedDocument,
                null,
                List.of(),
                warnings,
                warnings.size(),
                false,
                List.of(),
                null,
                List.of()
        );
    }

    public static ValidationResponse failure(List<Diagnostic> errors, String version) {
        return new ValidationResponse(
                false,
                version,
                null,
                null,
                errors,
                List.of(),
                errors.size(),
                false,
                List.of(),
                null,
                List.of()
        );
    }
}
