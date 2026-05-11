package com.devtools.cidrparse.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cidrparse.CidrBatchParseRequest;
import com.devtools.cidrparse.CidrBatchParseResult;
import com.devtools.cidrparse.CidrParseException;
import com.devtools.cidrparse.CidrParseRequest;
import com.devtools.cidrparse.CidrParseService;

class CidrParseServiceBatchTest {

    private CidrParseService service;

    @BeforeEach
    void setUp() {
        service = new CidrParseService();
    }

    @Test
    void testBatchParseAllSuccess() {
        List<CidrParseRequest> items = Arrays.asList(
                new CidrParseRequest("192.168.1.0/24"),
                new CidrParseRequest("10.0.0.0/8"),
                new CidrParseRequest("172.16.0.0/16")
        );
        CidrBatchParseRequest request = new CidrBatchParseRequest(items, false);
        CidrBatchParseResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());

        assertEquals("192.168.1.0", result.items().get(0).result().networkAddress());
        assertEquals("10.0.0.0", result.items().get(1).result().networkAddress());
        assertEquals("172.16.0.0", result.items().get(2).result().networkAddress());
    }

    @Test
    void testBatchParseWithError() {
        List<CidrParseRequest> items = Arrays.asList(
                new CidrParseRequest("192.168.1.0/24"),
                new CidrParseRequest("192.168.1.100/24"),
                new CidrParseRequest("10.0.0.0/8")
        );

        CidrBatchParseRequest failFastReq = new CidrBatchParseRequest(items, true);
        CidrBatchParseResult failFastResult = service.batchParse(failFastReq);

        assertFalse(failFastResult.allSuccess());
        assertEquals(3, failFastResult.totalCount());
        assertEquals(1, failFastResult.successCount());
        assertEquals(1, failFastResult.failureCount());
        assertEquals(2, failFastResult.items().size());
        assertEquals("HOST_BITS_NON_ZERO", failFastResult.items().get(1).errorCode());

        CidrBatchParseRequest continueReq = new CidrBatchParseRequest(items, false);
        CidrBatchParseResult continueResult = service.batchParse(continueReq);

        assertFalse(continueResult.allSuccess());
        assertEquals(3, continueResult.totalCount());
        assertEquals(2, continueResult.successCount());
        assertEquals(1, continueResult.failureCount());
        assertEquals(3, continueResult.items().size());
        assertFalse(continueResult.items().get(1).success());
        assertTrue(continueResult.items().get(2).success());
    }

    @Test
    void testBatchParseTooLarge() {
        List<CidrParseRequest> largeList = new java.util.ArrayList<>();
        for (int i = 0; i < 101; i++) {
            largeList.add(new CidrParseRequest("192.168." + i + ".0/24"));
        }
        CidrBatchParseRequest request = new CidrBatchParseRequest(largeList, false);
        CidrParseException e = assertThrows(CidrParseException.class, () -> service.batchParse(request));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchParseNullInput() {
        CidrParseException e1 = assertThrows(CidrParseException.class, () -> service.batchParse(null));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        CidrBatchParseRequest nullItems = new CidrBatchParseRequest(null, false);
        CidrParseException e2 = assertThrows(CidrParseException.class, () -> service.batchParse(nullItems));
        assertEquals("NULL_INPUT", e2.getErrorCode());
    }
}
