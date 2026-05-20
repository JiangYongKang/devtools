package com.devtools.ipv6addr;

import java.util.List;

public record Ipv6ParseResult(
    String originalAddress,
    String normalizedAddress,
    String compressedAddress,
    String expandedAddress,
    String networkAddress,
    String broadcastAddress,
    int prefixLength,
    boolean isIpv4Mapped,
    boolean isLinkLocal,
    boolean isUniqueLocal,
    boolean isSingleHost,
    boolean isNetworkAddressForm,
    long totalAddresses,
    String ipv4Representation,
    List<String> enumeratedRange
) {}
