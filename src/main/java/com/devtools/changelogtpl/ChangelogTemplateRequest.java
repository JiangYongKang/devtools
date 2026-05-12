package com.devtools.changelogtpl;

import java.util.List;
import java.util.Map;

public record ChangelogTemplateRequest(
        String template,
        String version,
        String releaseDate,
        Map<String, String> values,
        List<ChangelogItem> items,
        Integer maxItemCount,
        Integer maxItemLength,
        Integer maxOutputBytes,
        Boolean autoNumber
) {

    public ChangelogTemplateRequest(
            String template,
            String version,
            String releaseDate,
            Map<String, String> values,
            List<ChangelogItem> items,
            Integer maxItemCount,
            Integer maxItemLength,
            Integer maxOutputBytes,
            Boolean autoNumber
    ) {
        this.template = template;
        this.version = version;
        this.releaseDate = releaseDate;
        this.values = values;
        this.items = items;
        this.maxItemCount = maxItemCount != null ? maxItemCount : 50;
        this.maxItemLength = maxItemLength != null ? maxItemLength : 500;
        this.maxOutputBytes = maxOutputBytes != null ? maxOutputBytes : 100000;
        this.autoNumber = autoNumber != null ? autoNumber : true;
    }
}
