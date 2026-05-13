package com.devtools.cfghot.api;

import java.time.Instant;
import java.util.Map;

public record CfgHotRegistrationResult(
        String registrationId,
        String rootPath,
        String relativeFilePath,
        boolean fileExists,
        Instant registeredAt
) {}
