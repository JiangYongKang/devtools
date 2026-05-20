package com.devtools.asyncapi;

public class SchemaRef {
    private final String ref;
    private final boolean resolved;
    private final int depth;
    private final String schemaType;

    public SchemaRef(String ref, boolean resolved, int depth, String schemaType) {
        this.ref = ref;
        this.resolved = resolved;
        this.depth = depth;
        this.schemaType = schemaType;
    }

    public String getRef() {
        return ref;
    }

    public boolean isResolved() {
        return resolved;
    }

    public int getDepth() {
        return depth;
    }

    public String getSchemaType() {
        return schemaType;
    }
}
