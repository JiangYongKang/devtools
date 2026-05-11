package com.devtools.cidrparse;

public record CidrParseRequest(
        String cidr,
        Boolean enumerateRange
) {
    public CidrParseRequest(String cidr) {
        this(cidr, null);
    }
}
