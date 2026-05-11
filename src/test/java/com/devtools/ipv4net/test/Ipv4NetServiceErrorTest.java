package com.devtools.ipv4net.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ipv4net.Ipv4NetBatchRequest;
import com.devtools.ipv4net.Ipv4NetBatchResult;
import com.devtools.ipv4net.Ipv4NetException;
import com.devtools.ipv4net.Ipv4NetRequest;
import com.devtools.ipv4net.Ipv4NetService;

class Ipv4NetServiceErrorTest {

    private Ipv4NetService service;

    @BeforeEach
    void setUp() {
        service = new Ipv4NetService();
    }

    @Test
    void testNullRequest() {
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullIpAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest(null, null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testEmptyIpAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest("   ", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
    }

    @Test
    void testInvalidIpFormat() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_IP", e.getErrorCode());
    }

    @Test
    void testInvalidIpOctet() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.256", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_IP", e.getErrorCode());
    }

    @Test
    void testNegativeOctet() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.-1", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_IP", e.getErrorCode());
    }

    @Test
    void testNoMaskProvided() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, null);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("NO_MASK_PROVIDED", e.getErrorCode());
    }

    @Test
    void testMaskAndPrefixConflict() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", "255.255.255.0", 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("MASK_AND_PREFIX_CONFLICT", e.getErrorCode());
    }

    @Test
    void testInvalidPrefixTooLarge() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, 33);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_PREFIX", e.getErrorCode());
    }

    @Test
    void testInvalidPrefixNegative() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, -1);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_PREFIX", e.getErrorCode());
    }

    @Test
    void testInvalidNetmaskFormat() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", "255.255.255", null);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("INVALID_NETMASK", e.getErrorCode());
    }

    @Test
    void testNonContinuousNetmask() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", "255.255.0.255", null);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("NON_CONTINUOUS_NETMASK", e.getErrorCode());
    }

    @Test
    void testAnotherNonContinuousNetmask() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", "255.0.255.0", null);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("NON_CONTINUOUS_NETMASK", e.getErrorCode());
    }

    @Test
    void testHostBitsAllZero() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.0", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("HOST_BITS_ALL_ZERO", e.getErrorCode());
    }

    @Test
    void testHostBitsAllOne() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.255", null, 24);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("HOST_BITS_ALL_ONE", e.getErrorCode());
    }

    @Test
    void testHostBitsAllZeroClassB() {
        Ipv4NetRequest request = new Ipv4NetRequest("172.16.0.0", null, 16);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("HOST_BITS_ALL_ZERO", e.getErrorCode());
    }

    @Test
    void testHostBitsAllOneClassB() {
        Ipv4NetRequest request = new Ipv4NetRequest("172.16.255.255", null, 16);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.calculate(request));
        assertEquals("HOST_BITS_ALL_ONE", e.getErrorCode());
    }

    @Test
    void testBatchTooLarge() {
        Ipv4NetRequest req = new Ipv4NetRequest("192.168.1.1", null, 24);
        List<Ipv4NetRequest> items = Arrays.asList(new Ipv4NetRequest[101]);
        for (int i = 0; i < 101; i++) {
            items.set(i, req);
        }
        Ipv4NetBatchRequest batchReq = new Ipv4NetBatchRequest(items, false);
        Ipv4NetException e = assertThrows(Ipv4NetException.class, () -> service.batchCalculate(batchReq));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchSuccessWithFailFast() {
        List<Ipv4NetRequest> items = Arrays.asList(
                new Ipv4NetRequest("192.168.1.100", null, 24),
                new Ipv4NetRequest("10.0.0.1", null, 8),
                new Ipv4NetRequest("172.16.5.10", "255.255.0.0", null)
        );
        Ipv4NetBatchRequest batchReq = new Ipv4NetBatchRequest(items, true);
        Ipv4NetBatchResult result = service.batchCalculate(batchReq);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
    }

    @Test
    void testBatchWithErrorFailFast() {
        List<Ipv4NetRequest> items = Arrays.asList(
                new Ipv4NetRequest("192.168.1.100", null, 24),
                new Ipv4NetRequest("invalid", null, 24),
                new Ipv4NetRequest("10.0.0.1", null, 8)
        );
        Ipv4NetBatchRequest batchReq = new Ipv4NetBatchRequest(items, true);
        Ipv4NetBatchResult result = service.batchCalculate(batchReq);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertFalse(result.items().get(2).success());
        assertEquals("BATCH_STOPPED", result.items().get(2).errorCode());
    }

    @Test
    void testBatchWithErrorContinue() {
        List<Ipv4NetRequest> items = Arrays.asList(
                new Ipv4NetRequest("192.168.1.100", null, 24),
                new Ipv4NetRequest("invalid", null, 24),
                new Ipv4NetRequest("10.0.0.1", null, 8)
        );
        Ipv4NetBatchRequest batchReq = new Ipv4NetBatchRequest(items, false);
        Ipv4NetBatchResult result = service.batchCalculate(batchReq);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertTrue(result.items().get(2).success());
    }
}
