package com.devtools.base64;

public record Base64EncodeRequest(
        byte[] data,
        Base64Variant variant,
        Base64PaddingPolicy paddingPolicy
) {}
