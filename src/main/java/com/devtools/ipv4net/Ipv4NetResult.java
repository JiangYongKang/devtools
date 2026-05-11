package com.devtools.ipv4net;

public record Ipv4NetResult(
        String originalIp,
        String netmask,
        Integer prefixLength,
        String networkAddress,
        String broadcastAddress,
        String firstUsableHost,
        String lastUsableHost,
        long totalHosts,
        long usableHosts,
        String cidrNotation,
        String ipClass,
        boolean isPrivateNetwork,
        boolean isLoopback,
        boolean isLinkLocal,
        boolean isMulticast,
        boolean isReserved
) {
}
