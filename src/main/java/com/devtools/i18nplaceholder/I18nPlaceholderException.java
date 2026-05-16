package com.devtools.i18nplaceholder;

import java.util.List;

public class I18nPlaceholderException extends RuntimeException {

    private final String errorCode;
    private final String errorDetail;
    private final List<DiagnosticItem> diagnostics;

    public I18nPlaceholderException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = null;
        this.diagnostics = null;
    }

    public I18nPlaceholderException(String errorCode, String message, String errorDetail) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.diagnostics = null;
    }

    public I18nPlaceholderException(String errorCode, String message, String errorDetail, List<DiagnosticItem> diagnostics) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.diagnostics = diagnostics;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorDetail() {
        return errorDetail;
    }

    public List<DiagnosticItem> getDiagnostics() {
        return diagnostics;
    }
}
