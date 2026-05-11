package com.devtools.qrcode;

public record QrCodeResult(
        byte[] imageBytes,
        String mimeType,
        int pixelWidth,
        int pixelHeight,
        QrCodeErrorLevel errorLevel,
        int margin,
        int moduleSize,
        String contentDigest,
        long outputBytes
) {
}
