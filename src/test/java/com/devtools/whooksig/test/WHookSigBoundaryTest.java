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

class WHookSigBoundaryTest {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final byte[] TEST_KEY = "test-secret-key-boundary".getBytes(StandardCharsets.UTF_8);
    private static final byte[] TEST_KEY_V2 = "test-secret-key-v2-boundary".getBytes(StandardCharsets.UTF_8);

    @Test
    void testTimestampAtWindowBoundary() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond() - 600;
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
        assertEquals("v1", result.matchedKeyVersion());
    }

    @Test
    void testSignatureWithWhitespace() throws Exception {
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
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, " " + timestampSeconds + " ");
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "  " + signature + "  ");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
    }

    @Test
    void testSignatureWithV1Prefix() throws Exception {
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
        headers.put(WHookSigConfig.SIGNATURE_HEADER, "v1=" + signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
    }

    @Test
    void testEmptyBody() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        byte[] rawBody = new byte[0];

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
    }

    @Test
    void testMultiKeyVersionWithSpecificHeader() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        keys.put("v2", TEST_KEY_V2);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signatureV2 = computeSignature(TEST_KEY_V2, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signatureV2);
        headers.put(WHookSigConfig.KEY_VERSION_HEADER, "v2");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, () -> headers.get(WHookSigConfig.KEY_VERSION_HEADER));

        assertTrue(result.valid());
        assertEquals("v2", result.matchedKeyVersion());
    }

    @Test
    void testSpecificKeyVersionNotFound() throws Exception {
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
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);
        headers.put(WHookSigConfig.KEY_VERSION_HEADER, "v999");

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, () -> headers.get(WHookSigConfig.KEY_VERSION_HEADER));

        assertFalse(result.valid());
        assertEquals("SIGNATURE_MISMATCH", result.errorCode());
    }

    @Test
    void testDeterministicVerification() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"deterministic\",\"id\":123}";
        byte[] rawBody = body.getBytes(StandardCharsets.UTF_8);

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier1 = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result1 = verifier1.verify(headers, rawBody, null);

        WHookSigCoreVerifier verifier2 = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result2 = verifier2.verify(headers, rawBody, null);

        assertEquals(result1.valid(), result2.valid());
        assertEquals(result1.matchedKeyVersion(), result2.matchedKeyVersion());
        assertArrayEquals(result1.rawBody(), result2.rawBody());
    }

    @Test
    void testBodyAtSizeLimit() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        int maxSize = 100;
        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, maxSize, keys);

        long timestampSeconds = now.getEpochSecond();
        byte[] rawBody = new byte[maxSize];

        String signature = computeSignature(TEST_KEY, timestampSeconds, rawBody);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
    }

    @Test
    void testNullBody() throws Exception {
        Instant now = Instant.now();
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1024, keys);

        long timestampSeconds = now.getEpochSecond();
        byte[] rawBody = null;

        String signature = computeSignature(TEST_KEY, timestampSeconds, new byte[0]);

        Map<String, String> headers = new HashMap<>();
        headers.put(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds));
        headers.put(WHookSigConfig.SIGNATURE_HEADER, signature);

        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);
        WHookSigVerificationResult result = verifier.verify(headers, rawBody, null);

        assertTrue(result.valid());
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
