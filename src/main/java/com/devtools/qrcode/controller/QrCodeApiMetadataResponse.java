package com.devtools.qrcode.controller;

public record QrCodeApiMetadataResponse(
        boolean success,
        String mimeType,
        int pixelWidth,
        int pixelHeight,
        String errorLevel,
        int margin,
        int moduleSize,
        String contentDigest,
        long outputBytes
) {
}
