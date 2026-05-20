package com.devtools.ipv6addr;

import java.util.List;

public record Ipv6BatchParseRequest(
    List<Ipv6ParseRequest> items,
    Boolean failFast,
    Boolean allowZoneId,
    Boolean allowIpv4Mapped,
    Boolean allowLinkLocal,
    Boolean allowUniqueLocal
) {
    public Ipv6BatchParseRequest {
        if (failFast == null) {
            failFast = false;
        }
        if (allowZoneId == null) {
            allowZoneId = false;
        }
        if (allowIpv4Mapped == null) {
            allowIpv4Mapped = true;
        }
        if (allowLinkLocal == null) {
            allowLinkLocal = true;
        }
        if (allowUniqueLocal == null) {
            allowUniqueLocal = true;
        }
    }
}
