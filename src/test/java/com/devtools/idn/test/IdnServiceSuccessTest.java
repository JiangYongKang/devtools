package com.devtools.idn.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.idn.IdnConvertRequest;
import com.devtools.idn.IdnConvertResult;
import com.devtools.idn.IdnService;

class IdnServiceSuccessTest {

    private IdnService service;

    @BeforeEach
    void setUp() {
        service = new IdnService();
    }

    @Test
    void testToPunycodeBasicAscii() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("example.com");
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com", result.outputDomain());
        assertEquals("TO_PUNYCODE", result.direction());
        assertEquals(2, result.labelCount());
    }

    @Test
    void testToUnicodeBasicAscii() {
        IdnConvertRequest request = IdnConvertRequest.toUnicode("example.com");
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com", result.outputDomain());
        assertEquals("TO_UNICODE", result.direction());
    }

    @Test
    void testToPunycodeUpperCaseInput() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("EXAMPLE.COM");
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com", result.outputDomain());
    }

    @Test
    void testToUnicodePreserveCaseOption() {
        IdnConvertRequest request = new IdnConvertRequest(
                "EXAMPLE.COM",
                "TO_UNICODE",
                false,
                null, null, null, null
        );
        IdnConvertResult result = service.convert(request);

        assertEquals("EXAMPLE.COM", result.outputDomain());
    }

    @Test
    void testTrimWhitespace() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("  example.com  ");
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com", result.outputDomain());
    }

    @Test
    void testTrailingDotPreserved() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("example.com.");
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com.", result.outputDomain());
    }

    @Test
    void testMultiLabelAscii() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("sub.example.com");
        IdnConvertResult result = service.convert(request);

        assertEquals(3, result.labelCount());
        assertEquals("sub.example.com", result.outputDomain());
    }

    @Test
    void testDeterministicOutput() {
        String domain = "test.example.org";
        IdnConvertRequest request1 = IdnConvertRequest.toPunycode(domain);
        IdnConvertRequest request2 = IdnConvertRequest.toPunycode(domain);

        IdnConvertResult result1 = service.convert(request1);
        IdnConvertResult result2 = service.convert(request2);

        assertEquals(result1.outputDomain(), result2.outputDomain());
    }

    @Test
    void testOutputDeterministicMultipleTimes() {
        String domain = "foo.bar.baz";
        IdnConvertRequest request = IdnConvertRequest.toUnicode(domain);

        IdnConvertResult r1 = service.convert(request);
        IdnConvertResult r2 = service.convert(request);
        IdnConvertResult r3 = service.convert(request);

        assertEquals(r1.outputDomain(), r2.outputDomain());
        assertEquals(r2.outputDomain(), r3.outputDomain());
    }

    @Test
    void testAllowMixedScriptOption() {
        IdnConvertRequest request = new IdnConvertRequest(
                "example.com",
                "TO_PUNYCODE",
                true,
                true,
                null, null, null
        );
        IdnConvertResult result = service.convert(request);

        assertEquals("example.com", result.outputDomain());
    }

    @Test
    void testDefaultMaxLabelLength() {
        assertEquals(63, IdnService.getDefaultMaxLabelLength());
    }

    @Test
    void testDefaultMaxTotalLength() {
        assertEquals(253, IdnService.getDefaultMaxTotalLength());
    }

    @Test
    void testDefaultMaxLabelCount() {
        assertEquals(127, IdnService.getDefaultMaxLabelCount());
    }

    @Test
    void testDefaultMaxBatchSize() {
        assertEquals(100, IdnService.getDefaultMaxBatchSize());
    }

    @Test
    void testPunycodeLabelsFlagAscii() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("example.com");
        IdnConvertResult result = service.convert(request);

        assertFalse(result.punycodeLabels()[0]);
        assertFalse(result.punycodeLabels()[1]);
    }

    @Test
    void testDirectionFieldInResult() {
        IdnConvertRequest request1 = IdnConvertRequest.toPunycode("test.com");
        IdnConvertResult result1 = service.convert(request1);
        assertEquals("TO_PUNYCODE", result1.direction());

        IdnConvertRequest request2 = IdnConvertRequest.toUnicode("test.com");
        IdnConvertResult result2 = service.convert(request2);
        assertEquals("TO_UNICODE", result2.direction());
    }

    @Test
    void testLowerCaseOutputFlagTrue() {
        IdnConvertRequest request = new IdnConvertRequest(
                "TEST.COM",
                "TO_PUNYCODE",
                true,
                null, null, null, null
        );
        IdnConvertResult result = service.convert(request);
        assertTrue(result.lowerCaseOutput());
        assertEquals("test.com", result.outputDomain());
    }

    @Test
    void testLabelsArrayInResult() {
        IdnConvertRequest request = IdnConvertRequest.toPunycode("a.b.c");
        IdnConvertResult result = service.convert(request);

        assertEquals(3, result.labels().length);
        assertEquals("a", result.labels()[0]);
        assertEquals("b", result.labels()[1]);
        assertEquals("c", result.labels()[2]);
    }
}
