package com.devtools.uaparse;

public record UaParseResult(
        String browserFamily,
        String browserMajor,
        String browserMinor,
        String browserPatch,
        String osFamily,
        String osMajor,
        String osMinor,
        String osPatch,
        String osPatchMinor,
        String deviceFamily,
        String deviceBrand,
        String deviceModel,
        DeviceType deviceType,
        boolean isMobile,
        boolean isTablet,
        boolean isDesktop,
        boolean isBot,
        String summary,
        int inputLength,
        boolean truncated
) {
}
