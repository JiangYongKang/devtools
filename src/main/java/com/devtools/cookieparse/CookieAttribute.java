package com.devtools.cookieparse;

public record CookieAttribute(
    String name,
    String value,
    boolean isRecognized,
    int originalIndex
) {}
