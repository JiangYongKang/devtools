package com.devtools.ipv4net.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.ipv4net.Ipv4NetRequest;
import com.devtools.ipv4net.Ipv4NetResult;
import com.devtools.ipv4net.Ipv4NetService;

class Ipv4NetServiceSuccessTest {

    private Ipv4NetService service;

    @BeforeEach
    void setUp() {
        service = new Ipv4NetService();
    }

    @Test
    void testPrivateNetworkClassC() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, 24);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("192.168.1.100", result.originalIp());
        assertEquals("255.255.255.0", result.netmask());
        assertEquals(24, result.prefixLength());
        assertEquals("192.168.1.0", result.networkAddress());
        assertEquals("192.168.1.255", result.broadcastAddress());
        assertEquals("192.168.1.1", result.firstUsableHost());
        assertEquals("192.168.1.254", result.lastUsableHost());
        assertEquals(256, result.totalHosts());
        assertEquals(254, result.usableHosts());
        assertEquals("192.168.1.0/24", result.cidrNotation());
        assertEquals("C", result.ipClass());
        assertTrue(result.isPrivateNetwork());
        assertFalse(result.isLoopback());
    }

    @Test
    void testPrivateNetworkClassB() {
        Ipv4NetRequest request = new Ipv4NetRequest("172.16.5.10", "255.255.0.0", null);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("172.16.5.10", result.originalIp());
        assertEquals("255.255.0.0", result.netmask());
        assertEquals(16, result.prefixLength());
        assertEquals("172.16.0.0", result.networkAddress());
        assertEquals("172.16.255.255", result.broadcastAddress());
        assertEquals("172.16.0.1", result.firstUsableHost());
        assertEquals("172.16.255.254", result.lastUsableHost());
        assertEquals(65536, result.totalHosts());
        assertEquals(65534, result.usableHosts());
        assertTrue(result.isPrivateNetwork());
        assertEquals("B", result.ipClass());
    }

    @Test
    void testPrivateNetworkClassA() {
        Ipv4NetRequest request = new Ipv4NetRequest("10.0.0.5", null, 8);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("10.0.0.5", result.originalIp());
        assertEquals("255.0.0.0", result.netmask());
        assertEquals(8, result.prefixLength());
        assertEquals("10.0.0.0", result.networkAddress());
        assertEquals("10.255.255.255", result.broadcastAddress());
        assertTrue(result.isPrivateNetwork());
        assertEquals("A", result.ipClass());
    }

    @Test
    void testLoopbackAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest("127.0.0.1", null, 8);
        Ipv4NetResult result = service.calculate(request);

        assertTrue(result.isLoopback());
        assertEquals("A", result.ipClass());
    }

    @Test
    void testLinkLocalAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest("169.254.1.1", null, 16);
        Ipv4NetResult result = service.calculate(request);

        assertTrue(result.isLinkLocal());
        assertEquals("B", result.ipClass());
    }

    @Test
    void testMulticastAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest("224.0.0.1", null, 4);
        Ipv4NetResult result = service.calculate(request);

        assertTrue(result.isMulticast());
        assertEquals("D", result.ipClass());
    }

    @Test
    void testSlash32SingleHost() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.1.100", null, 32);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("192.168.1.100", result.networkAddress());
        assertEquals("192.168.1.100", result.broadcastAddress());
        assertEquals("192.168.1.100", result.firstUsableHost());
        assertEquals("192.168.1.100", result.lastUsableHost());
        assertEquals(1, result.totalHosts());
        assertEquals(1, result.usableHosts());
    }

    @Test
    void testSlash31PointToPoint() {
        Ipv4NetRequest request = new Ipv4NetRequest("10.0.0.0", null, 31);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("10.0.0.0", result.networkAddress());
        assertEquals("10.0.0.1", result.broadcastAddress());
        assertEquals("10.0.0.0", result.firstUsableHost());
        assertEquals("10.0.0.1", result.lastUsableHost());
        assertEquals(2, result.totalHosts());
        assertEquals(2, result.usableHosts());
    }

    @Test
    void testPublicAddress() {
        Ipv4NetRequest request = new Ipv4NetRequest("8.8.8.8", "255.255.255.0", null);
        Ipv4NetResult result = service.calculate(request);

        assertFalse(result.isPrivateNetwork());
        assertFalse(result.isLoopback());
        assertEquals("A", result.ipClass());
        assertEquals("8.8.8.0", result.networkAddress());
        assertEquals("8.8.8.255", result.broadcastAddress());
    }

    @Test
    void testPrefix20Calculation() {
        Ipv4NetRequest request = new Ipv4NetRequest("192.168.15.100", null, 20);
        Ipv4NetResult result = service.calculate(request);

        assertEquals("255.255.240.0", result.netmask());
        assertEquals("192.168.0.0", result.networkAddress());
        assertEquals("192.168.15.255", result.broadcastAddress());
        assertEquals(4096, result.totalHosts());
        assertEquals(4094, result.usableHosts());
    }
}
