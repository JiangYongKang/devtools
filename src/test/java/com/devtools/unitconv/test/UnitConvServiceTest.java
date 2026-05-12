package com.devtools.unitconv.test;

import com.devtools.unitconv.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class UnitConvServiceTest {

    private UnitConverterService service;

    @BeforeEach
    void setUp() {
        service = new UnitConverterService();
    }

    @Test
    void testSiDecimalConversion() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GB",
                "MB",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1000.00"), result.targetValue());
        assertEquals("1000", result.formattedValue());
        assertEquals("GB", result.sourceUnitCanonical());
        assertEquals("MB", result.targetUnitCanonical());
    }

    @Test
    void testIecBinaryConversion() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GiB",
                "MiB",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1024.00"), result.targetValue());
        assertEquals("1024", result.formattedValue());
        assertEquals("GiB", result.sourceUnitCanonical());
        assertEquals("MiB", result.targetUnitCanonical());
    }

    @Test
    void testSiToIecConversion() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GB",
                "GiB",
                RoundingMode.HALF_UP,
                6
        );

        UnitConvertResult result = service.convert(request);

        BigDecimal expected = new BigDecimal("1000000000")
                .divide(new BigDecimal("1073741824"), 6, java.math.RoundingMode.HALF_UP);
        assertEquals(expected, result.targetValue());
    }

    @Test
    void testIecToSiConversion() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GiB",
                "GB",
                RoundingMode.HALF_UP,
                6
        );

        UnitConvertResult result = service.convert(request);

        BigDecimal expected = new BigDecimal("1073741824")
                .divide(new BigDecimal("1000000000"), 6, java.math.RoundingMode.HALF_UP);
        assertEquals(expected, result.targetValue());
    }

    @Test
    void testRoundingModeFloor() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1.5"),
                "GB",
                "MB",
                RoundingMode.FLOOR,
                0
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1500"), result.targetValue());
    }

    @Test
    void testRoundingModeCeiling() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1.0001"),
                "GB",
                "MB",
                RoundingMode.CEILING,
                0
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1001"), result.targetValue());
    }

    @Test
    void testRoundingModeTruncate() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1.999"),
                "GB",
                "MB",
                RoundingMode.TRUNCATE,
                0
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1999"), result.targetValue());
    }

    @Test
    void testUnknownSourceUnit() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "XYZ",
                "GB",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvException exception = assertThrows(UnitConvException.class, () -> service.convert(request));
        assertEquals("INVALID_UNIT", exception.getErrorCode());
    }

    @Test
    void testUnknownTargetUnit() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GB",
                "XYZ",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvException exception = assertThrows(UnitConvException.class, () -> service.convert(request));
        assertEquals("INVALID_UNIT", exception.getErrorCode());
    }

    @Test
    void testBitToByteConversionForbidden() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("8"),
                "b",
                "B",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvException exception = assertThrows(UnitConvException.class, () -> service.convert(request));
        assertEquals("INVALID_UNIT", exception.getErrorCode());
    }

    @Test
    void testNullInput() {
        UnitConvertRequest request = new UnitConvertRequest(
                null,
                "GB",
                "MB",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvException exception = assertThrows(UnitConvException.class, () -> service.convert(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidDecimalPlaces() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "GB",
                "MB",
                RoundingMode.HALF_UP,
                100
        );

        UnitConvException exception = assertThrows(UnitConvException.class, () -> service.convert(request));
        assertEquals("INVALID_ROUNDING", exception.getErrorCode());
    }

    @Test
    void testUnitAliasLowercase() {
        UnitConvertRequest request = new UnitConvertRequest(
                new BigDecimal("1"),
                "gigabyte",
                "megabyte",
                RoundingMode.HALF_UP,
                2
        );

        UnitConvertResult result = service.convert(request);

        assertEquals(new BigDecimal("1000.00"), result.targetValue());
    }

    @Test
    void testIsUnitSupported() {
        assertTrue(UnitConverterService.isUnitSupported("GB"));
        assertTrue(UnitConverterService.isUnitSupported("GiB"));
        assertTrue(UnitConverterService.isUnitSupported("gigabyte"));
        assertFalse(UnitConverterService.isUnitSupported("XYZ"));
        assertFalse(UnitConverterService.isUnitSupported(null));
    }
}
