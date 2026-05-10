package com.devtools.service.url;

import java.util.List;

public record BatchUrlEncodeDecodeRequest(
        List<UrlEncodeDecodeRequest> items,
        boolean failFast
) {}
