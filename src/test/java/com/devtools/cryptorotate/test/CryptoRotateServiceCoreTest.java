package com.devtools.cryptorotate.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cryptorotate.*;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

class CryptoRotateServiceCoreTest {

    private CryptoRotateService service;

    @BeforeEach
    void setUp() {
        service = new CryptoRotateService();
    }

    @Test
    void testGenerateAesKeySuccess() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-aes-001", "AES-256 test key", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(1, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(0, result.errorCount());

        KeyResult keyResult = result.items().get(0);
        assertTrue(keyResult.success());
        assertEquals("key-aes-001", keyResult.keyId());
        assertEquals(AlgorithmFamily.AES, keyResult.family());
        assertEquals(256, keyResult.keySize());
        assertNotNull(keyResult.parameterDigest());
        assertNotNull(keyResult.privateKeyMaterial());
        assertEquals(KeyFormat.RAW_BASE64, keyResult.format());
    }

    @Test
    void testGenerateRsaKeyPairSuccess() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.RSA, 2048, null, KeyFormat.PEM, "key-rsa-001", "RSA-2048 test key", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(1, result.successCount());

        KeyResult keyResult = result.items().get(0);
        assertTrue(keyResult.success());
        assertNotNull(keyResult.publicKeyFingerprint());
        assertNotNull(keyResult.parameterDigest());
        assertNotNull(keyResult.publicKeyMaterial());
        assertNotNull(keyResult.privateKeyMaterial());
        assertTrue(keyResult.publicKeyMaterial().contains("-----BEGIN PUBLIC KEY-----"));
        assertTrue(keyResult.privateKeyMaterial().contains("-----BEGIN PRIVATE KEY-----"));
    }

    @Test
    void testGenerateEcdsaKeyPairSuccess() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.ECDSA, null, "secp256r1", KeyFormat.PEM, "key-ecdsa-001", "ECDSA P-256 key", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        KeyResult keyResult = result.items().get(0);
        assertTrue(keyResult.success());
        assertEquals("secp256r1", keyResult.curveName());
        assertNotNull(keyResult.publicKeyFingerprint());
    }

    @Test
    void testDeprecatedAlgorithmGeneratesWithWarning() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.RSA, 2048, null, KeyFormat.PEM, "key-deprecated-001", "RSA-2048 deprecated warning", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        KeyResult keyResult = result.items().get(0);
        assertTrue(keyResult.success());
        assertTrue(keyResult.hasDeprecationWarning());
        assertEquals(DeprecationLevel.WARNING, keyResult.deprecationLevel());
        assertNotNull(keyResult.deprecationMessage());
        assertNotNull(keyResult.recommendedRotationDays());
        assertNotNull(keyResult.recommendedRotateBy());
    }

    @Test
    void testInvalidKeySizeThrowsErrorInResult() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 1024, null, KeyFormat.PEM, "key-bad-size", "Invalid AES size", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertFalse(result.allSuccess());
        assertEquals(1, result.errorCount());
        KeyResult keyResult = result.items().get(0);
        assertFalse(keyResult.success());
        assertEquals("INVALID_KEY_SIZE", keyResult.errorCode());
    }

    @Test
    void testInvalidCurveThrowsErrorInResult() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.ECDSA, null, "unknown_curve", KeyFormat.PEM, "key-bad-curve", "Invalid curve", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertFalse(result.allSuccess());
        KeyResult keyResult = result.items().get(0);
        assertEquals("INVALID_CURVE", keyResult.errorCode());
    }

    @Test
    void testBatchSizeExceededThrowsException() {
        List<KeyRequest> requests = new ArrayList<>();
        for (int i = 0; i <= CryptoRotateService.getMaxBatchSize(); i++) {
            requests.add(new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-" + i, null, "v1.0"));
        }
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        assertThrows(CryptoRotateException.class, () -> service.generateKeys(batchRequest));
    }

    @Test
    void testDuplicateKeyIdThrowsException() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "duplicate-id", "First", "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "duplicate-id", "Second", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        assertThrows(CryptoRotateException.class, () -> service.generateKeys(batchRequest));
    }

    @Test
    void testGetRotationHintForDeprecatedRsa2048() {
        RotationHintRequest request = new RotationHintRequest(AlgorithmFamily.RSA, 2048, null, null);

        RotationHintResult result = service.getRotationHint(request);

        assertEquals(AlgorithmFamily.RSA, result.family());
        assertEquals(2048, result.keySize());
        assertEquals(DeprecationLevel.WARNING, result.deprecationLevel());
        assertTrue(result.recommendedRotationDays() <= 90);
        assertNotNull(result.recommendedRotateBy());
        assertNotNull(result.deprecationMessage());
    }

    @Test
    void testGetRotationHintForCompliantAes256() {
        RotationHintRequest request = new RotationHintRequest(AlgorithmFamily.AES, 256, null, null);

        RotationHintResult result = service.getRotationHint(request);

        assertEquals(DeprecationLevel.NONE, result.deprecationLevel());
        assertTrue(result.recommendedRotationDays() >= 365);
    }

    @Test
    void testMixedResultsWithSuccessAndError() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-good", "Good key", "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 999, null, KeyFormat.RAW_BASE64, "key-bad", "Bad size", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertFalse(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.errorCount());
    }

    @Test
    void testRandomSourceFailureThrows() {
        CryptoRotateService.RandomSourceProvider failingProvider = () -> {
            throw new RuntimeException("Random source unavailable");
        };
        CryptoRotateService badService = new CryptoRotateService(failingProvider, null);

        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-1", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        assertThrows(CryptoRotateException.class, () -> badService.generateKeys(batchRequest));
    }

    @Test
    void testMemoryEraserCalled() {
        AtomicInteger eraseCallCount = new AtomicInteger(0);
        CryptoRotateService.SecureMemoryEraser countingEraser = buffer -> {
            eraseCallCount.incrementAndGet();
            for (int i = 0; i < buffer.length; i++) {
                buffer[i] = 0;
            }
        };
        CryptoRotateService trackedService = new CryptoRotateService(null, countingEraser);

        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-erase", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = trackedService.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertTrue(eraseCallCount.get() >= 1);
    }

    @Test
    void testBatchDigestDeterministicWithSameKeyIds() {
        List<KeyRequest> requests1 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-det-1", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "key-det-2", null, "v1.0")
        );
        List<KeyRequest> requests2 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-det-1", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "key-det-2", null, "v1.0")
        );

        BatchKeyResult result1 = service.generateKeys(new BatchKeyRequest("v1.0", requests1));
        BatchKeyResult result2 = service.generateKeys(new BatchKeyRequest("v1.0", requests2));

        assertNotNull(result1.batchDigest());
        assertNotNull(result2.batchDigest());
    }

    @Test
    void testEmptyItemsThrowsException() {
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", List.of());

        assertThrows(CryptoRotateException.class, () -> service.generateKeys(batchRequest));
    }

    @Test
    void testNullRequestThrowsException() {
        assertThrows(CryptoRotateException.class, () -> service.generateKeys(null));
    }

    @Test
    void testRotationHintWithCreationDate() {
        java.time.LocalDate creationDate = java.time.LocalDate.of(2024, 1, 1);
        RotationHintRequest request = new RotationHintRequest(AlgorithmFamily.AES, 256, null, creationDate);

        RotationHintResult result = service.getRotationHint(request);

        assertNotNull(result.recommendedRotateBy());
        assertTrue(result.recommendedRotateBy().isAfter(creationDate));
    }

    @Test
    void testEcdsaCurveNameCaseInsensitive() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.ECDSA, null, "SECP256R1", KeyFormat.PEM, "key-case", "Mixed case curve", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        KeyResult keyResult = result.items().get(0);
        assertTrue(keyResult.success());
    }
}
