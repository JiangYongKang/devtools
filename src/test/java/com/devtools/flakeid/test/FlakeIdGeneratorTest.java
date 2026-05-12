package com.devtools.flakeid.test;

import com.devtools.flakeid.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlakeIdGeneratorTest {

    @Test
    void testGenerateIdIsPositive() {
        FlakeIdGenerator generator = new FlakeIdGenerator(1);
        long id = generator.nextId();
        assertTrue(id > 0);
    }

    @Test
    void testGenerateIdsAreUnique() {
        FlakeIdGenerator generator = new FlakeIdGenerator(1);
        long id1 = generator.nextId();
        long id2 = generator.nextId();
        assertNotEquals(id1, id2);
    }

    @Test
    void testDifferentWorkerIdGenerateDifferentRanges() {
        FlakeIdGenerator gen1 = new FlakeIdGenerator(1);
        FlakeIdGenerator gen2 = new FlakeIdGenerator(2);

        long id1 = gen1.nextId();
        long id2 = gen2.nextId();

        FlakeIdParts parts1 = FlakeIdGenerator.parse(id1);
        FlakeIdParts parts2 = FlakeIdGenerator.parse(id2);

        assertEquals(1, parts1.workerId());
        assertEquals(2, parts2.workerId());
    }

    @Test
    void testParseRoundTrip() {
        FlakeIdGenerator generator = new FlakeIdGenerator(42);
        long id = generator.nextId();

        FlakeIdParts parts = FlakeIdGenerator.parse(id);
        assertEquals(42, parts.workerId());
        assertTrue(parts.timestamp() >= FlakeIdConfig.EPOCH);
        assertTrue(parts.sequence() >= 0 && parts.sequence() <= FlakeIdConfig.MAX_SEQUENCE);
    }

    @Test
    void testParseFromString() {
        FlakeIdGenerator generator = new FlakeIdGenerator(100);
        long id = generator.nextId();
        String idStr = Long.toString(id);

        FlakeIdParts parts = FlakeIdGenerator.parse(idStr);
        assertEquals(100, parts.workerId());
    }

    @Test
    void testWorkerIdOutOfBoundsThrowsException() {
        FlakeIdException ex1 = assertThrows(FlakeIdException.class, () -> new FlakeIdGenerator(-1));
        assertEquals("INVALID_WORKER_ID", ex1.getErrorCode());

        FlakeIdException ex2 = assertThrows(FlakeIdException.class,
                () -> new FlakeIdGenerator(FlakeIdConfig.MAX_WORKER_ID + 1));
        assertEquals("INVALID_WORKER_ID", ex2.getErrorCode());
    }

    @Test
    void testParseNegativeIdThrowsException() {
        FlakeIdException ex = assertThrows(FlakeIdException.class, () -> FlakeIdGenerator.parse(-1L));
        assertEquals("INVALID_ID", ex.getErrorCode());
    }

    @Test
    void testGetWorkerId() {
        FlakeIdGenerator generator = new FlakeIdGenerator(123);
        assertEquals(123, generator.getWorkerId());
    }
}
