package com.devtools.jsfmt;

public record JsCompressRequest(
        String jsString,
        JsFormatRequest.CommentPolicy commentPolicy,
        QuoteStyle quoteStyle,
        AggressiveOptions aggressiveOptions,
        int maxInputSizeKb
) {

    public enum QuoteStyle {
        SHORTEST,
        SINGLE,
        DOUBLE
    }

    public record AggressiveOptions(
            boolean removeDeadCode,
            boolean collapseVars,
            boolean mangleNames,
            boolean unsafe
    ) {

        public static AggressiveOptions conservative() {
            return new AggressiveOptions(false, false, false, false);
        }

        public static AggressiveOptions standard() {
            return new AggressiveOptions(true, true, false, false);
        }

        public static AggressiveOptions aggressive() {
            return new AggressiveOptions(true, true, true, true);
        }
    }

    public static JsCompressRequest withDefaults(String jsString) {
        return new JsCompressRequest(
                jsString,
                JsFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                QuoteStyle.SHORTEST,
                AggressiveOptions.conservative(),
                1024
        );
    }

    public JsFormatRequest.CommentPolicy commentPolicyOrDefault() {
        return commentPolicy != null ? commentPolicy : JsFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP;
    }

    public QuoteStyle quoteStyleOrDefault() {
        return quoteStyle != null ? quoteStyle : QuoteStyle.SHORTEST;
    }

    public AggressiveOptions aggressiveOptionsOrDefault() {
        return aggressiveOptions != null ? aggressiveOptions : AggressiveOptions.conservative();
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb > 0 ? maxInputSizeKb : 1024;
    }
}
