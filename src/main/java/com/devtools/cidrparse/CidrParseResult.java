package com.devtools.cidrparse;

import java.util.List;

public record CidrParseResult(
        String originalCidr,
        String networkAddress,
        String broadcastAddress,
        String firstUsableHost,
        String lastUsableHost,
        String netmask,
        String wildcardMask,
        int prefixLength,
        long totalAddresses,
        long usableHostCount,
        boolean isSingleHost,
        boolean isNetworkAddress,
        String normalizedCidr,
        List<String> enumeratedRange
) {
}
