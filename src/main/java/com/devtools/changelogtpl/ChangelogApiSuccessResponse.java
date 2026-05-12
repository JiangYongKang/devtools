package com.devtools.changelogtpl;

public record ChangelogApiSuccessResponse(
        boolean success,
        String output,
        int itemCount,
        int outputBytes,
        String templateVersion,
        String version
) {
    public static ChangelogApiSuccessResponse create(ChangelogTemplateResult result) {
        return new ChangelogApiSuccessResponse(
                true,
                result.output(),
                result.itemCount(),
                result.outputBytes(),
                result.templateVersion(),
                "1.0.0"
        );
    }
}
