package com.devtools.ipv6addr;

public record Ipv6ParseRequest(
    String address,
    Boolean enumerateRange
) {
    public Ipv6ParseRequest {
        if (enumerateRange == null) {
            enumerateRange = false;
        }
    }
}
