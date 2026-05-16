package com.devtools.i18nplaceholder;

import java.util.List;
import java.util.Map;

public record I18nPlaceholderApiRequest(
        String locale,
        List<String> keys,
        Map<String, Map<String, Object>> arguments,
        Map<String, Map<String, String>> resources,
        Map<String, String> keyVersions,
        String resourceVersion
) {
}
