package com.devtools.tpqsatpreset.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.tpqsatpreset.ThreadPoolPresetException;
import com.devtools.tpqsatpreset.ThreadPoolPresetService;

class ThreadPoolPresetServiceTest {

    private ThreadPoolPresetService service;

    @BeforeEach
    void setUp() {
        service = new ThreadPoolPresetService();
    }

    @Test
    void testSubmitSyncSuccess() {
        Runnable task = () -> {};
        boolean result = service.submitSync("BATCH_PROCESSING", task, 1000L);
        assertTrue(result);
    }

    @Test
    void testSubmitAsyncSuccess() {
        Runnable task = () -> {};
        boolean result = service.submitAsync("ASYNC_GATEWAY", task);
        assertTrue(result);
    }

    @Test
    void testInvalidPresetName() {
        Runnable task = () -> {};
        ThreadPoolPresetException exception = assertThrows(ThreadPoolPresetException.class,
                () -> service.submitSync("INVALID_PRESET", task, 1000L));
        assertEquals("INVALID_PRESET", exception.getErrorCode());
    }

    @Test
    void testNullPresetName() {
        Runnable task = () -> {};
        ThreadPoolPresetException exception = assertThrows(ThreadPoolPresetException.class,
                () -> service.submitSync(null, task, 1000L));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullTask() {
        ThreadPoolPresetException exception = assertThrows(ThreadPoolPresetException.class,
                () -> service.submitSync("BATCH_PROCESSING", null, 1000L));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testGetHealth() {
        ThreadPoolPresetService.HealthResult result = service.getHealth("EVENT_BACKFILL");
        assertNotNull(result);
        assertEquals("EVENT_BACKFILL", result.presetName());
        assertEquals(8, result.corePoolSize());
        assertEquals(16, result.maxPoolSize());
        assertFalse(result.shutdown());
        assertEquals(0, result.queueSize());
    }

    @Test
    void testShutdownPool() {
        service.shutdownPool("BATCH_PROCESSING");
        ThreadPoolPresetException exception = assertThrows(ThreadPoolPresetException.class,
                () -> service.submitSync("BATCH_PROCESSING", () -> {}, 1000L));
        assertEquals("POOL_SHUTDOWN", exception.getErrorCode());
    }

    @Test
    void testResetMetrics() {
        Runnable task = () -> {};
        service.submitSync("ASYNC_GATEWAY", task, 1000L);
        
        ThreadPoolPresetService.HealthResult beforeReset = service.getHealth("ASYNC_GATEWAY");
        assertTrue(beforeReset.submissionCount() > 0);
        
        service.resetMetrics("ASYNC_GATEWAY");
        ThreadPoolPresetService.HealthResult afterReset = service.getHealth("ASYNC_GATEWAY");
        assertEquals(0, afterReset.rejectionCount());
    }

    @Test
    void testMultiplePresets() {
        Runnable task = () -> {};
        assertTrue(service.submitSync("BATCH_PROCESSING", task, 1000L));
        assertTrue(service.submitSync("ASYNC_GATEWAY", task, 1000L));
        assertTrue(service.submitSync("EVENT_BACKFILL", task, 1000L));
    }
}
