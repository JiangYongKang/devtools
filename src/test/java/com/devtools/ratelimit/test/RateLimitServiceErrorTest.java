package com.devtools.ratelimit.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ratelimit.RateLimitAlgorithm;
import com.devtools.ratelimit.RateLimitBatchRequest;
import com.devtools.ratelimit.RateLimitException;
import com.devtools.ratelimit.RateLimitRequest;
import com.devtools.ratelimit.RateLimitService;

class RateLimitServiceErrorTest {

    private RateLimitService service;

    @BeforeEach
    void setUp() {
        service = new RateLimitService();
    }

    @Test
    void testNullIdentifier() {
        RateLimitRequest request = new RateLimitRequest(
                null,
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("NULL_IDENTIFIER", exception.getErrorCode());
    }

    @Test
    void testIdentifierTooLong() {
        String longId = "a".repeat(RateLimitService.MAX_IDENTIFIER_LENGTH + 1);
        RateLimitRequest request = new RateLimitRequest(
                longId,
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("IDENTIFIER_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testInvalidIdentifierCharacters() {
        RateLimitRequest request = new RateLimitRequest(
                "user@test",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_IDENTIFIER", exception.getErrorCode());
    }

    @Test
    void testNullWindowSize() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                null,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("NULL_WINDOW_SIZE", exception.getErrorCode());
    }

    @Test
    void testWindowSizeTooSmall() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                0L,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_WINDOW_SIZE", exception.getErrorCode());
    }

    @Test
    void testWindowSizeTooLarge() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                RateLimitService.MAX_WINDOW_SIZE_SECONDS + 1,
                100L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_WINDOW_SIZE", exception.getErrorCode());
    }

    @Test
    void testNullLimit() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                null,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("NULL_LIMIT", exception.getErrorCode());
    }

    @Test
    void testLimitTooSmall() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                0L,
                10L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_LIMIT", exception.getErrorCode());
    }

    @Test
    void testNullBurst() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                null,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("NULL_BURST", exception.getErrorCode());
    }

    @Test
    void testBurstExceedsLimit() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                50L,
                100L,
                1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_BURST", exception.getErrorCode());
    }

    @Test
    void testNegativeRequestCount() {
        RateLimitRequest request = new RateLimitRequest(
                "user-123",
                RateLimitAlgorithm.SLIDING_WINDOW,
                60L,
                100L,
                10L,
                -1L
        );

        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquire(request));
        assertEquals("INVALID_REQUEST_COUNT", exception.getErrorCode());
    }

    @Test
    void testBatchSizeExceedsLimit() {
        List<RateLimitRequest> requests = new ArrayList<>();
        for (int i = 0; i <= RateLimitService.MAX_BATCH_SIZE; i++) {
            requests.add(new RateLimitRequest(
                    "user-" + i,
                    RateLimitAlgorithm.SLIDING_WINDOW,
                    60L,
                    100L,
                    10L,
                    1L
            ));
        }

        RateLimitBatchRequest batchRequest = new RateLimitBatchRequest(requests);
        RateLimitException exception = assertThrows(RateLimitException.class,
                () -> service.acquireBatch(batchRequest));
        assertEquals("BATCH_TOO_LARGE", exception.getErrorCode());
    }
}
