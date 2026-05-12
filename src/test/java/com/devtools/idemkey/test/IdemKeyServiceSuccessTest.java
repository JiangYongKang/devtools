package com.devtools.idemkey.test;

import com.devtools.idemkey.*;
import com.devtools.idemkey.store.InMemoryIdemKeyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IdemKeyServiceSuccessTest {

    private IdemKeyService service;
    private InMemoryIdemKeyStore store;
    private Clock fixedClock;
    private Instant fixedInstant;

    @BeforeEach
    void setUp() {
        fixedInstant = Instant.parse("2024-01-01T00:00:00Z");
        fixedClock = Clock.fixed(fixedInstant, ZoneId.of("UTC"));
        store = new InMemoryIdemKeyStore();
        service = new IdemKeyService(store, fixedClock);
    }

    @Test
    void testGenerateKeySha256Deterministic() {
        List<String> materials = List.of("order-123", "user-456");

        String key1 = service.generateKey(materials, IdemKeyAlgorithm.SHA256_HEX);
        String key2 = service.generateKey(materials, IdemKeyAlgorithm.SHA256_HEX);

        assertEquals(key1, key2);
        assertEquals(64, key1.length());
        assertTrue(key1.matches("^[a-f0-9]{64}$"));
    }

    @Test
    void testGenerateKeyDifferentMaterialsDifferentKey() {
        String key1 = service.generateKey(List.of("order-123"), IdemKeyAlgorithm.SHA256_HEX);
        String key2 = service.generateKey(List.of("order-456"), IdemKeyAlgorithm.SHA256_HEX);

        assertNotEquals(key1, key2);
    }

    @Test
    void testCheckAndSetFirstTimeAccepted() {
        IdemKeyRequest request = new IdemKeyRequest(
                List.of("order-123"),
                IdemKeyAlgorithm.SHA256_HEX,
                60,
                10000
        );

        IdemKeyResult result = service.checkAndSet(request);

        assertEquals(IdemKeyState.ACCEPTED, result.state());
        assertNotNull(result.firstSeenAt());
        assertEquals(fixedInstant, result.firstSeenAt());
        assertTrue(result.windowRemainingSeconds() > 0);
    }

    @Test
    void testCheckAndSetDuplicateReturnsExisting() {
        IdemKeyRequest request = new IdemKeyRequest(
                List.of("order-123"),
                IdemKeyAlgorithm.SHA256_HEX,
                60,
                10000
        );

        IdemKeyResult first = service.checkAndSet(request);
        assertEquals(IdemKeyState.ACCEPTED, first.state());

        IdemKeyResult second = service.checkAndSet(request);
        assertEquals(IdemKeyState.DUPLICATE, second.state());
        assertEquals(first.idemKey(), second.idemKey());
        assertEquals(first.firstSeenAt(), second.firstSeenAt());
    }

    @Test
    void testCheckAndSetWithKeyFirstAccepted() {
        String validKey = "a".repeat(64);
        assertTrue(service.isValidKeyFormat(validKey));

        IdemKeyResult result = service.checkAndSetWithKey(validKey, 60, 10000);

        assertEquals(IdemKeyState.ACCEPTED, result.state());
        assertEquals(validKey, result.idemKey());
    }

    @Test
    void testCheckAndSetWithKeyDuplicate() {
        String validKey = "b".repeat(64);

        IdemKeyResult first = service.checkAndSetWithKey(validKey, 60, 10000);
        assertEquals(IdemKeyState.ACCEPTED, first.state());

        IdemKeyResult second = service.checkAndSetWithKey(validKey, 60, 10000);
        assertEquals(IdemKeyState.DUPLICATE, second.state());
    }

    @Test
    void testIsValidKeyFormat() {
        assertTrue(service.isValidKeyFormat("a".repeat(64)));
        assertTrue(service.isValidKeyFormat("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));

        assertFalse(service.isValidKeyFormat(null));
        assertFalse(service.isValidKeyFormat(""));
        assertFalse(service.isValidKeyFormat("A".repeat(64)));
        assertFalse(service.isValidKeyFormat("g".repeat(64)));
        assertFalse(service.isValidKeyFormat("a".repeat(63)));
        assertFalse(service.isValidKeyFormat("a".repeat(65)));
    }

    @Test
    void testQueryStateForUnknownKey() {
        String validKey = "c".repeat(64);
        IdemKeyState state = service.queryState(validKey, 60);
        assertEquals(IdemKeyState.ACCEPTED, state);
    }

    @Test
    void testQueryStateForDuplicateKey() {
        String validKey = "d".repeat(64);
        service.checkAndSetWithKey(validKey, 60, 10000);

        IdemKeyState state = service.queryState(validKey, 60);
        assertEquals(IdemKeyState.DUPLICATE, state);
    }
}
