package com.devtools.oauth2cc.test;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.oauth2cc.*;

class OAuth2CcServiceCoreTest {

    private MockTokenEndpointClient mockClient;
    private AtomicLong mockTime;
    private Clock mockClock;
    private OAuth2CcService service;

    @BeforeEach
    void setUp() {
        mockTime = new AtomicLong(1000000L);
        mockClock = Clock.fixed(Instant.ofEpochMilli(mockTime.get()), ZoneId.systemDefault());
        mockClient = new MockTokenEndpointClient();
        mockClient.setClock(mockClock);
        service = new OAuth2CcService(mockClient, mockClock, 100);

        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                3600,
                "valid-token-"
        ));
    }

    @Test
    void testFirstTimeTokenFetch() {
        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        TokenResult result = service.getToken(request);

        assertTrue(result.success());
        assertNotNull(result.accessToken());
        assertTrue(result.accessToken().startsWith("valid-token-"));
        assertEquals("Bearer", result.tokenType());
        assertEquals(3600, result.expiresIn());
        assertFalse(result.fromCache());
        assertFalse(result.refreshed());
        assertEquals(0, result.concurrentRequestsMerged());
        assertNotNull(result.cacheKey());
        assertEquals(1, mockClient.getFetchCount());
    }

    @Test
    void testCacheHitSecondRequest() {
        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        TokenResult r1 = service.getToken(request);
        String token1 = r1.accessToken();

        TokenResult r2 = service.getToken(request);
        String token2 = r2.accessToken();

        assertTrue(r2.fromCache());
        assertEquals(token1, token2);
        assertEquals(1, mockClient.getFetchCount());
    }

    @Test
    void testForceRefreshBypassesCache() {
        TokenRequest normal = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        TokenResult r1 = service.getToken(normal);
        String token1 = r1.accessToken();

        TokenRequest force = TokenRequest.createForceRefresh(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        TokenResult r2 = service.getToken(force);

        assertFalse(r2.fromCache());
        assertNotEquals(token1, r2.accessToken());
        assertEquals(2, mockClient.getFetchCount());
    }

    @Test
    void testProactiveRefreshBeforeExpiry() {
        TokenRequest request = new TokenRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write",
                0,
                false,
                3600,
                3500
        );

        TokenResult r1 = service.getToken(request);
        String token1 = r1.accessToken();

        mockTime.set(1000000L + 3550L * 1000);
        Clock lateClock = Clock.fixed(Instant.ofEpochMilli(mockTime.get()), ZoneId.systemDefault());
        mockClient.setClock(lateClock);
        OAuth2CcService svc2 = new OAuth2CcService(mockClient, lateClock, 100);

        TokenResult r2 = svc2.getToken(request);

        assertTrue(r2.success());
        assertEquals(2, mockClient.getFetchCount());
    }

    @Test
    void testConcurrentRequestsMergeToOneFetch() throws Exception {
        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        mockClient.setArtificialDelayMs(200);

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        List<CompletableFuture<TokenResult>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return service.getToken(request);
                } catch (Exception e) {
                    return null;
                }
            }, executor));
        }

        List<TokenResult> results = new ArrayList<>();
        for (CompletableFuture<TokenResult> future : futures) {
            TokenResult r = future.get(10, TimeUnit.SECONDS);
            if (r != null) {
                results.add(r);
            }
        }

        executor.shutdown();

        assertEquals(threadCount, results.size());
        assertTrue(results.stream().allMatch(r -> r != null && r.success()));

        String firstToken = results.get(0).accessToken();
        assertTrue(results.stream().allMatch(r -> r.accessToken().equals(firstToken)));

        assertEquals(1, mockClient.getFetchCount());
    }

    @Test
    void testDifferentScopesHaveDifferentCacheKeys() {
        TokenRequest r1 = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read"
        );

        TokenRequest r2 = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "write"
        );

        service.getToken(r1);
        service.getToken(r2);

        assertEquals(2, service.getCacheSize());
        assertEquals(2, mockClient.getFetchCount());
    }

    @Test
    void testScopeNormalizationSameCacheKey() {
        TokenRequest r1 = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write"
        );

        TokenRequest r2 = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "write read"
        );

        TokenResult result1 = service.getToken(r1);
        TokenResult result2 = service.getToken(r2);

        assertEquals(result1.cacheKey(), result2.cacheKey());
        assertEquals(1, mockClient.getFetchCount());
    }

    @Test
    void testCredVersionChangeInvalidatesCache() {
        TokenRequest v0 = new TokenRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write",
                0,
                false,
                3600,
                60
        );

        TokenRequest v1 = new TokenRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read write",
                1,
                false,
                3600,
                60
        );

        TokenResult r0 = service.getToken(v0);
        TokenResult r1 = service.getToken(v1);

        assertEquals(2, mockClient.getFetchCount());
        assertNotEquals(r0.cacheKey(), r1.cacheKey());
    }

    @Test
    void testCacheStateTracking() {
        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read"
        );

        assertTrue(service.getCacheStates().isEmpty());

        service.getToken(request);

        var states = service.getCacheStates();
        assertFalse(states.isEmpty());
        assertTrue(states.containsValue(TokenLifecycleState.CACHED));
    }

    @Test
    void testClearCache() {
        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret-123",
                "read"
        );

        service.getToken(request);
        assertEquals(1, service.getCacheSize());

        service.clearCache();
        assertEquals(0, service.getCacheSize());

        service.getToken(request);
        assertEquals(2, mockClient.getFetchCount());
    }

    static class MockTokenEndpointClient implements TokenEndpointClient {

        private final Map<String, ClientConfig> clientConfigs = new ConcurrentHashMap<>();
        private final AtomicInteger fetchCounter = new AtomicInteger(0);
        private final AtomicLong artificialDelayMs = new AtomicLong(0);
        private volatile boolean failAllRequests = false;
        private volatile String forcedErrorCode = null;
        private volatile Clock clock = Clock.systemUTC();

        public record ClientConfig(
                String issuer,
                String clientId,
                String clientSecret,
                int expiresIn,
                String tokenPrefix
        ) {}

        public void registerClient(ClientConfig config) {
            String key = config.issuer() + "|" + config.clientId();
            clientConfigs.put(key, config);
        }

        public void setArtificialDelayMs(long delayMs) {
            this.artificialDelayMs.set(delayMs);
        }

        public void setFailAllRequests(boolean fail) {
            this.failAllRequests = fail;
        }

        public void setForcedErrorCode(String errorCode) {
            this.forcedErrorCode = errorCode;
        }

        public void setClock(Clock clock) {
            this.clock = clock;
        }

        public int getFetchCount() {
            return fetchCounter.get();
        }

        public void resetFetchCount() {
            fetchCounter.set(0);
        }

        @Override
        public TokenEndpointResponse fetchToken(String issuer, String clientId, String clientSecret, String scope)
                throws OAuth2CcException {
            fetchCounter.incrementAndGet();

            long delay = artificialDelayMs.get();
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new OAuth2CcException("FETCH_INTERRUPTED", "Token fetch interrupted during delay");
                }
            }

            if (failAllRequests) {
                throw new OAuth2CcException("TOKEN_ENDPOINT_ERROR", "All requests configured to fail");
            }

            if (forcedErrorCode != null) {
                if ("CREDENTIALS_REJECTED".equals(forcedErrorCode)) {
                    throw new OAuth2CcException("CREDENTIALS_REJECTED",
                            "Authorization server rejected credentials", 401);
                } else if ("TOKEN_ENDPOINT_TIMEOUT".equals(forcedErrorCode)) {
                    throw new OAuth2CcException("TOKEN_ENDPOINT_TIMEOUT",
                            "Token endpoint request timed out");
                }
                throw new OAuth2CcException(forcedErrorCode, "Forced error for testing");
            }

            String key = issuer + "|" + clientId;
            ClientConfig config = clientConfigs.get(key);

            if (config == null) {
                throw new OAuth2CcException("CREDENTIALS_REJECTED",
                        "Unknown client for issuer " + issuer, 401);
            }

            if (!config.clientSecret().equals(clientSecret)) {
                throw new OAuth2CcException("CREDENTIALS_REJECTED",
                        "Invalid client secret", 401);
            }

            Instant now = clock.instant();
            String token = (config.tokenPrefix() != null ? config.tokenPrefix() : "mock-token-")
                    + now.toEpochMilli() + "-" + fetchCounter.get();

            return new TokenEndpointResponse(
                    token,
                    "Bearer",
                    config.expiresIn(),
                    scope
            );
        }
    }
}
