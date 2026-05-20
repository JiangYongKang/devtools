package com.devtools.macaddr;

public class MacAddressNormalizer {

    public static final int MAC_BYTES = 6;
    public static final int MAX_INPUT_LENGTH = 32;
    public static final int OUI_BYTES = 3;

    public MacAddressResult normalize(String input) {
        if (input == null) {
            return MacAddressResult.failure(null, MacAddressErrorCode.NULL_INPUT, "MAC address cannot be null");
        }
        if (input.length() > MAX_INPUT_LENGTH) {
            return MacAddressResult.failure(input, MacAddressErrorCode.INVALID_LENGTH, "Input exceeds maximum length of " + MAX_INPUT_LENGTH);
        }

        String cleaned = input.trim();
        byte[] bytes = new byte[MAC_BYTES];
        int byteIndex = 0;
        int charIndex = 0;

        while (charIndex < cleaned.length() && byteIndex < MAC_BYTES * 2) {
            char c = Character.toUpperCase(cleaned.charAt(charIndex));
            if (c == ':' || c == '-') {
                charIndex++;
                continue;
            }
            if (!isHexChar(c)) {
                return MacAddressResult.failure(input, MacAddressErrorCode.INVALID_CHARACTER, "Invalid hex character: " + c);
            }
            int value = hexToInt(c);
            if (byteIndex % 2 == 0) {
                bytes[byteIndex / 2] = (byte) (value << 4);
            } else {
                bytes[byteIndex / 2] |= (byte) value;
            }
            byteIndex++;
            charIndex++;
        }

        if (byteIndex != MAC_BYTES * 2) {
            return MacAddressResult.failure(input, MacAddressErrorCode.INVALID_LENGTH, "MAC address must be 12 hex characters, got " + byteIndex / 2 + " bytes");
        }

        while (charIndex < cleaned.length()) {
            char c = cleaned.charAt(charIndex);
            if (c != ':' && c != '-') {
                return MacAddressResult.failure(input, MacAddressErrorCode.INVALID_LENGTH, "MAC address contains extra hex characters");
            }
            charIndex++;
        }

        boolean isMulticast = (bytes[0] & 0x01) != 0;
        boolean isLocalAdmin = (bytes[0] & 0x02) != 0;
        boolean isBroadcast = isAllFF(bytes);
        boolean isAllZero = isAllZero(bytes);

        String normalized = formatCanonical(bytes);
        String ouiPrefix = formatOui(bytes);

        return MacAddressResult.success(input, normalized, ouiPrefix, isMulticast, isLocalAdmin, isBroadcast, isAllZero, bytes);
    }

    private boolean isHexChar(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F');
    }

    private int hexToInt(char c) {
        if (c >= '0' && c <= '9') {
            return c - '0';
        }
        return 10 + (c - 'A');
    }

    private String formatCanonical(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) {
                sb.append(':');
            }
            sb.append(String.format("%02X", bytes[i]));
        }
        return sb.toString();
    }

    private String formatOui(byte[] bytes) {
        return String.format("%02X-%02X-%02X", bytes[0], bytes[1], bytes[2]);
    }

    private boolean isAllFF(byte[] bytes) {
        for (byte b : bytes) {
            if (b != (byte) 0xFF) {
                return false;
            }
        }
        return true;
    }

    private boolean isAllZero(byte[] bytes) {
        for (byte b : bytes) {
            if (b != 0x00) {
                return false;
            }
        }
        return true;
    }
}
