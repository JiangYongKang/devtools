package com.devtools.whooksig.test;

import com.devtools.whooksig.WHookSigConfig;
import com.devtools.whooksig.WHookSigCoreVerifier;
import com.devtools.whooksig.WHookSigVerificationResult;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class WHookSigCoreTest {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final byte[] TEST_KEY = "my-secret-key-1234567890".getBytes(StandardCharsets.UTF_8);
    private static final byte[] TEST_KEY_V2 = "my-secret-key-v2-abcdef".getBytes(StandardCharsets.UTF_8);

    @Test
    void testValidSignatureVerification() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\",\"id\":123}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
        assertEquals("v1", result.matchedKeyVersion());
        assertArrayEquals(rawBody, result.rawBody());
    }

    @Test
    void testTimestampExpired() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond() - 601;
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("TIMESTAMP_EXPIRED", result.errorCode());
    }

    @Test
    void testSignatureMismatch() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String wrongSignature = "0000000000000000000000000000000000000000000000000000000000000000";

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, wrongSignature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("SIGNATURE_MISMATCH", result.errorCode());
    }

    @Test
    void testMissingTimestampHeader() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "abcdef");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("MISSING_TIMESTAMP", result.errorCode());
    }

    @Test
    void testMissingSignatureHeader() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("MISSING_SIGNATURE", result.errorCode());
    }

    @Test
    void testBodyTooLarge() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 10, keys);

        long timestampSeconds = now.getEpochSecond();
        byte[] rawBody = new byte[100];

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "abcdef");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("BODY_TOO_LARGE", result.errorCode());
    }

    @Test
    void testSignatureWithPrefix() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "sha256=" + signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
        assertEquals("v1", result.matchedKeyVersion());
    }

    @Test
    void testMultipleKeyVersions() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        keys.put("v2", TEST_KEY_V2);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY_V2, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
        assertEquals("v2", result.matchedKeyVersion());
    }

    @Test
    void testTimestampTooFuture() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond() + 601;
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("TIMESTAMP_TOO_FUTURE", result.errorCode());
    }

    @Test
    void testInvalidSignatureEncoding() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "not-valid-hex-xyz!@#");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("INVALID_SIGNATURE_ENCODING", result.errorCode());
    }

    @Test
    void testInvalidTimestampFormat() {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, "not-a-number");
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "abcdef");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertFalse(result.valid());
        assertEquals("INVALID_TIMESTAMP", result.errorCode());
    }

    @Test
    void testCreateDefaultConfig() {
        Map<String, byte[]> originalKeys = new HashMap<>();
        originalKeys.put("v1", TEST_KEY);
        originalKeys.put("v2", TEST_KEY_V2);

        WHookSigConfig config = WHookSigConfig.createDefault(originalKeys);

        assertEquals(WHookSigConfig.DEFAULT_ALLOWED_CLOCK_SKEW_SECONDS, config.allowedClockSkewSeconds());
        assertEquals(WHookSigConfig.DEFAULT_REPLAY_WINDOW_SECONDS, config.replayWindowSeconds());
        assertEquals(WHookSigConfig.DEFAULT_MAX_BODY_BYTES, config.maxBodyBytes());
        assertEquals(2, config.keyVersions().size());
        assertArrayEquals(TEST_KEY, config.keyVersions().get("v1"));
        assertArrayEquals(TEST_KEY_V2, config.keyVersions().get("v2"));

        originalKeys.clear();
        assertEquals(2, config.keyVersions().size());
    }

    @Test
    void testCreateDefaultConfigWithNullKeys() {
        WHookSigConfig config = WHookSigConfig.createDefault(null);

        assertEquals(WHookSigConfig.DEFAULT_ALLOWED_CLOCK_SKEW_SECONDS, config.allowedClockSkewSeconds());
        assertEquals(WHookSigConfig.DEFAULT_REPLAY_WINDOW_SECONDS, config.replayWindowSeconds());
        assertEquals(WHookSigConfig.DEFAULT_MAX_BODY_BYTES, config.maxBodyBytes());
        assertTrue(config.keyVersions().isEmpty());
    }

    private String computeSignature(byte[] key, long timestampSeconds, byte[] rawBody) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, HMAC_ALGORITHM);
        mac.init(secretKeySpec);

        String timestampStr = Long.toString(timestampSeconds);
        byte[] timestampBytes = timestampStr.getBytes(StandardCharsets.UTF_8);
        byte[] dotBytes = new byte[]{(byte) '.'};

        mac.update(timestampBytes);
        mac.update(dotBytes);
        if (rawBody != null && rawBody.length > 0) {
            mac.update(rawBody);
        }

        byte[] signatureBytes = mac.doFinal();
        return bytesToHex(signatureBytes);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
