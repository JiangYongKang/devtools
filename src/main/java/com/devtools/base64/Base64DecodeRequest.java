package com.devtools.base64;

public record Base64DecodeRequest(
        String text,
        Base64Variant variant,
        Base64PaddingPolicy paddingPolicy
) {}
