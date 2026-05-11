package com.devtools.ipv4net;

public record Ipv4NetRequest(
        String ipAddress,
        String netmask,
        Integer prefixLength
) {
}
