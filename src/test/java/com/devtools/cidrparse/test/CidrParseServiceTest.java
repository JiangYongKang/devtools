package com.devtools.cidrparse.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cidrparse.CidrParseException;
import com.devtools.cidrparse.CidrParseRequest;
import com.devtools.cidrparse.CidrParseResult;
import com.devtools.cidrparse.CidrParseService;

class CidrParseServiceTest {

    private CidrParseService service;

    @BeforeEach
    void setUp() {
        service = new CidrParseService();
    }

    @Test
    void testParseMainPath() {
        CidrParseRequest req1 = new CidrParseRequest("192.168.1.0/24");
        CidrParseResult r1 = service.parse(req1);
        assertEquals("192.168.1.0", r1.networkAddress());
        assertEquals("192.168.1.255", r1.broadcastAddress());
        assertEquals("192.168.1.1", r1.firstUsableHost());
        assertEquals("192.168.1.254", r1.lastUsableHost());
        assertEquals("255.255.255.0", r1.netmask());
        assertEquals("0.0.0.255", r1.wildcardMask());
        assertEquals(24, r1.prefixLength());
        assertEquals(256L, r1.totalAddresses());
        assertEquals(254L, r1.usableHostCount());
        assertFalse(r1.isSingleHost());
        assertEquals("192.168.1.0/24", r1.normalizedCidr());
        assertNull(r1.enumeratedRange());

        CidrParseRequest req2 = new CidrParseRequest("10.0.0.0/8");
        CidrParseResult r2 = service.parse(req2);
        assertEquals("10.0.0.0", r2.networkAddress());
        assertEquals("10.255.255.255", r2.broadcastAddress());
        assertEquals(8, r2.prefixLength());
        assertEquals(16777216L, r2.totalAddresses());
        assertEquals(16777214L, r2.usableHostCount());

        CidrParseRequest req3 = new CidrParseRequest("192.168.1.1/32");
        CidrParseResult r3 = service.parse(req3);
        assertEquals("192.168.1.1", r3.networkAddress());
        assertEquals("192.168.1.1", r3.broadcastAddress());
        assertEquals("192.168.1.1", r3.firstUsableHost());
        assertEquals("192.168.1.1", r3.lastUsableHost());
        assertEquals(32, r3.prefixLength());
        assertEquals(1L, r3.totalAddresses());
        assertEquals(1L, r3.usableHostCount());
        assertTrue(r3.isSingleHost());
    }

    @Test
    void testParseErrorBranches() {
        CidrParseRequest nullRequest = new CidrParseRequest(null);
        CidrParseException e1 = assertThrows(CidrParseException.class, () -> service.parse(nullRequest));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        CidrParseRequest emptyRequest = new CidrParseRequest("   ");
        CidrParseException e2 = assertThrows(CidrParseException.class, () -> service.parse(emptyRequest));
        assertEquals("EMPTY_CIDR", e2.getErrorCode());

        CidrParseRequest noSlash = new CidrParseRequest("192.168.1.1");
        CidrParseException e3 = assertThrows(CidrParseException.class, () -> service.parse(noSlash));
        assertEquals("INVALID_FORMAT", e3.getErrorCode());

        CidrParseRequest invalidOctet = new CidrParseRequest("192.168.300.0/24");
        CidrParseException e4 = assertThrows(CidrParseException.class, () -> service.parse(invalidOctet));
        assertEquals("INVALID_ADDRESS_OCTET", e4.getErrorCode());
        assertEquals("octet3", e4.getComponent());

        CidrParseRequest invalidPrefixLow = new CidrParseRequest("192.168.1.0/-1");
        CidrParseException e5 = assertThrows(CidrParseException.class, () -> service.parse(invalidPrefixLow));
        assertEquals("INVALID_PREFIX", e5.getErrorCode());
        assertEquals("prefix", e5.getComponent());

        CidrParseRequest invalidPrefixHigh = new CidrParseRequest("192.168.1.0/33");
        CidrParseException e6 = assertThrows(CidrParseException.class, () -> service.parse(invalidPrefixHigh));
        assertEquals("INVALID_PREFIX", e6.getErrorCode());

        CidrParseRequest hostBitsNonZero = new CidrParseRequest("192.168.1.100/24");
        CidrParseException e7 = assertThrows(CidrParseException.class, () -> service.parse(hostBitsNonZero));
        assertEquals("HOST_BITS_NON_ZERO", e7.getErrorCode());
        assertEquals("address", e7.getComponent());

        CidrParseRequest nonNumericPrefix = new CidrParseRequest("192.168.1.0/abc");
        CidrParseException e8 = assertThrows(CidrParseException.class, () -> service.parse(nonNumericPrefix));
        assertEquals("INVALID_PREFIX", e8.getErrorCode());
    }

    @Test
    void testParseEdgeCases() {
        CidrParseRequest zeroPrefix = new CidrParseRequest("0.0.0.0/0");
        CidrParseResult r1 = service.parse(zeroPrefix);
        assertEquals("0.0.0.0", r1.networkAddress());
        assertEquals("255.255.255.255", r1.broadcastAddress());
        assertEquals("0.0.0.1", r1.firstUsableHost());
        assertEquals("255.255.255.254", r1.lastUsableHost());
        assertEquals("0.0.0.0", r1.netmask());
        assertEquals("255.255.255.255", r1.wildcardMask());
        assertEquals(0, r1.prefixLength());
        assertEquals(4294967296L, r1.totalAddresses());
        assertEquals(4294967294L, r1.usableHostCount());

        CidrParseRequest slash31 = new CidrParseRequest("192.168.1.0/31");
        CidrParseResult r2 = service.parse(slash31);
        assertEquals(31, r2.prefixLength());
        assertEquals(2L, r2.totalAddresses());
        assertEquals(2L, r2.usableHostCount());
        assertEquals("192.168.1.0", r2.firstUsableHost());
        assertEquals("192.168.1.1", r2.lastUsableHost());

        CidrParseRequest classB = new CidrParseRequest("172.16.0.0/16");
        CidrParseResult r3 = service.parse(classB);
        assertEquals("255.255.0.0", r3.netmask());
        assertEquals(65536L, r3.totalAddresses());
        assertEquals(65534L, r3.usableHostCount());
    }

    @Test
    void testEnumerateRange() {
        CidrParseRequest enumReq = new CidrParseRequest("192.168.1.248/29", true);
        CidrParseResult r = service.parse(enumReq);
        assertNotNull(r.enumeratedRange());
        assertEquals(8, r.enumeratedRange().size());
        assertEquals("192.168.1.248", r.enumeratedRange().get(0));
        assertEquals("192.168.1.255", r.enumeratedRange().get(7));

        CidrParseRequest tooLargeEnum = new CidrParseRequest("192.168.0.0/15", true);
        CidrParseException e = assertThrows(CidrParseException.class, () -> service.parse(tooLargeEnum));
        assertEquals("ENUMERATE_TOO_LARGE", e.getErrorCode());
    }
}
