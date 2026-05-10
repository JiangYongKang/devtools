package com.devtools.service.url;

import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.util.ArrayList;
import java.util.List;

@Service
public class UrlEncodeDecodeService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_CHARSET = "INVALID_CHARSET";
    private static final String ERROR_CODE_INVALID_ACTION = "INVALID_ACTION";
    private static final String ERROR_CODE_DECODE_FAILED = "DECODE_FAILED";
    private static final String ERROR_CODE_INVALID_PERCENT_SEQUENCE = "INVALID_PERCENT_SEQUENCE";
    private static final String ERROR_CODE_INVALID_UTF8_SEQUENCE = "INVALID_UTF8_SEQUENCE";

    private static final String DEFAULT_CHARSET = "UTF-8";
    private static final UrlEncodeStyle DEFAULT_STYLE = UrlEncodeStyle.URI_COMPONENT;
    private static final String ACTION_ENCODE = "ENCODE";
    private static final String ACTION_DECODE = "DECODE";

    public UrlEncodeDecodeResult encode(UrlEncodeDecodeRequest request) {
        validateRequest(request, ACTION_ENCODE);

        String charsetName = normalizeCharset(request.charset());
        Charset charset = resolveCharset(charsetName);
        UrlEncodeStyle style = request.style() != null ? request.style() : DEFAULT_STYLE;

        String encoded = doEncode(request.text(), charset, style);

        return new UrlEncodeDecodeResult(encoded, charsetName, ACTION_ENCODE, style);
    }

    public UrlEncodeDecodeResult decode(UrlEncodeDecodeRequest request) {
        validateRequest(request, ACTION_DECODE);

        String charsetName = normalizeCharset(request.charset());
        Charset charset = resolveCharset(charsetName);
        UrlEncodeStyle style = request.style() != null ? request.style() : DEFAULT_STYLE;

        String decoded = doDecode(request.text(), charset, style);

        return new UrlEncodeDecodeResult(decoded, charsetName, ACTION_DECODE, style);
    }

    public UrlEncodeDecodeResult process(UrlEncodeDecodeRequest request) {
        validateRequest(request, null);

        String action = normalizeAction(request.action());
        if (ACTION_ENCODE.equals(action)) {
            return encode(request);
        } else if (ACTION_DECODE.equals(action)) {
            return decode(request);
        } else {
            throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_ACTION,
                    "Invalid action: " + request.action() + ". Must be 'ENCODE' or 'DECODE'");
        }
    }

    public com.devtools.service.timestamp.BatchResult<UrlEncodeDecodeResult> batchProcess(BatchUrlEncodeDecodeRequest request) {
        if (request == null || request.items() == null) {
            throw new UrlEncodeDecodeException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<com.devtools.service.timestamp.BatchResult.BatchResultItem<UrlEncodeDecodeResult>> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < request.items().size(); i++) {
            UrlEncodeDecodeRequest itemRequest = request.items().get(i);
            try {
                UrlEncodeDecodeResult result = process(itemRequest);
                items.add(new com.devtools.service.timestamp.BatchResult.BatchResultItem<>(i, true, result, null, null));
                successCount++;
            } catch (UrlEncodeDecodeException e) {
                items.add(new com.devtools.service.timestamp.BatchResult.BatchResultItem<>(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (request.failFast()) {
                    break;
                }
            }
        }

        return new com.devtools.service.timestamp.BatchResult<>(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    private String doEncode(String text, Charset charset, UrlEncodeStyle style) {
        String encoded = URLEncoder.encode(text, charset);

        if (style == UrlEncodeStyle.URI_COMPONENT) {
            encoded = encoded.replace("+", "%20");
            encoded = encoded.replace("*", "%2A");
        }

        return encoded;
    }

    private String doDecode(String text, Charset charset, UrlEncodeStyle style) {
        String toDecode = text;

        if (style == UrlEncodeStyle.URI_COMPONENT) {
            toDecode = toDecode.replace("%20", "+");
            toDecode = toDecode.replace("%2A", "*");
        }

        validatePercentSequences(toDecode);

        try {
            String decoded = URLDecoder.decode(toDecode, charset);

            if (charset == StandardCharsets.UTF_8) {
                byte[] originalBytes = decodeToBytes(toDecode, charset);
                String reencoded = new String(originalBytes, charset);
                byte[] reencodedBytes = reencoded.getBytes(charset);
                if (!java.util.Arrays.equals(originalBytes, reencodedBytes)) {
                    throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_UTF8_SEQUENCE,
                            "Decoded bytes contain invalid UTF-8 sequence");
                }
            }

            return decoded;
        } catch (IllegalArgumentException e) {
            throw new UrlEncodeDecodeException(ERROR_CODE_DECODE_FAILED,
                    "Failed to decode: " + truncateForError(text), e);
        }
    }

    private void validatePercentSequences(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '%') {
                if (i + 2 >= text.length()) {
                    throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_PERCENT_SEQUENCE,
                            "Incomplete percent sequence at position " + i);
                }
                char hex1 = text.charAt(i + 1);
                char hex2 = text.charAt(i + 2);
                if (!isValidHex(hex1) || !isValidHex(hex2)) {
                    throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_PERCENT_SEQUENCE,
                            "Invalid percent sequence at position " + i + ": %" + hex1 + hex2);
                }
                i += 2;
            }
        }
    }

    private boolean isValidHex(char c) {
        return (c >= '0' && c <= '9') ||
               (c >= 'A' && c <= 'F') ||
               (c >= 'a' && c <= 'f');
    }

    private byte[] decodeToBytes(String text, Charset charset) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '%') {
                int hex1 = hexToInt(text.charAt(i + 1));
                int hex2 = hexToInt(text.charAt(i + 2));
                out.write((hex1 << 4) | hex2);
                i += 2;
            } else if (c == '+') {
                out.write(' ');
            } else {
                byte[] bytes = String.valueOf(c).getBytes(charset);
                out.write(bytes, 0, bytes.length);
            }
        }
        return out.toByteArray();
    }

    private int hexToInt(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        throw new IllegalArgumentException("Invalid hex char: " + c);
    }

    private String truncateForError(String text) {
        if (text == null) return "null";
        if (text.length() <= 100) return text;
        return text.substring(0, 100) + "...(truncated)";
    }

    private String normalizeCharset(String charset) {
        if (charset == null || charset.isBlank()) {
            return DEFAULT_CHARSET;
        }
        return charset.trim();
    }

    private Charset resolveCharset(String charsetName) {
        try {
            return Charset.forName(charsetName);
        } catch (UnsupportedCharsetException e) {
            throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_CHARSET,
                    "Invalid charset: " + charsetName, e);
        }
    }

    private String normalizeAction(String action) {
        if (action == null || action.isBlank()) {
            return null;
        }
        return action.trim().toUpperCase();
    }

    private void validateRequest(UrlEncodeDecodeRequest request, String expectedAction) {
        if (request == null) {
            throw new UrlEncodeDecodeException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.text() == null) {
            throw new UrlEncodeDecodeException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        if (expectedAction != null) {
            String action = normalizeAction(request.action());
            if (action != null && !expectedAction.equals(action)) {
                throw new UrlEncodeDecodeException(ERROR_CODE_INVALID_ACTION,
                        "Invalid action for this endpoint: " + request.action());
            }
        }
    }
}
