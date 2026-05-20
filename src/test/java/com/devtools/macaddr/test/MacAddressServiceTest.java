package com.devtools.macaddr.test;

import com.devtools.macaddr.MacAddressService;
import com.devtools.macaddr.MacAddressResult;
import com.devtools.macaddr.BatchResult;
import com.devtools.macaddr.MacAddressErrorCode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

public class MacAddressServiceTest {

    private final MacAddressService service = new MacAddressService();

    @Test
    public void testProcessWithOuiFound() {
        MacAddressResult result = service.process("00:1A:2B:3C:4D:5E", null);
        assertTrue(result.isSuccess());
        assertTrue(result.isOuiFound());
        assertEquals("Cisco Systems, Inc", result.getVendorName());
    }

    @Test
    public void testProcessWithOuiNotFound() {
        MacAddressResult result = service.process("AA:BB:CC:DD:EE:FF", null);
        assertTrue(result.isSuccess());
        assertFalse(result.isOuiFound());
        assertEquals("Unknown Vendor", result.getVendorName());
    }

    @Test
    public void testProcessWithTableVersionMatch() {
        MacAddressResult result = service.process("00:1A:2B:3C:4D:5E", 1L);
        assertTrue(result.isSuccess());
        assertTrue(result.isTableVersionMatch());
    }

    @Test
    public void testProcessWithTableVersionMismatch() {
        MacAddressResult result = service.process("00:1A:2B:3C:4D:5E", 999L);
        assertTrue(result.isSuccess());
        assertFalse(result.isTableVersionMatch());
    }

    @Test
    public void testBatchAllSuccess() {
        List<String> macs = Arrays.asList(
            "00:1A:2B:3C:4D:5E",
            "00:0C:29:3C:4D:5E",
            "08:00:27:3C:4D:5E"
        );
        BatchResult result = service.processBatch(macs, null);
        assertTrue(result.isSuccess());
        assertTrue(result.isAllEntriesSuccessful());
        assertEquals(3, result.getResults().size());
    }

    @Test
    public void testBatchPartialFailure() {
        List<String> macs = Arrays.asList(
            "00:1A:2B:3C:4D:5E",
            "invalid:mac",
            "08:00:27:3C:4D:5E"
        );
        BatchResult result = service.processBatch(macs, null);
        assertTrue(result.isSuccess());
        assertFalse(result.isAllEntriesSuccessful());
        assertEquals(3, result.getResults().size());
        assertTrue(result.getResults().get(0).isSuccess());
        assertFalse(result.getResults().get(1).isSuccess());
        assertTrue(result.getResults().get(2).isSuccess());
    }

    @Test
    public void testBatchExceedsLimit() {
        List<String> macs = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            macs.add("00:11:22:33:44:" + String.format("%02X", i));
        }
        BatchResult result = service.processBatch(macs, null);
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.BATCH_SIZE_EXCEEDED, result.getErrorCode());
    }

    @Test
    public void testBatchAtLimit() {
        List<String> macs = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            macs.add("00:11:22:33:44:" + String.format("%02X", i));
        }
        BatchResult result = service.processBatch(macs, null);
        assertTrue(result.isSuccess());
        assertEquals(100, result.getResults().size());
    }

    @Test
    public void testStableSorting() {
        List<String> macs = Arrays.asList(
            "00:1A:2B:3C:4D:5E",
            "invalid",
            "08:00:27:3C:4D:5E"
        );
        BatchResult result = service.processBatch(macs, null);
        assertEquals("00:1A:2B:3C:4D:5E", result.getResults().get(0).getOriginalInput());
        assertEquals("invalid", result.getResults().get(1).getOriginalInput());
        assertEquals("08:00:27:3C:4D:5E", result.getResults().get(2).getOriginalInput());
    }

    @Test
    public void testDeterministicResults() {
        String mac = "00:1A:2B:3C:4D:5E";
        MacAddressResult result1 = service.process(mac, null);
        MacAddressResult result2 = service.process(mac, null);
        assertEquals(result1.getNormalizedMac(), result2.getNormalizedMac());
        assertEquals(result1.getVendorName(), result2.getVendorName());
        assertEquals(result1.isMulticast(), result2.isMulticast());
    }
}
