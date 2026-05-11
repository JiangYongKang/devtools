package com.devtools.qrcode;

public class QrCodeException extends RuntimeException {

    private final String errorCode;

    public QrCodeException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public QrCodeException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
