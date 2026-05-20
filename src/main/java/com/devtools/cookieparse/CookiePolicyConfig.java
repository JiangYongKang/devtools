package com.devtools.cookieparse;

import java.util.Set;

public record CookiePolicyConfig(
    String policyVersion,
    int maxCookiesPerResponse,
    int maxAttributeLength,
    int maxBatchSize,
    Set<String> allowedDomains,
    Set<String> allowedPaths,
    boolean requireSecure,
    boolean requireHttpOnly,
    SameSiteValue defaultSameSite,
    boolean enablePartitionedCheck
) {}
