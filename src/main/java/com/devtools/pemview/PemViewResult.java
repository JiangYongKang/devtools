package com.devtools.pemview;

import java.util.List;
import java.util.Set;

public record PemViewResult(
        int chainLength,
        int inputByteCount,
        boolean parsedPrivateKeyPresent,
        boolean truncated,
        String parsingWarning,
        String complianceNote,
        List<CertificateSummary> certificates
) {
    public record CertificateSummary(
            int chainIndex,
            String pemType,
            String serialNumber,
            String signatureAlgorithm,
            String subject,
            String issuer,
            String notBefore,
            String notAfter,
            String publicKeyAlgorithm,
            int publicKeyBitLength,
            List<String> keyUsage,
            List<String> extendedKeyUsage,
            Set<String> subjectAlternativeNames,
            int extensionCount,
            List<ExtensionSummary> extensions,
            boolean criticalExtensionsTruncated,
            String parsingError
    ) {
    }

    public record ExtensionSummary(
            String oid,
            String name,
            boolean critical,
            String valueSummary,
            String parsingError
    ) {
    }
}
