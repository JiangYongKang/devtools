package com.devtools.qrcode.controller;

public record QrCodeApiErrorResponse(
        boolean success,
        String errorCode,
        String message
) {
    public static QrCodeApiErrorResponse of(String errorCode, String message) {
        return new QrCodeApiErrorResponse(false, errorCode, message);
    }
}
