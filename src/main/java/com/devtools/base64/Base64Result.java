package com.devtools.base64;

public record Base64Result(
        byte[] data,
        String text,
        String action,
        Base64Variant variant,
        Base64PaddingPolicy paddingPolicy
) {}
