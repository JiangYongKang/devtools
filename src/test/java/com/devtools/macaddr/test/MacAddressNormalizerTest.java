package com.devtools.macaddr.test;

import com.devtools.macaddr.MacAddressNormalizer;
import com.devtools.macaddr.MacAddressResult;
import com.devtools.macaddr.MacAddressErrorCode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class MacAddressNormalizerTest {

    private final MacAddressNormalizer normalizer = new MacAddressNormalizer();

    @Test
    public void testColonFormat() {
        MacAddressResult result = normalizer.normalize("00:1a:2b:3c:4d:5e");
        assertTrue(result.isSuccess());
        assertEquals("00:1A:2B:3C:4D:5E", result.getNormalizedMac());
        assertEquals("00-1A-2B", result.getOuiPrefix());
    }

    @Test
    public void testHyphenFormat() {
        MacAddressResult result = normalizer.normalize("00-1A-2B-3C-4D-5E");
        assertTrue(result.isSuccess());
        assertEquals("00:1A:2B:3C:4D:5E", result.getNormalizedMac());
    }

    @Test
    public void testNoSeparatorFormat() {
        MacAddressResult result = normalizer.normalize("001a2b3c4d5e");
        assertTrue(result.isSuccess());
        assertEquals("00:1A:2B:3C:4D:5E", result.getNormalizedMac());
    }

    @Test
    public void testMixedSeparatorFormat() {
        MacAddressResult result = normalizer.normalize("00:1a-2b:3c-4d:5e");
        assertTrue(result.isSuccess());
        assertEquals("00:1A:2B:3C:4D:5E", result.getNormalizedMac());
    }

    @Test
    public void testMulticastBit() {
        MacAddressResult result = normalizer.normalize("01:00:5E:00:00:01");
        assertTrue(result.isSuccess());
        assertTrue(result.isMulticast());
    }

    @Test
    public void testLocalAdminBit() {
        MacAddressResult result = normalizer.normalize("02:00:00:00:00:01");
        assertTrue(result.isSuccess());
        assertTrue(result.isLocalAdmin());
    }

    @Test
    public void testBroadcastAddress() {
        MacAddressResult result = normalizer.normalize("FF:FF:FF:FF:FF:FF");
        assertTrue(result.isSuccess());
        assertTrue(result.isBroadcast());
        assertTrue(result.isMulticast());
    }

    @Test
    public void testAllZeroAddress() {
        MacAddressResult result = normalizer.normalize("00:00:00:00:00:00");
        assertTrue(result.isSuccess());
        assertTrue(result.isAllZero());
    }

    @Test
    public void testInvalidLengthShort() {
        MacAddressResult result = normalizer.normalize("00:11:22");
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.INVALID_LENGTH, result.getErrorCode());
    }

    @Test
    public void testInvalidLengthLong() {
        MacAddressResult result = normalizer.normalize("00:11:22:33:44:55:66");
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.INVALID_LENGTH, result.getErrorCode());
    }

    @Test
    public void testInvalidCharacter() {
        MacAddressResult result = normalizer.normalize("00:1G:22:33:44:55");
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.INVALID_CHARACTER, result.getErrorCode());
    }

    @Test
    public void testNullInput() {
        MacAddressResult result = normalizer.normalize(null);
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.NULL_INPUT, result.getErrorCode());
    }

    @Test
    public void testInputTooLong() {
        String longInput = "00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF";
        MacAddressResult result = normalizer.normalize(longInput);
        assertFalse(result.isSuccess());
        assertEquals(MacAddressErrorCode.INVALID_LENGTH, result.getErrorCode());
        assertEquals(longInput, result.getOriginalInput());
    }
}
