package com.devtools.uaparse.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.uaparse.DeviceType;
import com.devtools.uaparse.UaBatchParseRequest;
import com.devtools.uaparse.UaBatchParseResult;
import com.devtools.uaparse.UaParseException;
import com.devtools.uaparse.UaParseRequest;
import com.devtools.uaparse.UaParseResult;
import com.devtools.uaparse.UaParseService;

class UaParseContractTest {

    private UaParseService service;

    @BeforeEach
    void setUp() {
        service = new UaParseService();
    }

    @Test
    void testHttpContractSingleParseSuccess() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertNotNull(result);
        assertNotNull(result.browserFamily());
        assertNotNull(result.osFamily());
        assertNotNull(result.deviceFamily());
        assertNotNull(result.deviceType());
        assertNotNull(result.summary());
    }

    @Test
    void testHttpContractSingleParseErrorNull() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest(null)));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testHttpContractSingleParseErrorEmpty() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest("")));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
    }

    @Test
    void testHttpContractSingleParseErrorTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1025; i++) {
            sb.append('a');
        }
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest(sb.toString())));
        assertEquals("INPUT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testHttpContractBatchParseSuccess() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );
        UaBatchParseResult result = service.batchParse(new UaBatchParseRequest(uas, false));

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(2, result.items().size());

        for (UaBatchParseResult.BatchResultItem item : result.items()) {
            assertTrue(item.success());
            assertNull(item.errorCode());
            assertNull(item.errorMessage());
            assertNotNull(item.result());
        }
    }

    @Test
    void testHttpContractBatchParsePartialFailure() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0"
        );
        UaBatchParseResult result = service.batchParse(new UaBatchParseRequest(uas, false));

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertNotNull(result.items().get(0).result());

        assertFalse(result.items().get(1).success());
        assertNotNull(result.items().get(1).errorCode());
        assertNotNull(result.items().get(1).errorMessage());
        assertNull(result.items().get(1).result());

        assertTrue(result.items().get(2).success());
        assertNotNull(result.items().get(2).result());
    }

    @Test
    void testRuleVersionContract() {
        assertEquals("1.0.0", UaParseService.getRuleVersion());
    }

    @Test
    void testLimitsContract() {
        assertEquals(1024, UaParseService.getMaxSingleUaLength());
        assertEquals(100, UaParseService.getMaxBatchSize());
        assertEquals(50000, UaParseService.getMaxBatchLengthProduct());
    }

    @Test
    void testUnknownValueContract() {
        assertEquals("Unknown", UaParseService.getUnknownValue());
    }

    @Test
    void testDeviceTypeEnumValues() {
        assertEquals(6, DeviceType.values().length);
        assertNotNull(DeviceType.DESKTOP);
        assertNotNull(DeviceType.MOBILE);
        assertNotNull(DeviceType.TABLET);
        assertNotNull(DeviceType.TV);
        assertNotNull(DeviceType.BOT);
        assertNotNull(DeviceType.UNKNOWN);
    }

    @Test
    void testCurlExampleValidation() {
        String curlExampleUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(curlExampleUa));

        assertEquals("Chrome", result.browserFamily());
        assertEquals("120", result.browserMajor());
        assertEquals("Windows 10/11", result.osFamily());
        assertEquals("PC", result.deviceFamily());
        assertEquals(DeviceType.DESKTOP, result.deviceType());
        assertTrue(result.summary().contains("Chrome"));
    }

    @Test
    void testBatchCurlExampleValidation() {
        List<String> uas = Arrays.asList(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1"
        );
        UaBatchParseResult result = service.batchParse(new UaBatchParseRequest(uas, false));

        assertTrue(result.allSuccess());
        assertEquals("Chrome", result.items().get(0).result().browserFamily());
        assertEquals("Safari", result.items().get(1).result().browserFamily());
        assertEquals(DeviceType.DESKTOP, result.items().get(0).result().deviceType());
        assertEquals(DeviceType.MOBILE, result.items().get(1).result().deviceType());
    }

    @Test
    void testErrorResponseFieldsContract() {
        try {
            service.parse(new UaParseRequest(""));
            fail("Should have thrown exception");
        } catch (UaParseException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertEquals("EMPTY_INPUT", e.getErrorCode());
            assertTrue(e.getMessage().length() > 0);
        }
    }

    @Test
    void testResponseFieldConsistency() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals(DeviceType.DESKTOP, result.deviceType());
        assertTrue(result.isDesktop());
        assertFalse(result.isMobile());
        assertFalse(result.isTablet());
        assertFalse(result.isBot());

        String mobileUa = "Mozilla/5.0 (Linux; Android 13; SM-G998B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
        UaParseResult mobileResult = service.parse(new UaParseRequest(mobileUa));

        assertEquals(DeviceType.MOBILE, mobileResult.deviceType());
        assertTrue(mobileResult.isMobile());
        assertFalse(mobileResult.isDesktop());
    }

    @Test
    void testVersionParsingConsistency() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.6099.109 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("120", result.browserMajor());
        assertEquals("0", result.browserMinor());
        assertEquals("6099", result.browserPatch());
    }
}
