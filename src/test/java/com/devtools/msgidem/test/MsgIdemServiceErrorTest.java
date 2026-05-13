package com.devtools.msgidem.test;

import com.devtools.msgidem.*;
import com.devtools.msgidem.store.InMemoryMsgIdemStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MsgIdemServiceErrorTest {

    private MsgIdemService service;
    private InMemoryMsgIdemStore store;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2024-01-01T00:00:00Z"), ZoneId.of("UTC"));
        store = new InMemoryMsgIdemStore();
        service = new MsgIdemService(store, fixedClock);
    }

    @Test
    void testNullRequestThrowsException() {
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(null));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testNullBusinessKeyThrowsException() {
        MsgIdemRequest request = new MsgIdemRequest(
                null,
                "delivery-001",
                "test"
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testNullDeliveryIdThrowsException() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-123",
                null,
                "test"
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testInvalidBusinessKeyFormatThrowsException() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order 123",
                "delivery-001",
                "test"
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("INVALID_BUSINESS_KEY", ex.getErrorCode());
    }

    @Test
    void testInvalidDeliveryIdFormatThrowsException() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-123",
                "delivery@001",
                "test"
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("INVALID_DELIVERY_ID", ex.getErrorCode());
    }

    @Test
    void testMessageBodyTooLargeThrowsException() {
        MsgIdemConfig config = new MsgIdemConfig(3600, 3, 4096, 100);
        String largeBody = "x".repeat(150);
        MsgIdemRequest request = new MsgIdemRequest(
                "order-123",
                "delivery-001",
                largeBody.toString(),
                Map.of(),
                config
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("MESSAGE_TOO_LARGE", ex.getErrorCode());
    }

    @Test
    void testMetadataTooLargeThrowsException() {
        MsgIdemConfig config = new MsgIdemConfig(3600, 3, 50, 65536);
        Map<String, String> largeMetadata = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            largeMetadata.put("key" + i, "value" + i);
        }
        MsgIdemRequest request = new MsgIdemRequest(
                "order-123",
                "delivery-001",
                "test",
                largeMetadata,
                config
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.checkAndStartProcessing(request));
        assertEquals("METADATA_TOO_LARGE", ex.getErrorCode());
    }

    @Test
    void testQueryNonExistentKeyThrowsException() {
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.queryState("non-existent-key", MsgIdemConfig.defaultConfig()));
        assertEquals("KEY_NOT_FOUND", ex.getErrorCode());
    }

    @Test
    void testMarkSuccessNonExistentKeyThrowsException() {
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.markSuccess("non-existent-key", MsgIdemConfig.defaultConfig()));
        assertEquals("KEY_NOT_FOUND", ex.getErrorCode());
    }

    @Test
    void testMarkFailureNonExistentKeyThrowsException() {
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> service.markFailure("non-existent-key", "error", MsgIdemConfig.defaultConfig()));
        assertEquals("KEY_NOT_FOUND", ex.getErrorCode());
    }

    @Test
    void testStoreFailureThrowsException() {
        InMemoryMsgIdemStore failingStore = new InMemoryMsgIdemStore(true);
        MsgIdemService failingService = new MsgIdemService(failingStore, fixedClock);

        MsgIdemRequest request = new MsgIdemRequest(
                "order-fail",
                "delivery-fail",
                "test"
        );
        MsgIdemException ex = assertThrows(MsgIdemException.class,
                () -> failingService.checkAndStartProcessing(request));
        assertEquals("STORE_FAILURE", ex.getErrorCode());
    }

    @Test
    void testDeadLetterStateCannotBeChangedToSuccess() {
        MsgIdemConfig config = new MsgIdemConfig(3600, 1, 4096, 65536);
        MsgIdemRequest request = new MsgIdemRequest(
                "order-deadlock",
                "delivery-deadlock",
                "test",
                Map.of(),
                config
        );

        MsgIdemResult checkResult = service.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();

        service.markFailure(compositeKey, "Error 1", config);
        MsgIdemResult deadLetterResult = service.markFailure(compositeKey, "Error 2", config);
        assertEquals(MsgIdemState.DEAD_LETTER, deadLetterResult.state());

        MsgIdemResult afterSuccess = service.markSuccess(compositeKey, config);
        assertEquals(MsgIdemState.DEAD_LETTER, afterSuccess.state());
    }

    @Test
    void testSuccessStateCannotBeChangedToDeadLetter() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-success-lock",
                "delivery-success-lock",
                "test"
        );

        MsgIdemResult checkResult = service.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();

        MsgIdemResult successResult = service.markSuccess(compositeKey, MsgIdemConfig.defaultConfig());
        assertEquals(MsgIdemState.SUCCESS, successResult.state());

        MsgIdemResult afterFailure = service.markFailure(compositeKey, "error", MsgIdemConfig.defaultConfig());
        assertEquals(MsgIdemState.SUCCESS, afterFailure.state());
    }
}
