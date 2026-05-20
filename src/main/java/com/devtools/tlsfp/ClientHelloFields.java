package com.devtools.tlsfp;

import java.util.List;

public record ClientHelloFields(
    String protocolVersion,
    List<Integer> cipherSuites,
    List<Integer> extensionTypes,
    List<Integer> supportedGroups,
    List<Integer> ecPointFormats,
    String sigAlgs,
    String alpnProtocols
) {
    public boolean isIncompleteHandshake() {
        if (protocolVersion == null || protocolVersion.isBlank()) {
            return true;
        }
        if (cipherSuites == null || cipherSuites.isEmpty()) {
            return true;
        }
        if (extensionTypes == null || extensionTypes.isEmpty()) {
            return true;
        }
        if (cipherSuites.size() > TlsFingerprintPolicy.MAX_CIPHER_SUITES) {
            return true;
        }
        if (extensionTypes.size() > TlsFingerprintPolicy.MAX_EXTENSIONS) {
            return true;
        }
        for (Integer suite : cipherSuites) {
            if (suite == null || suite < 0 || suite > 0xFFFF) {
                return true;
            }
        }
        for (Integer ext : extensionTypes) {
            if (ext == null || ext < 0 || ext > 0xFFFF) {
                return true;
            }
        }
        return false;
    }

    public String getProtocolVersionOrDefault() {
        return protocolVersion != null ? protocolVersion : "";
    }

    public List<Integer> getCipherSuitesOrDefault() {
        return cipherSuites != null ? cipherSuites : List.of();
    }

    public List<Integer> getExtensionTypesOrDefault() {
        return extensionTypes != null ? extensionTypes : List.of();
    }

    public List<Integer> getSupportedGroupsOrDefault() {
        return supportedGroups != null ? supportedGroups : List.of();
    }

    public List<Integer> getEcPointFormatsOrDefault() {
        return ecPointFormats != null ? ecPointFormats : List.of();
    }

    public String getSigAlgsOrDefault() {
        return sigAlgs != null ? sigAlgs : "";
    }

    public String getAlpnProtocolsOrDefault() {
        return alpnProtocols != null ? alpnProtocols : "";
    }
}
