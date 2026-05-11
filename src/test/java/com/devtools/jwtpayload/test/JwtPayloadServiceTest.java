package com.devtools.jwtpayload.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.jwtpayload.JwtPayloadException;
import com.devtools.jwtpayload.JwtPayloadRequest;
import com.devtools.jwtpayload.JwtPayloadResult;
import com.devtools.jwtpayload.JwtPayloadService;

class JwtPayloadServiceTest {

    private JwtPayloadService service;

    @BeforeEach
    void setUp() {
        service = new JwtPayloadService();
    }

    @Test
    void testDecodeValidThreeSegmentToken() {
        String headerJson = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
        String payloadJson = "{\"sub\":\"1234567890\",\"name\":\"John Doe\",\"iat\":1516239022,\"aud\":\"https://api.example.com\"}";
        String header = base64UrlEncode(headerJson);
        String payload = base64UrlEncode(payloadJson);
        String signature = "SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c";
        String token = header + "." + payload + "." + signature;

        JwtPayloadRequest request = new JwtPayloadRequest(token);
        JwtPayloadResult result = service.decode(request);

        assertTrue(result.isUnverifiedDecodeOnly());
        assertNotNull(result.securityWarning());
        assertTrue(result.securityWarning().contains("未验证"));
        assertTrue(result.securityWarning().contains("不可用于安全决策"));
        assertEquals("HS256", result.headerJson().get("alg"));
        assertEquals("JWT", result.headerJson().get("typ"));
        assertEquals("1234567890", result.payloadJson().get("sub"));
        assertEquals("John Doe", result.payloadJson().get("name"));
        assertEquals("https://api.example.com", result.payloadJson().get("aud"));
        assertEquals(signature, result.signatureSegment());
        assertFalse(result.payloadTruncated());
    }

    @Test
    void testDecodeInvalidSegmentCount() {
        String header = base64UrlEncode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64UrlEncode("{\"sub\":\"123\"}");
        String tokenTwoSegments = header + "." + payload;

        JwtPayloadRequest request = new JwtPayloadRequest(tokenTwoSegments);
        JwtPayloadException exception = assertThrows(JwtPayloadException.class, () -> service.decode(request));

        assertEquals("INVALID_SEGMENTS", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("3 个段"));
    }

    @Test
    void testDecodeLargePayloadTruncation() {
        String largeData = "x".repeat(15000);
        String payloadJson = "{\"sub\":\"test\",\"data\":\"" + largeData + "\"}";

        String header = base64UrlEncode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = base64UrlEncode(payloadJson);
        String signature = "abc123";
        String token = header + "." + payload + "." + signature;

        JwtPayloadRequest request = new JwtPayloadRequest(token);
        JwtPayloadResult result = service.decode(request);

        assertTrue(result.isUnverifiedDecodeOnly());
        assertTrue(result.payloadTruncated());
        assertEquals(10000, result.payloadDisplayedLength());
        assertEquals(10000, result.payloadRaw().length());
    }

    @Test
    void testDecodeMissingAlgorithm() {
        String headerWithoutAlg = base64UrlEncode("{\"typ\":\"JWT\"}");
        String payload = base64UrlEncode("{\"sub\":\"123\"}");
        String token = headerWithoutAlg + "." + payload + ".abc123";

        JwtPayloadRequest request = new JwtPayloadRequest(token);
        JwtPayloadException exception = assertThrows(JwtPayloadException.class, () -> service.decode(request));

        assertEquals("ALGORITHM_SEGMENT_INVALID", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("alg"));
    }

    @Test
    void testDecodeEmptyToken() {
        JwtPayloadRequest request = new JwtPayloadRequest("   ");
        JwtPayloadException exception = assertThrows(JwtPayloadException.class, () -> service.decode(request));

        assertEquals("EMPTY_TOKEN", exception.getErrorCode());
    }

    @Test
    void testDecodeNullRequest() {
        JwtPayloadException exception = assertThrows(JwtPayloadException.class, () -> service.decode(null));

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testDecodeInvalidBase64Url() {
        String token = "!!!invalid!!!.eyJzdWIiOiIxMjMifQ==.abc123";
        JwtPayloadRequest request = new JwtPayloadRequest(token);
        JwtPayloadException exception = assertThrows(JwtPayloadException.class, () -> service.decode(request));

        assertEquals("BASE64URL_DECODE_FAILED", exception.getErrorCode());
    }

    private String base64UrlEncode(String text) {
        String encoded = Base64.getUrlEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
        return encoded.replaceAll("=+$", "");
    }
}
