package com.devtools.flakeid;

public record FlakeIdParseRequest(
        String id
) {
    public static FlakeIdParseRequest of(String id) {
        return new FlakeIdParseRequest(id);
    }
}
