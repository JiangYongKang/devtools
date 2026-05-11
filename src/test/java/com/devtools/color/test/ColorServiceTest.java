package com.devtools.color.test;

import com.devtools.color.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ColorServiceTest {

    private ColorService service;

    @BeforeEach
    void setUp() {
        service = new ColorService();
    }

    @Test
    void testConvertRoundTrip() {
        String originalHex = "#ff6347";
        ColorConvertRequest toRgb = new ColorConvertRequest(
                originalHex, ColorNotation.RGB,
                RoundingMode.ROUND, ClampingMode.CLAMP, null
        );
        ColorConvertResult rgbResult = service.convert(toRgb);
        assertEquals("rgb(255, 99, 71)", rgbResult.convertedColor());
        assertEquals(ColorNotation.HEX, rgbResult.originalNotation());
        assertEquals(ColorNotation.RGB, rgbResult.targetNotation());

        String rgbString = rgbResult.rgb().rgb();
        ColorConvertRequest toHsl = new ColorConvertRequest(
                rgbString, ColorNotation.HSL,
                RoundingMode.ROUND, ClampingMode.CLAMP, null
        );
        ColorConvertResult hslResult = service.convert(toHsl);
        assertEquals(ColorNotation.RGB, hslResult.originalNotation());
        assertEquals(ColorNotation.HSL, hslResult.targetNotation());
        assertNotNull(hslResult.hsl());

        String hslString = hslResult.hsl().hsl();
        ColorConvertRequest backToHex = new ColorConvertRequest(
                hslString, ColorNotation.HEX,
                RoundingMode.ROUND, ClampingMode.CLAMP, null
        );
        ColorConvertResult hexResult = service.convert(backToHex);
        assertEquals(originalHex, hexResult.convertedColor());
        assertEquals(ColorNotation.HSL, hexResult.originalNotation());
        assertEquals(ColorNotation.HEX, hexResult.targetNotation());
    }

    @Test
    void testOutOfRangeWithRejectMode() {
        ColorConvertRequest request = new ColorConvertRequest(
                "rgb(300, 150, 50)", ColorNotation.HEX,
                RoundingMode.ROUND, ClampingMode.REJECT, null
        );

        ColorException exception = assertThrows(ColorException.class, () -> service.convert(request));
        assertEquals("OUT_OF_RANGE", exception.getErrorCode());
    }

    @Test
    void testInvalidColorFormat() {
        ColorParseResult result = service.parse("not-a-valid-color");

        assertFalse(result.valid());
        assertEquals("INVALID_FORMAT", result.errorCode());
        assertEquals("not-a-valid-color", result.originalColor());
    }

    @Test
    void testParseValidHexColor() {
        ColorParseResult result = service.parse("#FF6347");

        assertTrue(result.valid());
        assertEquals(ColorNotation.HEX, result.notation());
        assertEquals("#ff6347", result.hex().hex6());
        assertNotNull(result.rgb());
        assertNotNull(result.hsl());
    }

    @Test
    void testBatchConvertPartialFailure() {
        List<ColorConvertRequest> items = Arrays.asList(
                ColorConvertRequest.of("#ffffff", ColorNotation.RGB),
                ColorConvertRequest.of("invalid", ColorNotation.HEX),
                ColorConvertRequest.of("#000000", ColorNotation.RGB)
        );
        ColorBatchRequest request = new ColorBatchRequest(items, false);

        ColorBatchResult result = service.batchConvert(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertEquals("rgb(255, 255, 255)", result.items().get(0).result().convertedColor());

        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_FORMAT", result.items().get(1).errorCode());

        assertTrue(result.items().get(2).success());
        assertEquals("rgb(0, 0, 0)", result.items().get(2).result().convertedColor());
    }

    @Test
    void testBatchConvertFailFast() {
        List<ColorConvertRequest> items = Arrays.asList(
                ColorConvertRequest.of("#ffffff", ColorNotation.RGB),
                ColorConvertRequest.of("invalid", ColorNotation.HEX),
                ColorConvertRequest.of("#000000", ColorNotation.RGB)
        );
        ColorBatchRequest request = new ColorBatchRequest(items, true);

        ColorBatchResult result = service.batchConvert(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(2, result.items().size());
    }
}
