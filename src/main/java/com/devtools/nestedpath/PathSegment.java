package com.devtools.nestedpath;

public sealed interface PathSegment permits PathSegment.Key, PathSegment.Index {

    record Key(String name) implements PathSegment {
    }

    record Index(int value) implements PathSegment {
    }
}
