package com.devtools.jwtpayload;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class JwtPayloadService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_TOKEN = "EMPTY_TOKEN";
    private static final String ERROR_CODE_INVALID_SEGMENTS = "INVALID_SEGMENTS";
    private static final String ERROR_CODE_MISSING_HEADER = "MISSING_HEADER";
    private static final String ERROR_CODE_MISSING_PAYLOAD = "MISSING_PAYLOAD";
    private static final String ERROR_CODE_MISSING_SIGNATURE = "MISSING_SIGNATURE";
    private static final String ERROR_CODE_BASE64URL_DECODE_FAILED = "BASE64URL_DECODE_FAILED";
    private static final String ERROR_CODE_JSON_PARSE_FAILED = "JSON_PARSE_FAILED";
    private static final String ERROR_CODE_ALGORITHM_SEGMENT_INVALID = "ALGORITHM_SEGMENT_INVALID";

    private static final String SECURITY_WARNING = "此结果仅为未验证的解码展示，未进行签名验证，不可用于安全决策";
    private static final String AUDIT_NOTE = "仅用于调试与合规抽查的未验证视图";

    private static final int MAX_PAYLOAD_CHAR_LIMIT = 10000;

    private static final ObjectMapper objectMapper = new ObjectMapper();

    public JwtPayloadResult decode(JwtPayloadRequest request) {
        validateRequest(request);
        String token = request.token();
        validateTokenNotEmpty(token);

        String[] segments = splitToken(token);
        validateSegmentsCount(segments);

        String headerSegment = segments[0];
        String payloadSegment = segments[1];
        String signatureSegment = segments[2];

        String headerRaw = decodeBase64Url(headerSegment);
        Map<String, Object> headerJson = parseJson(headerRaw);

        validateAlgorithmPresence(headerJson);

        String payloadRaw = decodeBase64Url(payloadSegment);
        Map<String, Object> payloadJson = parseJson(payloadRaw);

        boolean payloadTruncated = false;
        String payloadRawDisplayed = payloadRaw;
        int displayedLength = payloadRaw.length();

        if (payloadRaw.length() > MAX_PAYLOAD_CHAR_LIMIT) {
            payloadTruncated = true;
            payloadRawDisplayed = payloadRaw.substring(0, MAX_PAYLOAD_CHAR_LIMIT);
            displayedLength = MAX_PAYLOAD_CHAR_LIMIT;
        }

        return new JwtPayloadResult(
                true,
                token,
                headerSegment,
                headerJson,
                payloadSegment,
                payloadJson,
                payloadRawDisplayed,
                signatureSegment,
                SECURITY_WARNING,
                displayedLength,
                payloadTruncated,
                AUDIT_NOTE
        );
    }

    private void validateRequest(JwtPayloadRequest request) {
        if (request == null) {
            throw new JwtPayloadException(ERROR_CODE_NULL_INPUT, "请求对象不能为空");
        }
    }

    private void validateTokenNotEmpty(String token) {
        if (token == null || token.isBlank()) {
            throw new JwtPayloadException(ERROR_CODE_EMPTY_TOKEN, "Token 不能为空");
        }
    }

    private String[] splitToken(String token) {
        return token.split("\\.");
    }

    private void validateSegmentsCount(String[] segments) {
        if (segments.length != 3) {
            throw new JwtPayloadException(ERROR_CODE_INVALID_SEGMENTS,
                    "JWT 必须包含 3 个段（header.payload.signature），实际段数: " + segments.length);
        }

        for (int i = 0; i < segments.length; i++) {
            if (segments[i].isEmpty()) {
                String code = switch (i) {
                    case 0 -> ERROR_CODE_MISSING_HEADER;
                    case 1 -> ERROR_CODE_MISSING_PAYLOAD;
                    default -> ERROR_CODE_MISSING_SIGNATURE;
                };
                throw new JwtPayloadException(code, "JWT 第 " + (i + 1) + " 段不能为空");
            }
        }
    }

    private String decodeBase64Url(String segment) {
        try {
            String padded = addPadding(segment);
            byte[] decoded = Base64.getUrlDecoder().decode(padded);
            return new String(decoded, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new JwtPayloadException(ERROR_CODE_BASE64URL_DECODE_FAILED,
                    "Base64URL 解码失败", e);
        }
    }

    private String addPadding(String base64Url) {
        int padLength = (4 - base64Url.length() % 4) % 4;
        return base64Url + "=".repeat(padLength);
    }

    private Map<String, Object> parseJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            throw new JwtPayloadException(ERROR_CODE_JSON_PARSE_FAILED,
                    "JSON 解析失败: " + truncateForError(json), e);
        }
    }

    private void validateAlgorithmPresence(Map<String, Object> headerJson) {
        Object alg = headerJson.get("alg");
        if (alg == null) {
            throw new JwtPayloadException(ERROR_CODE_ALGORITHM_SEGMENT_INVALID,
                    "标头缺少算法声明 (alg)，无法定位算法信息");
        }
        if (alg instanceof String algStr && algStr.isBlank()) {
            throw new JwtPayloadException(ERROR_CODE_ALGORITHM_SEGMENT_INVALID,
                    "标头算法声明 (alg) 为空");
        }
    }

    private String truncateForError(String text) {
        if (text == null) return "null";
        if (text.length() <= 50) return text;
        return text.substring(0, 50) + "...(truncated)";
    }
}
