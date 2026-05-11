package com.devtools.baseradix.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.baseradix.BaseRadixBatchRequest;
import com.devtools.baseradix.BaseRadixBatchResult;
import com.devtools.baseradix.BaseRadixConvertRequest;
import com.devtools.baseradix.BaseRadixConvertResult;
import com.devtools.baseradix.BaseRadixException;
import com.devtools.baseradix.BaseRadixService;

class BaseRadixServiceTest {

    private BaseRadixService service;

    @BeforeEach
    void setUp() {
        service = new BaseRadixService();
    }

    @Test
    void testConvertMainPath() {
        BaseRadixConvertRequest hexToBin = new BaseRadixConvertRequest(
                "FF", 16, 2, null, null, null, null, null
        );
        BaseRadixConvertResult r1 = service.convert(hexToBin);
        assertEquals("11111111", r1.convertedValue());
        assertEquals(255, r1.numericValue());

        BaseRadixConvertRequest binToDec = new BaseRadixConvertRequest(
                "1010", 2, 10, null, null, null, null, null
        );
        BaseRadixConvertResult r2 = service.convert(binToDec);
        assertEquals("10", r2.convertedValue());
        assertEquals(10, r2.numericValue());

        BaseRadixConvertRequest decToHex = new BaseRadixConvertRequest(
                "255", 10, 16, null, null, null, null, true
        );
        BaseRadixConvertResult r3 = service.convert(decToHex);
        assertEquals("FF", r3.convertedValue());
        assertEquals(255, r3.numericValue());

        BaseRadixConvertRequest withNegative = new BaseRadixConvertRequest(
                "-127", 10, 16, true, null, null, null, null
        );
        BaseRadixConvertResult r4 = service.convert(withNegative);
        assertEquals("-7f", r4.convertedValue());
        assertEquals(-127, r4.numericValue());

        BaseRadixConvertRequest withSeparator = new BaseRadixConvertRequest(
                "1111-1111", 2, 10, null, null, "-", null, null
        );
        BaseRadixConvertResult r5 = service.convert(withSeparator);
        assertEquals("255", r5.convertedValue());

        BaseRadixConvertRequest withPadding = new BaseRadixConvertRequest(
                "255", 10, 2, null, null, null, 12, null
        );
        BaseRadixConvertResult r6 = service.convert(withPadding);
        assertEquals("000011111111", r6.convertedValue());
    }

    @Test
    void testConvertErrorBranches() {
        BaseRadixConvertRequest invalidRadixLow = new BaseRadixConvertRequest(
                "10", 1, 10, null, null, null, null, null
        );
        BaseRadixException e1 = assertThrows(BaseRadixException.class, () -> service.convert(invalidRadixLow));
        assertEquals("INVALID_RADIX", e1.getErrorCode());

        BaseRadixConvertRequest invalidRadixHigh = new BaseRadixConvertRequest(
                "10", 37, 10, null, null, null, null, null
        );
        BaseRadixException e2 = assertThrows(BaseRadixException.class, () -> service.convert(invalidRadixHigh));
        assertEquals("INVALID_RADIX", e2.getErrorCode());

        BaseRadixConvertRequest invalidChar = new BaseRadixConvertRequest(
                "1G", 16, 10, null, null, null, null, null
        );
        BaseRadixException e3 = assertThrows(BaseRadixException.class, () -> service.convert(invalidChar));
        assertEquals("INVALID_CHAR", e3.getErrorCode());

        BaseRadixConvertRequest negativeNotAllowed = new BaseRadixConvertRequest(
                "-100", 10, 16, false, null, null, null, null
        );
        BaseRadixException e4 = assertThrows(BaseRadixException.class, () -> service.convert(negativeNotAllowed));
        assertEquals("NEGATIVE_NOT_ALLOWED", e4.getErrorCode());

        BaseRadixConvertRequest leadingZerosNotAllowed = new BaseRadixConvertRequest(
                "000100", 10, 16, null, false, null, null, null
        );
        BaseRadixException e5 = assertThrows(BaseRadixException.class, () -> service.convert(leadingZerosNotAllowed));
        assertEquals("LEADING_ZEROS_NOT_ALLOWED", e5.getErrorCode());

        BaseRadixConvertRequest nullValue = new BaseRadixConvertRequest(
                null, 10, 16, null, null, null, null, null
        );
        BaseRadixException e6 = assertThrows(BaseRadixException.class, () -> service.convert(nullValue));
        assertEquals("NULL_INPUT", e6.getErrorCode());

        String longOverflow = "9223372036854775808";
        BaseRadixConvertRequest overflow = new BaseRadixConvertRequest(
                longOverflow, 10, 16, null, null, null, null, null
        );
        BaseRadixException e7 = assertThrows(BaseRadixException.class, () -> service.convert(overflow));
        assertEquals("OVERFLOW", e7.getErrorCode());
    }

    @Test
    void testBatchConvert() {
        List<BaseRadixConvertRequest> items = Arrays.asList(
                new BaseRadixConvertRequest("FF", 16, 2, null, null, null, null, null),
                new BaseRadixConvertRequest("1010", 2, 10, null, null, null, null, null),
                new BaseRadixConvertRequest("255", 10, 16, null, null, null, null, null)
        );
        BaseRadixBatchRequest batchReq = new BaseRadixBatchRequest(items, false);
        BaseRadixBatchResult result = service.batchConvert(batchReq);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals("11111111", result.items().get(0).result().convertedValue());
        assertEquals("10", result.items().get(1).result().convertedValue());
        assertEquals("ff", result.items().get(2).result().convertedValue());

        List<BaseRadixConvertRequest> itemsWithError = Arrays.asList(
                new BaseRadixConvertRequest("FF", 16, 2, null, null, null, null, null),
                new BaseRadixConvertRequest("INVALID", 16, 10, null, null, null, null, null),
                new BaseRadixConvertRequest("255", 10, 16, null, null, null, null, null)
        );
        BaseRadixBatchRequest batchFailFast = new BaseRadixBatchRequest(itemsWithError, true);
        BaseRadixBatchResult resultFailFast = service.batchConvert(batchFailFast);

        assertFalse(resultFailFast.allSuccess());
        assertEquals(3, resultFailFast.totalCount());
        assertEquals(1, resultFailFast.successCount());
        assertEquals(1, resultFailFast.failureCount());

        BaseRadixBatchRequest batchContinue = new BaseRadixBatchRequest(itemsWithError, false);
        BaseRadixBatchResult resultContinue = service.batchConvert(batchContinue);

        assertFalse(resultContinue.allSuccess());
        assertEquals(3, resultContinue.totalCount());
        assertEquals(2, resultContinue.successCount());
        assertEquals(1, resultContinue.failureCount());
    }
}
