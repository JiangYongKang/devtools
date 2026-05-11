package com.devtools.qrcode.controller;

public record QrCodeApiRequest(
        String content,
        String errorLevel,
        Integer margin,
        Integer moduleSize,
        Integer nominalSizeMm,
        String outputFormat
) {
}
