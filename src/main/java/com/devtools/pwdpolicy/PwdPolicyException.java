package com.devtools.pwdpolicy;

public class PwdPolicyException extends RuntimeException {

    private final String errorCode;

    public PwdPolicyException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public PwdPolicyException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
