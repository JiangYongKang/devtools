package com.devtools.pemview;

public record PemViewRequest(
        String pem
) {
    public static PemViewRequest withDefaults(String pem) {
        return new PemViewRequest(pem);
    }
}
