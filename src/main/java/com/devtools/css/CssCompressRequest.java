package com.devtools.css;

public record CssCompressRequest(
        String cssString,
        CssFormatRequest.CommentPolicy commentPolicy,
        AggressiveOptions aggressiveOptions
) {

    public record AggressiveOptions(
            boolean shortenColors,
            boolean omitZeroUnits,
            boolean removeTrailingZeros,
            boolean shortenHex,
            boolean mergeDeclarations
    ) {

        public static AggressiveOptions conservative() {
            // 保守默认：不进行任何可能影响语义的优化
            // 理由：企业场景优先保证与广泛浏览器解析结果一致
            return new AggressiveOptions(false, false, false, false, false);
        }

        public static AggressiveOptions allEnabled() {
            // 可选优化分支：启用所有激进优化
            // 理由：仅在已验证兼容性的项目中启用，极致体积优化
            return new AggressiveOptions(true, true, true, true, true);
        }
    }

    public static CssCompressRequest withDefaults(String cssString) {
        return new CssCompressRequest(
                cssString,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                AggressiveOptions.conservative()
        );
    }

    public static CssCompressRequest withDefaults(String cssString, CssFormatRequest.CommentPolicy commentPolicy) {
        return new CssCompressRequest(
                cssString,
                commentPolicy,
                AggressiveOptions.conservative()
        );
    }
}
