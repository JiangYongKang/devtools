package com.devtools.uaparse.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.uaparse.DeviceType;
import com.devtools.uaparse.UaParseException;
import com.devtools.uaparse.UaParseRequest;
import com.devtools.uaparse.UaParseResult;
import com.devtools.uaparse.UaParseService;

class UaParseServiceTest {

    private UaParseService service;

    @BeforeEach
    void setUp() {
        service = new UaParseService();
    }

    @Test
    void testDesktopChromeWindows() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Chrome", result.browserFamily());
        assertEquals("120", result.browserMajor());
        assertEquals("Windows 10/11", result.osFamily());
        assertEquals("10", result.osMajor());
        assertEquals("PC", result.deviceFamily());
        assertEquals(DeviceType.DESKTOP, result.deviceType());
        assertTrue(result.isDesktop());
        assertFalse(result.isMobile());
        assertFalse(result.isBot());
        assertFalse(result.truncated());
    }

    @Test
    void testDesktopFirefoxMac() {
        String ua = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Firefox/119.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Firefox", result.browserFamily());
        assertEquals("119", result.browserMajor());
        assertEquals("Mac OS X", result.osFamily());
        assertEquals("10", result.osMajor());
        assertEquals("15", result.osMinor());
        assertEquals("Mac", result.deviceFamily());
        assertEquals("Apple", result.deviceBrand());
        assertEquals(DeviceType.DESKTOP, result.deviceType());
    }

    @Test
    void testDesktopSafariMac() {
        String ua = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Safari", result.browserFamily());
        assertEquals("17", result.browserMajor());
        assertEquals("Mac OS X", result.osFamily());
    }

    @Test
    void testDesktopEdgeWindows() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Edge", result.browserFamily());
        assertEquals("120", result.browserMajor());
    }

    @Test
    void testDesktopIe11() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; WOW64; Trident/7.0; rv:11.0) like Gecko";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("IE", result.browserFamily());
        assertEquals("11", result.browserMajor());
        assertEquals("Windows 10/11", result.osFamily());
    }

    @Test
    void testDesktopOpera() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 OPR/105.0.0.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Opera", result.browserFamily());
        assertEquals("105", result.browserMajor());
    }

    @Test
    void testDesktopLinuxChrome() {
        String ua = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Chrome", result.browserFamily());
        assertEquals("Linux", result.osFamily());
        assertEquals("Linux PC", result.deviceFamily());
        assertEquals(DeviceType.DESKTOP, result.deviceType());
    }

    @Test
    void testMobileIphoneSafari() {
        String ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Mobile/15E148 Safari/604.1";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Safari", result.browserFamily());
        assertEquals("17", result.browserMajor());
        assertEquals("iOS", result.osFamily());
        assertEquals("17", result.osMajor());
        assertEquals("iPhone", result.deviceFamily());
        assertEquals("Apple", result.deviceBrand());
        assertEquals("iPhone", result.deviceModel());
        assertEquals(DeviceType.MOBILE, result.deviceType());
        assertTrue(result.isMobile());
        assertFalse(result.isDesktop());
    }

    @Test
    void testMobileAndroidChrome() {
        String ua = "Mozilla/5.0 (Linux; Android 13; SM-G998B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Chrome", result.browserFamily());
        assertEquals("120", result.browserMajor());
        assertEquals("Android", result.osFamily());
        assertEquals("13", result.osMajor());
        assertEquals("Android", result.deviceFamily());
        assertEquals(DeviceType.MOBILE, result.deviceType());
        assertTrue(result.isMobile());
    }

    @Test
    void testMobileAndroidFirefox() {
        String ua = "Mozilla/5.0 (Android 13; Mobile; rv:120.0) Gecko/120.0 Firefox/120.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Firefox", result.browserFamily());
        assertEquals("120", result.browserMajor());
        assertEquals("Android", result.osFamily());
        assertEquals(DeviceType.MOBILE, result.deviceType());
    }

    @Test
    void testTabletIpad() {
        String ua = "Mozilla/5.0 (iPad; CPU OS 17_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.2 Safari/605.1.15";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Safari", result.browserFamily());
        assertEquals("iOS", result.osFamily());
        assertEquals("iPad", result.deviceFamily());
        assertEquals("Apple", result.deviceBrand());
        assertEquals("iPad", result.deviceModel());
        assertEquals(DeviceType.TABLET, result.deviceType());
        assertTrue(result.isTablet());
        assertFalse(result.isMobile());
    }

    @Test
    void testBotGooglebot() {
        String ua = "Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals(DeviceType.BOT, result.deviceType());
        assertTrue(result.isBot());
        assertFalse(result.isDesktop());
        assertFalse(result.isMobile());
    }

    @Test
    void testBotTwitterbot() {
        String ua = "Twitterbot/1.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertTrue(result.isBot());
        assertEquals(DeviceType.BOT, result.deviceType());
    }

    @Test
    void testUnknownUserAgent() {
        String ua = "SomeRandomAgent/1.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals("Unknown", result.browserFamily());
        assertEquals("Unknown", result.osFamily());
        assertEquals("Unknown", result.deviceFamily());
        assertEquals(DeviceType.DESKTOP, result.deviceType());
    }

    @Test
    void testNullRequest() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullUserAgent() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest(null)));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testEmptyUserAgent() {
        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest("")));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
    }

    @Test
    void testTooLongUserAgent() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1025; i++) {
            sb.append('a');
        }
        String longUa = sb.toString();

        UaParseException e = assertThrows(UaParseException.class, () -> service.parse(new UaParseRequest(longUa)));
        assertEquals("INPUT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testSummaryGeneration() {
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertNotNull(result.summary());
        assertTrue(result.summary().contains("Chrome"));
        assertTrue(result.summary().contains("120"));
        assertTrue(result.summary().contains("Windows"));
        assertTrue(result.summary().contains("desktop"));
    }

    @Test
    void testInputLengthTracking() {
        String ua = "TestAgent/1.0";
        UaParseResult result = service.parse(new UaParseRequest(ua));

        assertEquals(ua.length(), result.inputLength());
    }
}
