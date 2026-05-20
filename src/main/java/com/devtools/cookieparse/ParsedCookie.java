package com.devtools.cookieparse;

import java.time.Instant;
import java.util.List;

public record ParsedCookie(
    String name,
    String value,
    boolean secure,
    boolean httpOnly,
    SameSiteValue sameSite,
    String domain,
    String path,
    Instant expires,
    Long maxAge,
    boolean partitioned,
    List<CookieAttribute> unmodeledAttributes,
    List<String> syntaxWarnings,
    int originalIndex
) {}
