package com.devtools.idemkey.test;

import com.devtools.idemkey.*;
import com.devtools.idemkey.store.InMemoryIdemKeyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class IdemKeyServiceErrorTest {

    private IdemKeyService service;
    private InMemoryIdemKeyStore store;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneId.of("UTC"));
        store = new InMemoryIdemKeyStore();
        service = new IdemKeyService(store, fixedClock);
    }

    @Test
    void testGenerateKeyNullMaterials() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(null, IdemKeyAlgorithm.SHA256_HEX));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testGenerateKeyEmptyMaterials() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(List.of(), IdemKeyAlgorithm.SHA256_HEX));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testGenerateKeyNullMaterialInList() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(Arrays.asList("valid", null), IdemKeyAlgorithm.SHA256_HEX));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testGenerateKeyMaterialTooLong() {
        String longMaterial = "x".repeat(IdemKeyService.MAX_KEY_MATERIAL_LENGTH + 1);
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(List.of(longMaterial), IdemKeyAlgorithm.SHA256_HEX));
        assertEquals("INVALID_KEY_MATERIAL", exception.getErrorCode());
    }

    @Test
    void testCheckAndSetWithKeyInvalidFormat() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.checkAndSetWithKey("invalid-key", 60, 10000));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testCheckAndSetWithKeyNull() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.checkAndSetWithKey(null, 60, 10000));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testCheckAndSetWithKeyUpperCase() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.checkAndSetWithKey("A".repeat(64), 60, 10000));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testCheckAndSetNullRequest() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.checkAndSet(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testQueryStateInvalidKey() {
        IdemKeyState state = service.queryState("invalid", 60);
        assertEquals(IdemKeyState.INVALID_KEY, state);
    }

    @Test
    void testWindowFull() {
        IdemKeyService smallWindowService = new IdemKeyService(
                new InMemoryIdemKeyStore(),
                fixedClock
        );

        for (int i = 0; i < 5; i++) {
            smallWindowService.checkAndSet(new IdemKeyRequest(
                    List.of("key-" + i),
                    IdemKeyAlgorithm.SHA256_HEX,
                    60,
                    5
            ));
        }

        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> smallWindowService.checkAndSet(new IdemKeyRequest(
                        List.of("key-exceed"),
                        IdemKeyAlgorithm.SHA256_HEX,
                        60,
                        5
                )));
        assertEquals("WINDOW_FULL", exception.getErrorCode());
    }

    @Test
    void testStoreFailure() {
        store.setSimulateFailure(true);

        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.checkAndSetWithKey("a".repeat(64), 60, 10000));
        assertEquals("STORE_FAILURE", exception.getErrorCode());
    }

    @Test
    void testRawModeInvalidFormat() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(List.of("not-hex-format"), IdemKeyAlgorithm.RAW));
        assertEquals("INVALID_KEY_MATERIAL", exception.getErrorCode());
    }

    @Test
    void testRawModeTooLong() {
        IdemKeyException exception = assertThrows(IdemKeyException.class,
                () -> service.generateKey(List.of("a".repeat(65)), IdemKeyAlgorithm.RAW));
        assertEquals("INVALID_KEY_MATERIAL", exception.getErrorCode());
    }
}
