package com.devtools.shortlink.test;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.shortlink.ShortLinkConfig;
import com.devtools.shortlink.ShortLinkEntry;
import com.devtools.shortlink.ShortLinkException;
import com.devtools.shortlink.ShortLinkRequest;
import com.devtools.shortlink.ShortLinkResult;
import com.devtools.shortlink.ShortLinkService;
import com.devtools.shortlink.UrlSecurityValidator;
import com.devtools.shortlink.store.InMemoryShortLinkStore;
import com.devtools.shortlink.store.ShortLinkStore;

class ShortLinkServiceCoreTest {

    private InMemoryShortLinkStore store;
    private UrlSecurityValidator urlValidator;
    private Clock clock;
    private ShortLinkService service;

    @BeforeEach
    void setUp() {
        store = new InMemoryShortLinkStore();
        urlValidator = new UrlSecurityValidator();
        clock = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        service = new ShortLinkService(store, urlValidator, clock, 8, 10000);
    }

    @Test
    void testCreate_Success_Basic() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                null, null, null, null, null, null, null
        );

        ShortLinkResult result = service.create(request);

        assertNotNull(result);
        assertNotNull(result.slug());
        assertTrue(result.slug().length() >= ShortLinkConfig.MIN_SLUG_LENGTH);
        assertTrue(result.slug().length() <= ShortLinkConfig.MAX_SLUG_LENGTH);
        assertEquals("https://example.com/page", result.targetUrl());
        assertEquals("tenant-1", result.tenantId());
        assertNotNull(result.fingerprint());
        assertEquals(ShortLinkConfig.POLICY_VERSION, result.policyVersion());
    }

    @Test
    void testCreate_Success_WithCustomSlug() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                "mylink123", null, null, null, null, null, null
        );

        ShortLinkResult result = service.create(request);

        assertEquals("mylink123", result.slug());
    }

    @Test
    void testCreate_Error_ReservedWord_CustomSlug() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                "admin", null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals(ShortLinkService.getErrorCodeReservedWord(), ex.getErrorCode());
    }

    @Test
    void testCreate_Error_BrandConflict_CustomSlug() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                "google", null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals("BRAND_CONFLICT", ex.getErrorCode());
    }

    @Test
    void testCreate_Error_CustomSlugExists() {
        store.tryCreate(new ShortLinkEntry(
                "existing", "https://other.com", "tenant-2",
                clock.instant(), Instant.ofEpochMilli(Long.MAX_VALUE),
                "fingerprint", false, false
        ));

        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                "existing", null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals("CUSTOM_SLUG_EXISTS", ex.getErrorCode());
    }

    @Test
    void testCreate_Success_IdempotentReSubmit() {
        ShortLinkRequest request1 = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                null, null, null, "idem-key-001", null, null, null
        );

        ShortLinkResult result1 = service.create(request1);
        ShortLinkResult result2 = service.create(request1);

        assertEquals(result1.slug(), result2.slug());
        assertEquals(result1.targetUrl(), result2.targetUrl());
    }

    @Test
    void testCreate_Error_FileProtocol() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "file:///etc/passwd",
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals(ShortLinkService.getErrorCodeFileProtocol(), ex.getErrorCode());
    }

    @Test
    void testCreate_Error_PrivateNetwork_Localhost() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "http://localhost:8080/admin",
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals(ShortLinkService.getErrorCodePrivateNetwork(), ex.getErrorCode());
    }

    @Test
    void testCreate_Error_PrivateNetwork_192168() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "http://192.168.1.1/admin",
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals(ShortLinkService.getErrorCodePrivateNetwork(), ex.getErrorCode());
    }

    @Test
    void testCreate_Error_InvalidUrl() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "http://example.com/path with spaces",
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals(ShortLinkService.getErrorCodeInvalidUrl(), ex.getErrorCode());
    }

    @Test
    void testCreate_Error_UrlTooLong() {
        StringBuilder sb = new StringBuilder("https://example.com/");
        while (sb.length() < 3000) {
            sb.append("a");
        }

        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                sb.toString(),
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class, () -> service.create(request));
        assertEquals("URL_TOO_LONG", ex.getErrorCode());
    }

    @Test
    void testResolve_Success() {
        ShortLinkRequest createRequest = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/target",
                null, null, null, null, null, null, null
        );
        ShortLinkResult created = service.create(createRequest);

        ShortLinkEntry resolved = service.resolve(created.slug());

        assertEquals(created.slug(), resolved.slug());
        assertEquals("https://example.com/target", resolved.targetUrl());
    }

    @Test
    void testResolve_Error_NotFound() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> service.resolve("nonexistent123"));
        assertEquals(ShortLinkService.getErrorCodeSlugNotFound(), ex.getErrorCode());
    }

    @Test
    void testResolve_Success_OneTimeToken_FirstAccess() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/once",
                null, null, null, null, null, null, true
        );
        ShortLinkResult created = service.create(request);

        ShortLinkEntry resolved = service.resolve(created.slug());

        assertEquals("https://example.com/once", resolved.targetUrl());
        assertTrue(resolved.oneTimeToken());
    }

    @Test
    void testResolve_Error_OneTimeToken_SecondAccess() {
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/once",
                null, null, null, null, null, null, true
        );
        ShortLinkResult created = service.create(request);

        service.resolve(created.slug());

        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> service.resolve(created.slug()));
        assertEquals("ONE_TIME_CONSUMED", ex.getErrorCode());
    }

    @Test
    void testCreate_Error_QuotaExhausted() {
        ShortLinkService limitedService = new ShortLinkService(
                store, urlValidator, clock, 8, 2
        );

        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-quota",
                "https://example.com/1",
                null, null, null, null, null, null, null
        );

        limitedService.create(request);
        limitedService.create(new ShortLinkRequest(
                "tenant-quota",
                "https://example.com/2",
                null, null, null, null, null, null, null
        ));

        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> limitedService.create(new ShortLinkRequest(
                        "tenant-quota",
                        "https://example.com/3",
                        null, null, null, null, null, null, null
                )));
        assertEquals(ShortLinkService.getErrorCodeQuotaExhausted(), ex.getErrorCode());
    }

    @Test
    void testCreate_Success_AllowListIntersection() {
        UrlSecurityValidator validatorWithAllowList = new UrlSecurityValidator(
                Set.of("example.com", ".trusted.org")
        );
        ShortLinkService serviceWithAllowList = new ShortLinkService(
                store, validatorWithAllowList, clock, 8, 10000
        );

        ShortLinkRequest request1 = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                null, null, null, null, null, null, null
        );
        ShortLinkResult result1 = serviceWithAllowList.create(request1);
        assertNotNull(result1);

        ShortLinkRequest request2 = new ShortLinkRequest(
                "tenant-1",
                "https://sub.trusted.org/api",
                null, null, null, null, null, null, null
        );
        ShortLinkResult result2 = serviceWithAllowList.create(request2);
        assertNotNull(result2);
    }

    @Test
    void testCreate_Error_NotInAllowList() {
        UrlSecurityValidator validatorWithAllowList = new UrlSecurityValidator(
                Set.of("example.com")
        );
        ShortLinkService serviceWithAllowList = new ShortLinkService(
                store, validatorWithAllowList, clock, 8, 10000
        );

        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://malicious.com/exploit",
                null, null, null, null, null, null, null
        );

        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> serviceWithAllowList.create(request));
        assertEquals("NOT_IN_ALLOWLIST", ex.getErrorCode());
    }
}
