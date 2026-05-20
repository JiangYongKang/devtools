package com.devtools.tlsfp.test;

import com.devtools.tlsfp.ClientHelloFields;
import com.devtools.tlsfp.FingerprintNormalizer;
import com.devtools.tlsfp.TlsFingerprintPolicy;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class FingerprintNormalizerTest {

    @Test
    public void testCompleteHandshake() {
        ClientHelloFields fields = new ClientHelloFields(
            "TLSv1.2",
            List.of(0x000A, 0x002F, 0x0035),
            List.of(0, 11, 10, 35),
            List.of(0x0017, 0x0018),
            List.of(0),
            "040308040401050308050501080606010201",
            "h2,http/1.1"
        );

        FingerprintNormalizer normalizer = new FingerprintNormalizer();
        FingerprintNormalizer.NormalizedFingerprint result = normalizer.normalize(fields);

        assertNotNull(result);
        assertEquals(TlsFingerprintPolicy.POLICY_VERSION, result.policyVersion());
        assertEquals(TlsFingerprintPolicy.HASH_TRUNCATE_LENGTH, result.fingerprintKey().length());
        assertFalse(result.isApproximate());
    }

    @Test
    public void testIncompleteHandshake_MissingProtocolVersion() {
        ClientHelloFields fields = new ClientHelloFields(
            null,
            List.of(0x000A, 0x002F),
            List.of(0, 11),
            null,
            null,
            null,
            null
        );

        FingerprintNormalizer normalizer = new FingerprintNormalizer();
        assertThrows(FingerprintNormalizer.IncompleteHandshakeException.class, () -> {
            normalizer.normalize(fields);
        });
    }

    @Test
    public void testIncompleteHandshake_EmptyCipherSuites() {
        ClientHelloFields fields = new ClientHelloFields(
            "TLSv1.3",
            List.of(),
            List.of(0, 11),
            null,
            null,
            null,
            null
        );

        FingerprintNormalizer normalizer = new FingerprintNormalizer();
        assertThrows(FingerprintNormalizer.IncompleteHandshakeException.class, () -> {
            normalizer.normalize(fields);
        });
    }

    @Test
    public void testFingerprintKeyDeterminism() {
        ClientHelloFields fields1 = new ClientHelloFields(
            "TLSv1.2",
            List.of(0x000A, 0x002F, 0x0035),
            List.of(0, 11, 10, 35),
            List.of(0x0017, 0x0018),
            List.of(0),
            "040308040401",
            "h2"
        );

        ClientHelloFields fields2 = new ClientHelloFields(
            "TLSv1.2",
            List.of(0x000A, 0x002F, 0x0035),
            List.of(0, 11, 10, 35),
            List.of(0x0017, 0x0018),
            List.of(0),
            "040308040401",
            "h2"
        );

        FingerprintNormalizer normalizer = new FingerprintNormalizer();
        FingerprintNormalizer.NormalizedFingerprint result1 = normalizer.normalize(fields1);
        FingerprintNormalizer.NormalizedFingerprint result2 = normalizer.normalize(fields2);

        assertEquals(result1.fingerprintKey(), result2.fingerprintKey());
    }
}
