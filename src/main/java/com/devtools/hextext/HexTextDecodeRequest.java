package com.devtools.hextext;

public record HexTextDecodeRequest(
        String hexString,
        String acceptedSeparators,
        String oddLengthPolicy,
        String decodingStrictness,
        Integer maxInputKb
) {

    public HexTextDecodeRequest {
        if (maxInputKb == null) {
            maxInputKb = 1024;
        }
    }

    public static HexTextDecodeRequest withDefaults(String hexString) {
        return new HexTextDecodeRequest(hexString, null, null, null, 1024);
    }

    public OddLengthPolicy oddLengthPolicyOrDefault() {
        if (oddLengthPolicy == null) {
            return OddLengthPolicy.REJECT;
        }
        try {
            return OddLengthPolicy.valueOf(oddLengthPolicy.toUpperCase());
        } catch (IllegalArgumentException e) {
            return OddLengthPolicy.REJECT;
        }
    }

    public DecodingStrictness decodingStrictnessOrDefault() {
        if (decodingStrictness == null) {
            return DecodingStrictness.STRICT;
        }
        try {
            return DecodingStrictness.valueOf(decodingStrictness.toUpperCase());
        } catch (IllegalArgumentException e) {
            return DecodingStrictness.STRICT;
        }
    }

    public int maxInputKbOrDefault() {
        return maxInputKb != null ? maxInputKb : 1024;
    }

    public enum OddLengthPolicy {
        REJECT,
        PAD_ZERO_LEFT,
        PAD_ZERO_RIGHT
    }

    public enum DecodingStrictness {
        STRICT,
        REPLACE
    }
}
