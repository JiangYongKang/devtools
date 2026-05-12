package com.devtools.changelogtpl;

public record ChangelogTemplateResult(
        String output,
        int itemCount,
        int outputBytes,
        String templateVersion
) {
}
