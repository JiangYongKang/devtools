package com.devtools.pwdpolicy.api;

import java.util.List;
import java.util.Map;

public record PwdPolicyApiRequest(
        String policyVersion,
        String candidatePassword,
        List<HistoryHashDto> historyHashes,
        List<String> languageTags
) {

    public record HistoryHashDto(
            String hashAlgorithm,
            String hashValue,
            String salt
    ) {
    }
}
