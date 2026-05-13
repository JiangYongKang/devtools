package com.devtools.pwdpolicy.api;

import java.util.List;
import java.util.Map;

public record PwdPolicyApiResponse(
        boolean success,
        String policyVersion,
        Double entropyBits,
        Integer charLength,
        Integer byteLength,
        List<ViolationDto> violations
) {

    public record ViolationDto(
            String type,
            String severity,
            String messageKey,
            Map<String, Object> context,
            int order
    ) {
    }
}
