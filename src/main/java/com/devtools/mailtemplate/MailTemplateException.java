package com.devtools.mailtemplate;

import java.util.List;

public class MailTemplateException extends RuntimeException {

    private final String errorCode;
    private final Integer offset;
    private final String blockId;
    private final List<DiagnosticItem> diagnostics;

    public MailTemplateException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.offset = null;
        this.blockId = null;
        this.diagnostics = List.of();
    }

    public MailTemplateException(String errorCode, String message, Integer offset, String blockId) {
        super(message);
        this.errorCode = errorCode;
        this.offset = offset;
        this.blockId = blockId;
        this.diagnostics = List.of();
    }

    public MailTemplateException(String errorCode, String message, List<DiagnosticItem> diagnostics) {
        super(message);
        this.errorCode = errorCode;
        this.offset = null;
        this.blockId = null;
        this.diagnostics = diagnostics != null ? diagnostics : List.of();
    }

    public MailTemplateException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.offset = null;
        this.blockId = null;
        this.diagnostics = List.of();
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getOffset() {
        return offset;
    }

    public String getBlockId() {
        return blockId;
    }

    public List<DiagnosticItem> getDiagnostics() {
        return diagnostics;
    }

    public record DiagnosticItem(
            String errorCode,
            String message,
            Integer offset,
            String blockId
    ) {}
}
