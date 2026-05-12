package com.devtools.idn.test;

import com.devtools.idn.IdnConvertRequest;
import com.devtools.idn.IdnException;
import com.devtools.idn.IdnService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class IdnServiceErrorTest {

    private IdnService service;

    @BeforeEach
    void setUp() {
        service = new IdnService();
    }

    @Test
    void testNullRequest() {
        IdnException e = assertThrows(IdnException.class, () -> service.convert(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullDomain() {
        IdnConvertRequest request = new IdnConvertRequest(
                null, "TO_PUNYCODE", null, null, null, null, null
        );
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertEquals("domain", e.getComponent());
    }

    @Test
    void testEmptyDomain() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("EMPTY_DOMAIN", e.getErrorCode());
    }

    @Test
    void testBlankDomain() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("   ");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("EMPTY_DOMAIN", e.getErrorCode());
    }

    @Test
    void testInvalidDirection() {
        IdnConvertRequest request = new IdnConvertRequest(
                "example.com", "INVALID", null, null, null, null, null
        );
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("INVALID_DIRECTION", e.getErrorCode());
    }

    @Test
    void testEmptyLabelLeading() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode(".example.com");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("EMPTY_LABEL", e.getErrorCode());
    }

    @Test
    void testEmptyLabelMiddle() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("example..com");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("EMPTY_LABEL", e.getErrorCode());
    }

    @Test
    void testLabelTooLong() {
        StringBuilder longLabel = new StringBuilder();
        for (int i = 0; i < 70; i++) {
            longLabel.append('a');
        }
        String domain = longLabel + ".com";
        IdnConvertRequest request = IdnConvertRequest.toPunycode(domain);
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("LABEL_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testCustomLabelLengthLimit() {
        IdnConvertRequest request = new IdnConvertRequest(
                "abcd.example.com",
                "TO_PUNYCODE",
                null, null,
                3,
                null, null
        );
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("LABEL_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testTooManyLabels() {
        StringBuilder manyLabels = new StringBuilder();
        for (int i = 0; i < 130; i++) {
            if (i > 0) manyLabels.append('.');
            manyLabels.append('a');
        }
        IdnConvertRequest request = IdnConvertRequest.toPunycode(manyLabels.toString());
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("TOO_MANY_LABELS", e.getErrorCode());
    }

    @Test
    void testCustomLabelCountLimit() {
        IdnConvertRequest request = new IdnConvertRequest(
                "a.b.c.d.e",
                "TO_PUNYCODE",
                null, null, null, null,
                3
        );
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("TOO_MANY_LABELS", e.getErrorCode());
    }

    @Test
    void testCustomTotalLengthLimit() {
        IdnConvertRequest request = new IdnConvertRequest(
                "abcdefghijklmnopqrstuvwxyz.example.com",
                "TO_PUNYCODE",
                null, null, null,
                20,
                null
        );
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("DOMAIN_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testInvalidPunycodeEmptyBody() {
        IdnConvertRequest request = IdnConvertRequest.toUnicode("xn--.com");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("INVALID_PUNYCODE", e.getErrorCode());
    }

    @Test
    void testInvalidLdhCharInPunycode() {
        IdnConvertRequest request = IdnConvertRequest.toUnicode("xn--@.com");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertEquals("INVALID_LDH", e.getErrorCode());
    }

    @Test
    void testBatchTooLarge() {
        java.util.List<IdnConvertRequest> items = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) {
            items.add(IdnConvertRequest.toPunycode("test" + i + ".com"));
        }
        com.devtools.idn.IdnBatchConvertRequest batchRequest =
                new com.devtools.idn.IdnBatchConvertRequest(items);
        IdnException e = assertThrows(IdnException.class, () -> service.batchConvert(batchRequest));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testNullBatchRequest() {
        IdnException e = assertThrows(IdnException.class, () -> service.batchConvert(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullItemsInBatch() {
        com.devtools.idn.IdnBatchConvertRequest batchRequest =
                new com.devtools.idn.IdnBatchConvertRequest(null);
        IdnException e = assertThrows(IdnException.class, () -> service.batchConvert(batchRequest));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testExceptionMessageNotNull() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("");
        IdnException e = assertThrows(IdnException.class, () -> service.convert(request));
        assertNotNull(e.getMessage());
    }
}
