package com.devtools.cookieparse.test;

import com.devtools.cookieparse.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

public class CookieHeaderParserTest {
    private final CookiePolicyConfig config = new CookiePolicyConfig(
        "2.0.0", 50, 256, 100, Set.of(), Set.of(), true, true, SameSiteValue.LAX, true
    );

    @Test
    public void testParseSingleCookieBasic() {
        CookieHeaderParser parser = new CookieHeaderParser(config);
        List<String> headers = List.of("sessionId=abc123; Secure; HttpOnly; SameSite=Strict");
        List<ParsedCookie> cookies = parser.parseSetCookieHeaders(headers, 0);
        assertEquals(1, cookies.size());
        ParsedCookie cookie = cookies.get(0);
        assertEquals("sessionId", cookie.name());
        assertEquals("abc123", cookie.value());
        assertTrue(cookie.secure());
        assertTrue(cookie.httpOnly());
        assertEquals(SameSiteValue.STRICT, cookie.sameSite());
    }

    @Test
    public void testParseMultipleCookiesInSingleHeader() {
        CookieHeaderParser parser = new CookieHeaderParser(config);
        List<String> headers = List.of("a=1; Secure, b=2; HttpOnly");
        List<ParsedCookie> cookies = parser.parseSetCookieHeaders(headers, 0);
        assertEquals(2, cookies.size());
        assertEquals("a", cookies.get(0).name());
        assertEquals("b", cookies.get(1).name());
        assertTrue(cookies.get(0).secure());
        assertTrue(cookies.get(1).httpOnly());
    }

    @Test
    public void testSameSiteNotSpecified() {
        CookieHeaderParser parser = new CookieHeaderParser(config);
        List<String> headers = List.of("session=xyz; Secure; HttpOnly");
        List<ParsedCookie> cookies = parser.parseSetCookieHeaders(headers, 0);
        assertEquals(SameSiteValue.NOT_SPECIFIED, cookies.get(0).sameSite());
    }

    @Test
    public void testUnmodeledAttributes() {
        CookieHeaderParser parser = new CookieHeaderParser(config);
        List<String> headers = List.of("test=val; SameSite=Lax; UnknownAttr=foo; AnotherFlag");
        List<ParsedCookie> cookies = parser.parseSetCookieHeaders(headers, 0);
        assertEquals(2, cookies.get(0).unmodeledAttributes().size());
        assertEquals("unknownattr", cookies.get(0).unmodeledAttributes().get(0).name());
        assertEquals("foo", cookies.get(0).unmodeledAttributes().get(0).value());
    }

    @Test
    public void testInvalidSyntaxThrows() {
        CookieHeaderParser parser = new CookieHeaderParser(config);
        List<String> headers = List.of("no-equals-sign-here");
        assertThrows(CookieParseException.class, () -> parser.parseSetCookieHeaders(headers, 0));
    }

    @Test
    public void testCookieCountLimitThrows() {
        CookiePolicyConfig smallConfig = new CookiePolicyConfig(
            "2.0.0", 1, 256, 100, Set.of(), Set.of(), true, true, SameSiteValue.LAX, true
        );
        CookieHeaderParser parser = new CookieHeaderParser(smallConfig);
        List<String> headers = List.of("a=1, b=2");
        assertThrows(CookieParseException.class, () -> parser.parseSetCookieHeaders(headers, 0));
    }
}
