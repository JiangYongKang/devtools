package com.devtools.tlsfp;

import cn.hutool.crypto.digest.DigestUtil;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class FingerprintNormalizer {
    public NormalizedFingerprint normalize(ClientHelloFields fields) {
        if (fields.isIncompleteHandshake()) {
            throw new IncompleteHandshakeException("ClientHello 字段不完整，缺少必要字段或超出限制");
        }

        String protocolVersion = normalizeProtocolVersion(fields.getProtocolVersionOrDefault());
        List<Integer> sortedCipherSuites = sortCipherSuites(fields.getCipherSuitesOrDefault());
        List<Integer> sortedExtensionTypes = sortExtensionTypes(fields.getExtensionTypesOrDefault());
        String extensionOrderDigest = generateExtensionOrderDigest(fields.getExtensionTypesOrDefault());

        String rawString = buildRawFingerprintString(
            protocolVersion,
            sortedCipherSuites,
            sortedExtensionTypes,
            fields.getSupportedGroupsOrDefault(),
            fields.getEcPointFormatsOrDefault()
        );

        String fullHash = DigestUtil.sha256Hex(rawString);
        String truncatedHash = fullHash.substring(0, TlsFingerprintPolicy.HASH_TRUNCATE_LENGTH);

        return new NormalizedFingerprint(
            TlsFingerprintPolicy.POLICY_VERSION,
            truncatedHash,
            fullHash,
            protocolVersion,
            sortedCipherSuites,
            sortedExtensionTypes,
            extensionOrderDigest,
            fields.getSigAlgsOrDefault(),
            fields.getAlpnProtocolsOrDefault(),
            false
        );
    }

    private String normalizeProtocolVersion(String version) {
        return version.trim().toUpperCase();
    }

    private List<Integer> sortCipherSuites(List<Integer> suites) {
        return new ArrayList<>(suites);
    }

    private List<Integer> sortExtensionTypes(List<Integer> extensions) {
        return new ArrayList<>(extensions);
    }

    private String generateExtensionOrderDigest(List<Integer> extensions) {
        String orderString = extensions.stream()
            .map(String::valueOf)
            .collect(Collectors.joining("-"));
        return DigestUtil.sha256Hex(orderString).substring(0, 8);
    }

    private String buildRawFingerprintString(
        String protocolVersion,
        List<Integer> cipherSuites,
        List<Integer> extensionTypes,
        List<Integer> supportedGroups,
        List<Integer> ecPointFormats
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(protocolVersion).append(",");
        sb.append(cipherSuites.stream().map(String::valueOf).collect(Collectors.joining("-"))).append(",");
        sb.append(extensionTypes.stream().map(String::valueOf).collect(Collectors.joining("-"))).append(",");
        sb.append(supportedGroups.stream().map(String::valueOf).collect(Collectors.joining("-"))).append(",");
        sb.append(ecPointFormats.stream().map(String::valueOf).collect(Collectors.joining("-")));
        return sb.toString();
    }

    public static class IncompleteHandshakeException extends RuntimeException {
        public IncompleteHandshakeException(String message) {
            super(message);
        }
    }

    public record NormalizedFingerprint(
        String policyVersion,
        String fingerprintKey,
        String fullHash,
        String protocolVersion,
        List<Integer> cipherSuites,
        List<Integer> extensionTypes,
        String extensionOrderDigest,
        String sigAlgs,
        String alpnProtocols,
        boolean isApproximate
    ) {}
}
