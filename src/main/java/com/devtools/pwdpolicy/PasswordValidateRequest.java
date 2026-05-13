package com.devtools.pwdpolicy;

import java.util.List;

public record PasswordValidateRequest(
        String policyVersion,
        String candidatePassword,
        List<HistoryHashEntry> historyHashes,
        List<String> languageTags
) {
}
