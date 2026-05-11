package com.devtools.jwtpayload;

import java.util.Map;

public record JwtPayloadResult(
        boolean isUnverifiedDecodeOnly,
        String rawToken,
        String headerSegment,
        Map<String, Object> headerJson,
        String payloadSegment,
        Map<String, Object> payloadJson,
        String payloadRaw,
        String signatureSegment,
        String securityWarning,
        int payloadDisplayedLength,
        boolean payloadTruncated,
        String auditNote
) {
}
