package com.devtools.maskjson;

public record MaskJsonApiSuccessResponse(
        boolean success,
        Object maskedJson,
        String maskedJsonString,
        int nodeCount,
        int depth,
        int maskedFieldCount,
        String version
) {

    public static MaskJsonApiSuccessResponse create(MaskJsonResult result) {
        return new MaskJsonApiSuccessResponse(
                true,
                result.maskedJson(),
                result.maskedJsonString(),
                result.nodeCount(),
                result.depth(),
                result.maskedFieldCount(),
                result.version()
        );
    }
}
