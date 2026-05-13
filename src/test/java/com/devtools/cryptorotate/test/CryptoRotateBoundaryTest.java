package com.devtools.cryptorotate.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cryptorotate.AlgorithmFamily;
import com.devtools.cryptorotate.BatchKeyRequest;
import com.devtools.cryptorotate.BatchKeyResult;
import com.devtools.cryptorotate.CryptoRotateException;
import com.devtools.cryptorotate.CryptoRotateService;
import com.devtools.cryptorotate.DeprecationCalendar;
import com.devtools.cryptorotate.DeprecationLevel;
import com.devtools.cryptorotate.KeyFormat;
import com.devtools.cryptorotate.KeyRequest;
import com.devtools.cryptorotate.KeyResult;
import com.devtools.cryptorotate.MinLengthCurve;
import com.devtools.cryptorotate.RotationHintRequest;
import com.devtools.cryptorotate.RotationHintResult;

class CryptoRotateBoundaryTest {

    private CryptoRotateService service;

    @BeforeEach
    void setUp() {
        service = new CryptoRotateService();
    }

    @Test
    void testMaxBatchSizeAllowed() {
        List<KeyRequest> requests = new ArrayList<>();
        for (int i = 0; i < CryptoRotateService.getMaxBatchSize(); i++) {
            requests.add(new KeyRequest(
                    AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "key-" + i, null, "v1.0"
            ));
        }
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(CryptoRotateService.getMaxBatchSize(), result.totalCount());
        assertEquals(CryptoRotateService.getMaxBatchSize(), result.successCount());
    }

    @Test
    void testAllAesKeySizes() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "key-aes-128", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 192, null, KeyFormat.RAW_BASE64, "key-aes-192", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-aes-256", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(3, result.successCount());
        for (KeyResult r : result.items()) {
            assertNotNull(r.privateKeyMaterial());
            assertNotNull(r.parameterDigest());
        }
    }

    @Test
    void testAllRsaKeySizes() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.RSA, 2048, null, KeyFormat.PEM, "key-rsa-2048", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.RSA, 3072, null, KeyFormat.PEM, "key-rsa-3072", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.RSA, 4096, null, KeyFormat.PEM, "key-rsa-4096", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(3, result.successCount());

        assertEquals(DeprecationLevel.WARNING, result.items().get(0).deprecationLevel());
        assertEquals(DeprecationLevel.NONE, result.items().get(1).deprecationLevel());
        assertEquals(DeprecationLevel.NONE, result.items().get(2).deprecationLevel());
    }

    @Test
    void testMultipleEcdsaCurves() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.ECDSA, null, "secp256r1", KeyFormat.PEM, "key-p256", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.ECDSA, null, "secp384r1", KeyFormat.PEM, "key-p384", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.ECDSA, null, "secp521r1", KeyFormat.PEM, "key-p521", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(3, result.successCount());
        for (KeyResult r : result.items()) {
            assertNotNull(r.publicKeyFingerprint());
            assertNotNull(r.publicKeyMaterial());
        }
    }

    @Test
    void testDerBase64Format() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.RSA, 2048, null, KeyFormat.DER_BASE64, "key-der", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        KeyResult r = result.items().get(0);
        assertFalse(r.publicKeyMaterial().contains("-----BEGIN"));
        assertNotNull(r.publicKeyMaterial());
        assertNotNull(r.privateKeyMaterial());
    }

    @Test
    void testMixedAlgorithmBatch() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "key-aes", "AES key", "v1.0"),
                new KeyRequest(AlgorithmFamily.RSA, 3072, null, KeyFormat.PEM, "key-rsa", "RSA key", "v1.0"),
                new KeyRequest(AlgorithmFamily.ECDSA, null, "secp256r1", KeyFormat.PEM, "key-ecdsa", "ECDSA key", "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertEquals(3, result.successCount());
        assertEquals(AlgorithmFamily.AES, result.items().get(0).family());
        assertEquals(AlgorithmFamily.RSA, result.items().get(1).family());
        assertEquals(AlgorithmFamily.ECDSA, result.items().get(2).family());
    }

    @Test
    void testParameterDigestConsistencyForSameParams() {
        List<KeyRequest> requests1 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );
        List<KeyRequest> requests2 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );

        BatchKeyResult r1 = service.generateKeys(new BatchKeyRequest("v1.0", requests1));
        BatchKeyResult r2 = service.generateKeys(new BatchKeyRequest("v1.0", requests2));

        assertEquals(r1.items().get(0).parameterDigest(), r2.items().get(0).parameterDigest());
    }

    @Test
    void testDifferentKeySizesProduceDifferentDigests() {
        List<KeyRequest> requests1 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 128, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );
        List<KeyRequest> requests2 = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );

        BatchKeyResult r1 = service.generateKeys(new BatchKeyRequest("v1.0", requests1));
        BatchKeyResult r2 = service.generateKeys(new BatchKeyRequest("v1.0", requests2));

        assertNotEquals(r1.items().get(0).parameterDigest(), r2.items().get(0).parameterDigest());
    }

    @Test
    void testAllErrorsInBatch() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 999, null, KeyFormat.PEM, "e1", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.ECDSA, null, "bad_curve", KeyFormat.PEM, "e2", null, "v1.0"),
                new KeyRequest(AlgorithmFamily.RSA, 1024, null, KeyFormat.PEM, "e3", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertFalse(result.allSuccess());
        assertEquals(0, result.successCount());
        assertEquals(3, result.errorCount());

        assertEquals("INVALID_KEY_SIZE", result.items().get(0).errorCode());
        assertEquals("INVALID_CURVE", result.items().get(1).errorCode());
        assertEquals("INVALID_KEY_SIZE", result.items().get(2).errorCode());
    }

    @Test
    void testDeprecationCalendarCriticalFor3des() {
        DeprecationCalendar.AlgorithmDeprecationInfo info =
                DeprecationCalendar.getDeprecationInfo(AlgorithmFamily.DEPRECATED_3DES, 112, null);

        assertEquals(DeprecationLevel.CRITICAL, info.level());
        assertTrue(info.getRecommendedRotationDays() <= 30);
        assertNotNull(info.sunsettedDate());
    }

    @Test
    void testMinLengthCurveEnforcement() {
        assertTrue(MinLengthCurve.isKeySizeAllowed(AlgorithmFamily.AES, 128));
        assertTrue(MinLengthCurve.isKeySizeAllowed(AlgorithmFamily.AES, 192));
        assertTrue(MinLengthCurve.isKeySizeAllowed(AlgorithmFamily.AES, 256));
        assertFalse(MinLengthCurve.isKeySizeAllowed(AlgorithmFamily.AES, 64));
        assertFalse(MinLengthCurve.isKeySizeAllowed(AlgorithmFamily.AES, 512));

        assertTrue(MinLengthCurve.isCurveAllowed("secp256r1"));
        assertTrue(MinLengthCurve.isCurveAllowed("SECP256R1"));
        assertFalse(MinLengthCurve.isCurveAllowed("unknown_curve"));
    }

    @Test
    void testAlgorithmFamilySymmetricAsymmetric() {
        assertTrue(AlgorithmFamily.AES.isSymmetric());
        assertTrue(AlgorithmFamily.DEPRECATED_3DES.isSymmetric());
        assertFalse(AlgorithmFamily.RSA.isSymmetric());
        assertFalse(AlgorithmFamily.ECDSA.isSymmetric());
        assertFalse(AlgorithmFamily.EDDSA.isSymmetric());

        assertTrue(AlgorithmFamily.RSA.isAsymmetric());
        assertTrue(AlgorithmFamily.ECDSA.isAsymmetric());
        assertTrue(AlgorithmFamily.EDDSA.isAsymmetric());
    }

    @Test
    void testNormalizedCurveName() {
        KeyRequest req1 = new KeyRequest(AlgorithmFamily.ECDSA, null, "SECP256R1", null, "k1", null, "v1.0");
        KeyRequest req2 = new KeyRequest(AlgorithmFamily.ECDSA, null, "secp256r1", null, "k2", null, "v1.0");

        assertEquals(req1.normalizedCurveName(), req2.normalizedCurveName());
        assertEquals("secp256r1", req1.normalizedCurveName());
    }

    @Test
    void testRotationHintImminentForCritical() {
        RotationHintRequest request = new RotationHintRequest(
                AlgorithmFamily.DEPRECATED_3DES, 112, null, null
        );
        RotationHintResult result = service.getRotationHint(request);

        assertTrue(result.isDeprecationImminent());
        assertEquals(DeprecationLevel.CRITICAL, result.deprecationLevel());
    }

    @Test
    void testNullHintFamilyThrows() {
        RotationHintRequest request = new RotationHintRequest(null, 256, null, null);

        assertThrows(CryptoRotateException.class, () -> service.getRotationHint(request));
    }

    @Test
    void testTemplateVersionInBatchResult() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("custom-v2.3", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertEquals("custom-v2.3", result.templateVersion());
    }

    @Test
    void testDefaultTemplateVersion() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, "k1", null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest(null, requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertNotNull(result.templateVersion());
    }

    @Test
    void testAutoGeneratedKeyIdWhenNotProvided() {
        List<KeyRequest> requests = List.of(
                new KeyRequest(AlgorithmFamily.AES, 256, null, KeyFormat.RAW_BASE64, null, null, "v1.0")
        );
        BatchKeyRequest batchRequest = new BatchKeyRequest("v1.0", requests);

        BatchKeyResult result = service.generateKeys(batchRequest);

        assertTrue(result.allSuccess());
        assertNotNull(result.items().get(0).keyId());
        assertTrue(result.items().get(0).keyId().startsWith("key-"));
    }
}
