package com.devtools.flakeid.test;

import com.devtools.flakeid.*;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FlakeIdServiceTest {

    private final FlakeIdService service = new FlakeIdService();

    @Test
    void testGenerateSingleSuccess() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, 1);
        FlakeIdGenerateResult result = service.generate(request);

        assertNotNull(result);
        assertEquals(1, result.count());
        assertEquals(1, result.ids().size());
        assertEquals(1L, result.workerId());

        String idStr = result.ids().get(0);
        assertNotNull(idStr);
        assertTrue(idStr.length() >= FlakeIdConfig.DECIMAL_STRING_MIN_LENGTH);
        assertTrue(idStr.length() <= FlakeIdConfig.DECIMAL_STRING_MAX_LENGTH);

        long id = Long.parseLong(idStr);
        assertTrue(id > 0);
    }

    @Test
    void testGenerateBatchSuccess() {
        int batchSize = 10;
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, batchSize);
        FlakeIdGenerateResult result = service.generate(request);

        assertEquals(batchSize, result.count());
        assertEquals(batchSize, result.ids().size());

        Set<String> uniqueIds = new HashSet<>(result.ids());
        assertEquals(batchSize, uniqueIds.size(), "All generated IDs should be unique");
    }

    @Test
    void testGenerateAndParseRoundTrip() {
        FlakeIdGenerateRequest genRequest = new FlakeIdGenerateRequest(42L, 1);
        FlakeIdGenerateResult genResult = service.generate(genRequest);

        String id = genResult.ids().get(0);

        FlakeIdParseRequest parseRequest = new FlakeIdParseRequest(id);
        FlakeIdParseResult parseResult = service.parse(parseRequest);

        assertEquals(id, parseResult.originalId());
        assertEquals(42L, parseResult.workerId());
        assertTrue(parseResult.timestamp() >= FlakeIdConfig.EPOCH);
    }

    @Test
    void testWorkerIdOutOfBoundsThrowsException() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(2000L, 1);
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.generate(request));
        assertEquals("INVALID_WORKER_ID", ex.getErrorCode());
    }

    @Test
    void testWorkerIdNegativeThrowsException() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(-1L, 1);
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.generate(request));
        assertEquals("INVALID_WORKER_ID", ex.getErrorCode());
    }

    @Test
    void testBatchSizeZeroThrowsException() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, 0);
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.generate(request));
        assertEquals("INVALID_BATCH_SIZE", ex.getErrorCode());
    }

    @Test
    void testBatchSizeExceedMaxThrowsException() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, FlakeIdConfig.MAX_BATCH_SIZE + 1);
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.generate(request));
        assertEquals("INVALID_BATCH_SIZE", ex.getErrorCode());
    }

    @Test
    void testNullRequestThrowsException() {
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.generate(null));
        assertEquals("NULL_REQUEST", ex.getErrorCode());
    }

    @Test
    void testParseNullRequestThrowsException() {
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.parse(null));
        assertEquals("NULL_REQUEST", ex.getErrorCode());
    }

    @Test
    void testParseInvalidIdFormatThrowsException() {
        FlakeIdParseRequest request = new FlakeIdParseRequest("not-a-number");
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.parse(request));
        assertEquals("INVALID_ID", ex.getErrorCode());
    }

    @Test
    void testParseIdTooShortThrowsException() {
        FlakeIdParseRequest request = new FlakeIdParseRequest("12345");
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> service.parse(request));
        assertEquals("INVALID_ID", ex.getErrorCode());
    }

    @Test
    void testDefaultWorkerId() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(null, 1);
        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(0L, result.workerId());
    }

    @Test
    void testDefaultCount() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, null);
        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(1, result.count());
    }

    @Test
    void testMaxBatchSizeAllowed() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(1L, FlakeIdConfig.MAX_BATCH_SIZE);
        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(FlakeIdConfig.MAX_BATCH_SIZE, result.count());
        assertEquals(FlakeIdConfig.MAX_BATCH_SIZE, result.ids().size());
    }

    @Test
    void testMaxWorkerIdAllowed() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(FlakeIdConfig.MAX_WORKER_ID, 1);
        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(FlakeIdConfig.MAX_WORKER_ID, result.workerId());
    }

    @Test
    void testZeroWorkerIdAllowed() {
        FlakeIdGenerateRequest request = new FlakeIdGenerateRequest(0L, 1);
        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(0L, result.workerId());
    }

    @Test
    void testWithWorkerIdFactoryMethod() {
        FlakeIdGenerateRequest request = FlakeIdGenerateRequest.withWorkerId(123L);
        assertEquals(123L, request.workerId());
        assertNull(request.count());

        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(123L, result.workerId());
        assertEquals(1, result.count());
    }

    @Test
    void testWithBatchFactoryMethod() {
        FlakeIdGenerateRequest request = FlakeIdGenerateRequest.withBatch(456L, 5);
        assertEquals(456L, request.workerId());
        assertEquals(5, request.count());

        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(456L, result.workerId());
        assertEquals(5, result.count());
        assertEquals(5, result.ids().size());
    }

    @Test
    void testWithDefaultsFactoryMethod() {
        FlakeIdGenerateRequest request = FlakeIdGenerateRequest.withDefaults();
        assertNull(request.workerId());
        assertNull(request.count());

        FlakeIdGenerateResult result = service.generate(request);
        assertEquals(0L, result.workerId());
        assertEquals(1, result.count());
    }
}
