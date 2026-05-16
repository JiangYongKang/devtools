package com.devtools.monetarycalc;

public class MonetaryCalcException extends RuntimeException {

    public enum ErrorCode {
        NULL_INPUT,
        INVALID_CURRENCY,
        CURRENCY_MISMATCH,
        INVALID_RATE,
        DIVISION_BY_ZERO,
        OVERFLOW,
        SCALE_EXCEEDED,
        STEPS_EXCEEDED,
        NEGATIVE_RATE,
        EMPTY_OPERANDS,
        PRECISION_REJECTED,
        INVALID_PARAMETER
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final Object context;

    public MonetaryCalcException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.detail = null;
        this.context = null;
    }

    public MonetaryCalcException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.context = null;
    }

    public MonetaryCalcException(ErrorCode errorCode, String message, String detail, Object context) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.context = context;
    }

    public MonetaryCalcException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.detail = null;
        this.context = null;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public Object getContext() {
        return context;
    }
}
