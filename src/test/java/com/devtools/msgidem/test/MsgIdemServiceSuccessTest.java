package com.devtools.msgidem.test;

import com.devtools.msgidem.*;
import com.devtools.msgidem.store.InMemoryMsgIdemStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MsgIdemServiceSuccessTest {

    private MsgIdemService service;
    private InMemoryMsgIdemStore store;
    private Clock fixedClock;
    private Instant fixedInstant;

    @BeforeEach
    void setUp() {
        fixedInstant = Instant.parse("2024-01-01T00:00:00Z");
        fixedClock = Clock.fixed(fixedInstant, ZoneId.of("UTC"));
        store = new InMemoryMsgIdemStore();
        service = new MsgIdemService(store, fixedClock);
    }

    @Test
    void testCheckAndStartFirstTimeProcessing() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-123",
                "delivery-001",
                "{\"data\":\"test\"}",
                Map.of(),
                MsgIdemConfig.defaultConfig()
        );

        MsgIdemResult result = service.checkAndStartProcessing(request);

        assertEquals(MsgIdemState.PROCESSING, result.state());
        assertEquals(fixedInstant, result.firstSeenAt());
        assertEquals(0, result.retryCount());
        assertEquals(MsgIdemConfig.DEFAULT_MAX_RETRY_BUDGET, result.remainingBudget());
        assertTrue(result.shouldProcess());
        assertFalse(result.isFinalState());
    }

    @Test
    void testCheckAndStartDuplicateWithSameDeliveryId() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-456",
                "delivery-002",
                "{\"data\":\"test\"}"
        );

        MsgIdemResult first = service.checkAndStartProcessing(request);
        assertEquals(MsgIdemState.PROCESSING, first.state());

        MsgIdemResult second = service.checkAndStartProcessing(request);
        assertEquals(MsgIdemState.PROCESSING, second.state());
        assertEquals(first.compositeKey(), second.compositeKey());
    }

    @Test
    void testMarkSuccessTransitionsToSuccess() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-789",
                "delivery-003",
                "{\"data\":\"test\"}"
        );

        MsgIdemResult checkResult = service.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();

        MsgIdemResult successResult = service.markSuccess(compositeKey, MsgIdemConfig.defaultConfig());

        assertEquals(MsgIdemState.SUCCESS, successResult.state());
        assertTrue(successResult.isFinalState());
        assertFalse(successResult.shouldProcess());
    }

    @Test
    void testMarkFailureWithRetryBudgetRemaining() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-111",
                "delivery-004",
                "{\"data\":\"test\"}",
                Map.of(),
                new MsgIdemConfig(3600, 3, 4096, 65536)
        );

        MsgIdemResult checkResult = service.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();
        assertEquals(3, checkResult.remainingBudget());

        MsgIdemResult failResult = service.markFailure(compositeKey, "Network timeout", request.config());

        assertEquals(MsgIdemState.RETRYING, failResult.state());
        assertEquals(1, failResult.retryCount());
        assertEquals(2, failResult.remainingBudget());
        assertTrue(failResult.shouldProcess());
        assertFalse(failResult.isFinalState());
    }

    @Test
    void testMarkFailureExhaustsBudgetGoesToDeadLetter() {
        MsgIdemConfig config = new MsgIdemConfig(3600, 2, 4096, 65536);
        MsgIdemRequest request = new MsgIdemRequest(
                "order-222",
                "delivery-005",
                "{\"data\":\"test\"}",
                Map.of(),
                config
        );

        MsgIdemResult checkResult = service.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();
        assertEquals(2, checkResult.remainingBudget());

        MsgIdemResult fail1 = service.markFailure(compositeKey, "Error 1", config);
        assertEquals(MsgIdemState.RETRYING, fail1.state());
        assertEquals(1, fail1.retryCount());
        assertEquals(1, fail1.remainingBudget());

        MsgIdemResult fail2 = service.markFailure(compositeKey, "Error 2", config);
        assertEquals(MsgIdemState.RETRYING, fail2.state());
        assertEquals(2, fail2.retryCount());
        assertEquals(0, fail2.remainingBudget());

        MsgIdemResult fail3 = service.markFailure(compositeKey, "Error 3", config);
        assertEquals(MsgIdemState.DEAD_LETTER, fail3.state());
        assertEquals(DeadLetterReason.RETRY_BUDGET_EXHAUSTED, fail3.deadLetterReason());
        assertEquals(0, fail3.remainingBudget());
        assertTrue(fail3.isFinalState());
        assertFalse(fail3.shouldProcess());
    }

    @Test
    void testWindowOverflowResultsInDeadLetter() {
        Instant oldInstant = Instant.parse("2024-01-01T00:00:00Z");
        Clock oldClock = Clock.fixed(oldInstant, ZoneId.of("UTC"));
        InMemoryMsgIdemStore testStore = new InMemoryMsgIdemStore();
        MsgIdemService oldService = new MsgIdemService(testStore, oldClock);

        MsgIdemConfig config = new MsgIdemConfig(60, 3, 4096, 65536);
        MsgIdemRequest request = new MsgIdemRequest(
                "order-window",
                "delivery-100",
                "{\"data\":\"test\"}",
                Map.of(),
                config
        );

        MsgIdemResult checkResult = oldService.checkAndStartProcessing(request);
        String compositeKey = checkResult.compositeKey();

        Instant newInstant = Instant.parse("2024-01-01T00:02:00Z");
        Clock newClock = Clock.fixed(newInstant, ZoneId.of("UTC"));
        MsgIdemService newService = new MsgIdemService(testStore, newClock);

        MsgIdemResult queryResult = newService.queryState(compositeKey, config);

        assertEquals(MsgIdemState.DEAD_LETTER, queryResult.state());
        assertEquals(DeadLetterReason.WINDOW_OVERFLOW, queryResult.deadLetterReason());
        assertTrue(queryResult.isFinalState());
    }

    @Test
    void testValidBusinessKeyFormats() {
        assertTrue(service.isValidBusinessKey("order-123"));
        assertTrue(service.isValidBusinessKey("ORDER_ABC-123"));
        assertTrue(service.isValidBusinessKey("a"));

        assertFalse(service.isValidBusinessKey(null));
        assertFalse(service.isValidBusinessKey(""));
        assertFalse(service.isValidBusinessKey("   "));
        assertFalse(service.isValidBusinessKey("order 123"));
        assertFalse(service.isValidBusinessKey("order@123"));
    }

    @Test
    void testValidDeliveryIdFormats() {
        assertTrue(service.isValidDeliveryId("delivery-001"));
        assertTrue(service.isValidDeliveryId("DELIVERY_1"));
        assertTrue(service.isValidDeliveryId("d"));

        assertFalse(service.isValidDeliveryId(null));
        assertFalse(service.isValidDeliveryId(""));
        assertFalse(service.isValidDeliveryId("delivery 001"));
    }

    @Test
    void testAssembleDeadLetterPayload() {
        MsgIdemRequest request = new MsgIdemRequest(
                "order-payload",
                "delivery-payload",
                "{\"data\":\"original\"}"
        );

        service.checkAndStartProcessing(request);

        DeadLetterPayload payload = service.assembleDeadLetterPayload(
                "order-payload",
                "delivery-payload",
                DeadLetterReason.PROCESSING_ERROR,
                "{\"data\":\"original\"}",
                Map.of("source", "test")
        );

        assertEquals("order-payload", payload.businessKey());
        assertEquals("delivery-payload", payload.deliveryId());
        assertEquals("{\"data\":\"original\"}", payload.originalMessage());
        assertEquals("test", payload.metadata().get("source"));
    }
}
