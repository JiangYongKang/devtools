package com.devtools.jwtpayload;

public class JwtPayloadException extends RuntimeException {

    private final String errorCode;

    public JwtPayloadException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public JwtPayloadException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
