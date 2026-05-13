package com.devtools.dbmigrate;

public class DbMigrateException extends RuntimeException {

    private final String errorCode;

    public DbMigrateException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public DbMigrateException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
