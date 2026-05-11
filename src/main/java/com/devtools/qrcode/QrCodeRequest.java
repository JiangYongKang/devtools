package com.devtools.qrcode;

public record QrCodeRequest(
        String content,
        QrCodeErrorLevel errorLevel,
        Integer margin,
        Integer moduleSize,
        Integer nominalSizeMm,
        String outputFormat
) {
    public static QrCodeRequest of(String content) {
        return new QrCodeRequest(content, null, null, null, null, null);
    }

    public static QrCodeRequest of(String content, QrCodeErrorLevel errorLevel, Integer margin, Integer moduleSize) {
        return new QrCodeRequest(content, errorLevel, margin, moduleSize, null, null);
    }
}
