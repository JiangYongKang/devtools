package com.devtools.base64;

import java.util.Base64;

import org.springframework.stereotype.Service;

@Service
public class Base64Service {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_INPUT = "INVALID_INPUT";
    private static final String ERROR_CODE_SIZE_EXCEEDED = "SIZE_EXCEEDED";
    private static final String ERROR_CODE_INVALID_PADDING = "INVALID_PADDING";
    private static final String ERROR_CODE_INVALID_VARIANT = "INVALID_VARIANT";
    private static final String ERROR_CODE_INVALID_POLICY = "INVALID_PADDING_POLICY";
    private static final String ERROR_CODE_MALFORMED_BASE64 = "MALFORMED_BASE64";

    private static final Base64Variant DEFAULT_VARIANT = Base64Variant.STANDARD;
    private static final Base64PaddingPolicy DEFAULT_PADDING_POLICY = Base64PaddingPolicy.REQUIRED;

    private static final int MAX_ENCODE_SIZE = 100 * 1024 * 1024;
    private static final int MAX_DECODE_TEXT_LENGTH = 150 * 1024 * 1024;

    public Base64Result encode(Base64EncodeRequest request) {
        validateEncodeRequest(request);

        Base64Variant variant = request.variant() != null ? request.variant() : DEFAULT_VARIANT;
        Base64PaddingPolicy paddingPolicy = request.paddingPolicy() != null ? request.paddingPolicy() : DEFAULT_PADDING_POLICY;

        byte[] data = request.data();
        if (data.length > MAX_ENCODE_SIZE) {
            throw new Base64Exception(ERROR_CODE_SIZE_EXCEEDED,
                    "Encode input size (" + data.length + " bytes) exceeds limit (" + MAX_ENCODE_SIZE + " bytes)");
        }

        String encoded = doEncode(data, variant, paddingPolicy);

        return new Base64Result(data, encoded, "ENCODE", variant, paddingPolicy);
    }

    public Base64Result decode(Base64DecodeRequest request) {
        validateDecodeRequest(request);

        Base64Variant variant = request.variant() != null ? request.variant() : DEFAULT_VARIANT;
        Base64PaddingPolicy paddingPolicy = request.paddingPolicy() != null ? request.paddingPolicy() : DEFAULT_PADDING_POLICY;

        String text = request.text();
        if (text.length() > MAX_DECODE_TEXT_LENGTH) {
            throw new Base64Exception(ERROR_CODE_SIZE_EXCEEDED,
                    "Decode input length (" + text.length() + " chars) exceeds limit (" + MAX_DECODE_TEXT_LENGTH + " chars)");
        }

        byte[] decoded = doDecode(text, variant, paddingPolicy);

        return new Base64Result(decoded, text, "DECODE", variant, paddingPolicy);
    }

    private void validateEncodeRequest(Base64EncodeRequest request) {
        if (request == null) {
            throw new Base64Exception(ERROR_CODE_NULL_INPUT, "Encode request cannot be null");
        }
        if (request.data() == null) {
            throw new Base64Exception(ERROR_CODE_NULL_INPUT, "Encode data cannot be null");
        }
    }

    private void validateDecodeRequest(Base64DecodeRequest request) {
        if (request == null) {
            throw new Base64Exception(ERROR_CODE_NULL_INPUT, "Decode request cannot be null");
        }
        if (request.text() == null) {
            throw new Base64Exception(ERROR_CODE_NULL_INPUT, "Decode text cannot be null");
        }
    }

    private String doEncode(byte[] data, Base64Variant variant, Base64PaddingPolicy paddingPolicy) {
        Base64.Encoder encoder = getEncoder(variant);

        if (paddingPolicy == Base64PaddingPolicy.FORBIDDEN) {
            encoder = encoder.withoutPadding();
        } else if (paddingPolicy == Base64PaddingPolicy.OPTIONAL) {
            encoder = encoder.withoutPadding();
        }

        return encoder.encodeToString(data);
    }

    private byte[] doDecode(String text, Base64Variant variant, Base64PaddingPolicy paddingPolicy) {
        String normalized = normalizeInput(text, variant);

        validateCharacters(normalized, variant);

        validatePadding(normalized, paddingPolicy);

        if (paddingPolicy == Base64PaddingPolicy.OPTIONAL) {
            normalized = normalizePadding(normalized);
        }

        validateLastBlockBits(normalized, variant);

        Base64.Decoder decoder = getDecoder(variant, paddingPolicy);

        try {
            return decoder.decode(normalized);
        } catch (IllegalArgumentException e) {
            throw new Base64Exception(ERROR_CODE_MALFORMED_BASE64,
                    "Malformed Base64 input: " + truncateForError(text), e);
        }
    }

    private void validateCharacters(String text, Base64Variant variant) {
        int len = text.length();
        int paddingStart = len;
        for (int i = len - 1; i >= 0 && text.charAt(i) == '='; i--) {
            paddingStart = i;
        }

        for (int i = 0; i < paddingStart; i++) {
            char c = text.charAt(i);
            if (!isValidBase64Char(c, variant)) {
                throw new Base64Exception(ERROR_CODE_MALFORMED_BASE64,
                        "Malformed Base64 input: " + truncateForError(text));
            }
        }
    }

    private boolean isValidBase64Char(char c, Base64Variant variant) {
        if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
            return true;
        }
        if (variant == Base64Variant.STANDARD || variant == Base64Variant.MIME) {
            return c == '+' || c == '/';
        } else {
            return c == '-' || c == '_';
        }
    }

    private void validateLastBlockBits(String text, Base64Variant variant) {
        int len = text.length();
        if (len == 0) {
            return;
        }

        int paddingCount = 0;
        for (int i = len - 1; i >= 0 && text.charAt(i) == '='; i--) {
            paddingCount++;
        }

        if (paddingCount == 0) {
            return;
        }

        int lastCharIndex = len - paddingCount - 1;
        if (lastCharIndex < 0) {
            return;
        }

        char lastChar = text.charAt(lastCharIndex);
        int lastCharValue = base64CharToValue(lastChar, variant);

        if (paddingCount == 1) {
            if ((lastCharValue & 0x03) != 0) {
                throw new Base64Exception(ERROR_CODE_MALFORMED_BASE64,
                        "Invalid last block bits: with 1 padding character, last character's low 2 bits must be 0");
            }
        } else if (paddingCount == 2) {
            if ((lastCharValue & 0x0F) != 0) {
                throw new Base64Exception(ERROR_CODE_MALFORMED_BASE64,
                        "Invalid last block bits: with 2 padding characters, last character's low 4 bits must be 0");
            }
        }
    }

    private int base64CharToValue(char c, Base64Variant variant) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= 'a' && c <= 'z') {
            return c - 'a' + 26;
        }
        if (c >= '0' && c <= '9') {
            return c - '0' + 52;
        }
        if (variant == Base64Variant.STANDARD || variant == Base64Variant.MIME) {
            if (c == '+') return 62;
            if (c == '/') return 63;
        } else {
            if (c == '-') return 62;
            if (c == '_') return 63;
        }
        throw new Base64Exception(ERROR_CODE_MALFORMED_BASE64, "Invalid Base64 character: '" + c + "'");
    }

    private String normalizePadding(String text) {
        int paddingCount = 0;
        int len = text.length();
        for (int i = len - 1; i >= 0 && text.charAt(i) == '='; i--) {
            paddingCount++;
        }

        if (paddingCount > 0) {
            return text;
        }

        int mod = len % 4;
        if (mod == 0) {
            return text;
        }

        StringBuilder sb = new StringBuilder(text);
        int needed = 4 - mod;
        for (int i = 0; i < needed; i++) {
            sb.append('=');
        }
        return sb.toString();
    }

    private String normalizeInput(String text, Base64Variant variant) {
        if (variant == Base64Variant.MIME) {
            return text.replaceAll("\\s", "");
        }
        return text;
    }

    private void validatePadding(String text, Base64PaddingPolicy paddingPolicy) {
        int paddingCount = 0;
        int len = text.length();
        for (int i = len - 1; i >= 0 && text.charAt(i) == '='; i--) {
            paddingCount++;
        }

        if (paddingPolicy == Base64PaddingPolicy.FORBIDDEN && paddingCount > 0) {
            throw new Base64Exception(ERROR_CODE_INVALID_PADDING,
                    "Padding is forbidden but found " + paddingCount + " padding characters");
        }

        if (paddingPolicy == Base64PaddingPolicy.REQUIRED) {
            if (len % 4 != 0) {
                throw new Base64Exception(ERROR_CODE_INVALID_PADDING,
                        "Input length not aligned to 4-character boundary: " + len + " characters");
            }
            if (paddingCount > 2) {
                throw new Base64Exception(ERROR_CODE_INVALID_PADDING,
                        "Invalid padding count: " + paddingCount + ". Must be 0, 1, or 2");
            }
            if (paddingCount > 0) {
                int nonPaddingLen = len - paddingCount;
                int expectedPadding = (4 - (nonPaddingLen % 4)) % 4;
                if (paddingCount != expectedPadding) {
                    throw new Base64Exception(ERROR_CODE_INVALID_PADDING,
                            "Required padding mismatch: expected " + expectedPadding + " padding characters, found " + paddingCount);
                }
            }
        }
    }

    private Base64.Encoder getEncoder(Base64Variant variant) {
        return switch (variant) {
            case STANDARD -> Base64.getEncoder();
            case URL_SAFE -> Base64.getUrlEncoder();
            case MIME -> Base64.getMimeEncoder();
        };
    }

    private Base64.Decoder getDecoder(Base64Variant variant, Base64PaddingPolicy paddingPolicy) {
        return switch (variant) {
            case STANDARD -> Base64.getDecoder();
            case URL_SAFE -> Base64.getUrlDecoder();
            case MIME -> Base64.getMimeDecoder();
        };
    }

    private String truncateForError(String text) {
        if (text == null) return "null";
        if (text.length() <= 100) return text;
        return text.substring(0, 100) + "...(truncated)";
    }
}
