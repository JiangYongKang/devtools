package com.devtools.ipv6addr.test;

import com.devtools.ipv6addr.Ipv6ParseException;
import com.devtools.ipv6addr.Ipv6ParseResult;
import com.devtools.ipv6addr.Ipv6ParseService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class Ipv6ParseServiceTest {

    private final Ipv6ParseService service = new Ipv6ParseService();

    @Test
    public void testParseStandardAddress() {
        Ipv6ParseResult result = service.parse("2001:0db8:85a3:0000:0000:8a2e:0370:7334", false, false, true, true, true);
        assertEquals("2001:db8:85a3::8a2e:370:7334", result.compressedAddress());
        assertEquals("2001:0db8:85a3:0000:0000:8a2e:0370:7334", result.expandedAddress());
        assertEquals(128, result.prefixLength());
        assertTrue(result.isSingleHost());
        assertFalse(result.isIpv4Mapped());
    }

    @Test
    public void testParseCompressedAddress() {
        Ipv6ParseResult result = service.parse("2001:db8:85a3::8a2e:370:7334", false, false, true, true, true);
        assertEquals("2001:0db8:85a3:0000:0000:8a2e:0370:7334", result.expandedAddress());
    }

    @Test
    public void testParseLoopback() {
        Ipv6ParseResult result = service.parse("::1", false, false, true, true, true);
        assertEquals("::1", result.compressedAddress());
        assertEquals("0000:0000:0000:0000:0000:0000:0000:0001", result.expandedAddress());
    }

    @Test
    public void testParseUnspecified() {
        Ipv6ParseResult result = service.parse("::", false, false, true, true, true);
        assertEquals("::", result.compressedAddress());
    }

    @Test
    public void testParseWithPrefix() {
        Ipv6ParseResult result = service.parse("2001:db8::/112", false, false, true, true, true);
        assertEquals(112, result.prefixLength());
        assertEquals(65536L, result.totalAddresses());
    }

    @Test
    public void testIpv4MappedAddress() {
        Ipv6ParseResult result = service.parse("::ffff:192.168.1.1", false, false, true, true, true);
        assertTrue(result.isIpv4Mapped());
        assertEquals("192.168.1.1", result.ipv4Representation());
    }

    @Test
    public void testLinkLocalAddress() {
        Ipv6ParseResult result = service.parse("fe80::1", false, false, true, true, true);
        assertTrue(result.isLinkLocal());
    }

    @Test
    public void testUniqueLocalAddress() {
        Ipv6ParseResult result = service.parse("fd00::1", false, false, true, true, true);
        assertTrue(result.isUniqueLocal());
    }

    @Test
    public void testNetworkAddressForm() {
        Ipv6ParseResult result = service.parse("2001:db8::/32", false, false, true, true, true);
        assertTrue(result.isNetworkAddressForm());
    }

    @Test
    public void testEnumerateRange() {
        Ipv6ParseResult result = service.parse("2001:db8::/125", true, false, true, true, true);
        assertNotNull(result.enumeratedRange());
        assertEquals(8, result.enumeratedRange().size());
    }

    @Test
    public void testNullInput() {
        assertThrows(Ipv6ParseException.class, () -> service.parse(null, false, false, true, true, true));
    }

    @Test
    public void testEmptyAddress() {
        assertThrows(Ipv6ParseException.class, () -> service.parse("", false, false, true, true, true));
    }

    @Test
    public void testInvalidPrefix() {
        assertThrows(Ipv6ParseException.class, () -> service.parse("2001:db8::/129", false, false, true, true, true));
    }

    @Test
    public void testZoneIdNotAllowed() {
        assertThrows(Ipv6ParseException.class, () -> service.parse("fe80::1%eth0", false, false, true, true, true));
    }

    @Test
    public void testContains() {
        assertTrue(service.contains("2001:db8::/32", "2001:db8::1"));
        assertFalse(service.contains("2001:db8::/32", "2001:db9::1"));
    }

    @Test
    public void testEnumerateTooLarge() {
        assertThrows(Ipv6ParseException.class, () -> service.parse("2001:db8::/64", true, false, true, true, true));
    }
}
