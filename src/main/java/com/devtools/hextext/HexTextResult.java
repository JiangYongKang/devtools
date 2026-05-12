package com.devtools.hextext;

public record HexTextResult(
        String output,
        int inputBytes,
        int outputBytes,
        Mode mode,
        boolean usedReplacement
) {

    public enum Mode {
        ENCODE,
        DECODE
    }

    public static HexTextResult encode(String hex, int textBytes, int hexBytes) {
        return new HexTextResult(hex, textBytes, hexBytes, Mode.ENCODE, false);
    }

    public static HexTextResult decode(String text, int hexBytes, int textBytes, boolean replaced) {
        return new HexTextResult(text, hexBytes, textBytes, Mode.DECODE, replaced);
    }
}
