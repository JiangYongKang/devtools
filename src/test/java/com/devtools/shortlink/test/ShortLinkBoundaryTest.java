package com.devtools.shortlink.test;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.shortlink.ShortLinkConfig;
import com.devtools.shortlink.ShortLinkException;
import com.devtools.shortlink.ShortLinkRequest;
import com.devtools.shortlink.ShortLinkResult;
import com.devtools.shortlink.ShortLinkService;
import com.devtools.shortlink.SlugGenerator;
import com.devtools.shortlink.UrlSecurityValidator;
import com.devtools.shortlink.store.InMemoryShortLinkStore;

class ShortLinkBoundaryTest {

    private InMemoryShortLinkStore store;
    private UrlSecurityValidator urlValidator;
    private Clock clock;

    @BeforeEach
    void setUp() {
        store = new InMemoryShortLinkStore();
        urlValidator = new UrlSecurityValidator();
        clock = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
    }

    @Test
    void testSlugGenerator_InvalidAlphabet_TooShort() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> new SlugGenerator("a", 6));
        assertEquals("INVALID_ALPHABET", ex.getErrorCode());
    }

    @Test
    void testSlugGenerator_InvalidLength_Negative() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> new SlugGenerator(ShortLinkConfig.ALPHABET_BASE62, 0));
        assertEquals("INVALID_LENGTH", ex.getErrorCode());
    }

    @Test
    void testSlugGenerator_InvalidLength_ExceedsMax() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> new SlugGenerator(ShortLinkConfig.ALPHABET_BASE62, 100));
        assertEquals("INVALID_LENGTH", ex.getErrorCode());
    }

    @Test
    void testSlugGenerator_GenerateRandom() {
        SlugGenerator generator = new SlugGenerator(ShortLinkConfig.ALPHABET_BASE62, 6);
        String slug1 = generator.generateRandom();
        String slug2 = generator.generateRandom();

        assertNotNull(slug1);
        assertEquals(6, slug1.length());
        assertNotEquals(slug1, slug2);
    }

    @Test
    void testUrlValidator_InvalidUrl_Empty() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate(""));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_InvalidUrl_Null() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate(null));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_SchemeNotAllowed_Ftp() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("ftp://example.com/file"));
        assertEquals("SCHEME_NOT_ALLOWED", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_SchemeNotAllowed_Missing() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("example.com/path"));
        assertEquals("SCHEME_NOT_ALLOWED", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_PrivateNetwork_127_0_0_1() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("http://127.0.0.1:3000/api"));
        assertEquals("PRIVATE_NETWORK", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_PrivateNetwork_10_0_0_1() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("http://10.0.0.1/admin"));
        assertEquals("PRIVATE_NETWORK", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_PrivateNetwork_172_16() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("http://172.16.0.1/internal"));
        assertEquals("PRIVATE_NETWORK", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_PrivateNetwork_HostnameLocal() {
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> urlValidator.validate("http://server.local/api"));
        assertEquals("PRIVATE_NETWORK", ex.getErrorCode());
    }

    @Test
    void testUrlValidator_Valid_Https() {
        assertDoesNotThrow(() -> urlValidator.validate("https://example.com/path?query=1#fragment"));
    }

    @Test
    void testService_Error_NullRequest() {
        ShortLinkService service = new ShortLinkService(store, urlValidator, clock, 8, 10000);
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> service.create(null));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testService_Error_NullTargetUrl() {
        ShortLinkService service = new ShortLinkService(store, urlValidator, clock, 8, 10000);
        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1", null, null, null, null, null, null, null, null
        );
        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> service.create(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testConcurrent_Create_ThreadSafety() throws InterruptedException {
        int threadCount = 10;
        int createsPerThread = 100;
        CountDownLatch latch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        ShortLinkService service = new ShortLinkService(store, urlValidator, clock, 16, 100000);
        try (ExecutorService executor = Executors.newFixedThreadPool(threadCount)) {
            for (int t = 0; t < threadCount; t++) {
                executor.submit(() -> {
                    try {
                        for (int i = 0; i < createsPerThread; i++) {
                            try {
                                ShortLinkRequest request = new ShortLinkRequest(
                                        "concurrent-tenant",
                                        "https://example.com/" + Thread.currentThread().getId() + "-" + i,
                                        null, null, null, null, null, null, null
                                );
                                ShortLinkResult result = service.create(request);
                                if (result != null && result.slug() != null) {
                                    successCount.incrementAndGet();
                                }
                            } catch (ShortLinkException e) {
                                failCount.incrementAndGet();
                            }
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            latch.await();
        }

        assertEquals(threadCount * createsPerThread, successCount.get() + failCount.get());
        assertEquals(0, failCount.get());
    }

    @Test
    void testResolve_ExpiredSlug() {
        ShortLinkService service = new ShortLinkService(store, urlValidator, clock, 8, 10000);

        ShortLinkRequest request = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/expires",
                null, null, null, null, 60L, null, null
        );
        ShortLinkResult created = service.create(request);

        Clock futureClock = Clock.fixed(
                Instant.parse("2024-01-15T10:02:00Z"), ZoneId.of("UTC"));
        ShortLinkService futureService = new ShortLinkService(
                store, urlValidator, futureClock, 8, 10000);

        ShortLinkException ex = assertThrows(ShortLinkException.class,
                () -> futureService.resolve(created.slug()));
        assertEquals("SLUG_EXPIRED", ex.getErrorCode());
    }

    @Test
    void testCreate_WithFingerprintSalt() {
        ShortLinkService service = new ShortLinkService(store, urlValidator, clock, 8, 10000);

        ShortLinkRequest request1 = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                null, null, null, null, null, "salt-a", null
        );
        ShortLinkRequest request2 = new ShortLinkRequest(
                "tenant-1",
                "https://example.com/page",
                null, null, null, null, null, "salt-b", null
        );

        ShortLinkResult result1 = service.create(request1);
        ShortLinkResult result2 = service.create(request2);

        assertNotEquals(result1.fingerprint(), result2.fingerprint());
    }
}
