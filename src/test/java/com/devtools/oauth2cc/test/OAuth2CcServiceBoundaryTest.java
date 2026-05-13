package com.devtools.oauth2cc.test;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.oauth2cc.*;

class OAuth2CcServiceBoundaryTest {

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
    }

    @Test
    void testIssuerNotInWhitelistThrowsError() {
        TokenRequest request = TokenRequest.create(
                "https://malicious-auth.com",
                "test-client",
                "test-secret",
                "read"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("ISSUER_NOT_ALLOWED", e.getErrorCode());
        assertEquals(403, e.getHttpStatus());
        assertEquals(0, mockClient.getFetchCount());
    }

    @Test
    void testIssuerTooLongThrowsError() {
        StringBuilder longIssuer = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            longIssuer.append("x");
        }

        TokenRequest request = TokenRequest.create(
                "https://" + longIssuer.toString(),
                "test-client",
                "test-secret",
                "read"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("ISSUER_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testCredentialsRejectedByAuthServer() {
        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "valid-client",
                "valid-secret",
                3600,
                "token-"
        ));

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "valid-client",
                "wrong-secret",
                "read"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("CREDENTIALS_REJECTED", e.getErrorCode());
        assertEquals(401, e.getHttpStatus());
        assertEquals(1, mockClient.getFetchCount());

        assertTrue(service.getCacheStates().containsValue(TokenLifecycleState.ERROR));
    }

    @Test
    void testTokenEndpointTimeout() {
        mockClient.setForcedErrorCode("TOKEN_ENDPOINT_TIMEOUT");

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("TOKEN_ENDPOINT_TIMEOUT", e.getErrorCode());
    }

    @Test
    void testNullRequestThrows() {
        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullIssuerThrows() {
        TokenRequest request = new TokenRequest(
                null,
                "test-client",
                "test-secret",
                "read",
                0,
                false,
                3600,
                60
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("ISSUER_REQUIRED", e.getErrorCode());
    }

    @Test
    void testNullClientIdThrows() {
        TokenRequest request = new TokenRequest(
                "https://auth.example.com",
                null,
                "test-secret",
                "read",
                0,
                false,
                3600,
                60
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("CLIENT_ID_REQUIRED", e.getErrorCode());
    }

    @Test
    void testNullClientSecretThrows() {
        TokenRequest request = new TokenRequest(
                "https://auth.example.com",
                "test-client",
                null,
                "read",
                0,
                false,
                3600,
                60
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("CLIENT_SECRET_REQUIRED", e.getErrorCode());
    }

    @Test
    void testInvalidScopeCharactersThrows() {
        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read@admin write"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("SCOPE_INVALID", e.getErrorCode());
    }

    @Test
    void testClientSecretTooLongThrows() {
        StringBuilder longSecret = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            longSecret.append("x");
        }

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                longSecret.toString(),
                "read"
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("CLIENT_SECRET_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testScopeTooLongThrows() {
        StringBuilder longScope = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            longScope.append("scope").append(i).append(" ");
        }

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                longScope.toString()
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("SCOPE_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testTooManyScopesThrows() {
        StringBuilder manyScopes = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            manyScopes.append("scope").append(i).append(" ");
        }

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                manyScopes.toString().trim()
        );

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () -> service.getToken(request));
        assertEquals("SCOPE_COUNT_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testCacheCapacityExceededThrows() {
        OAuth2CcService smallService = new OAuth2CcService(mockClient, mockClock, 2);

        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "client1",
                "secret1",
                3600,
                "t1-"
        ));
        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "client2",
                "secret2",
                3600,
                "t2-"
        ));
        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "client3",
                "secret3",
                3600,
                "t3-"
        ));

        smallService.getToken(TokenRequest.create(
                "https://auth.example.com", "client1", "secret1", "read"));
        smallService.getToken(TokenRequest.create(
                "https://auth.example.com", "client2", "secret2", "read"));

        OAuth2CcException e = assertThrows(OAuth2CcException.class, () ->
                smallService.getToken(TokenRequest.create(
                        "https://auth.example.com", "client3", "secret3", "read"))
        );
        assertEquals("CACHE_CAPACITY_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testValidScopeCharactersAllowed() {
        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                3600,
                "t-"
        ));

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "my.scope:read-write another_scope_v1"
        );

        TokenResult result = service.getToken(request);
        assertTrue(result.success());
    }

    @Test
    void testEmptyScopeAllowed() {
        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                3600,
                "t-"
        ));

        TokenRequest request = TokenRequest.create(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                ""
        );

        TokenResult result = service.getToken(request);
        assertTrue(result.success());
    }

    @Test
    void testAllowedIssuersFromSnapshot() {
        assertTrue(IssuerConfigSnapshot.isIssuerAllowed("https://auth.example.com"));
        assertTrue(IssuerConfigSnapshot.isIssuerAllowed("https://localhost/oauth2"));
        assertFalse(IssuerConfigSnapshot.isIssuerAllowed("https://evil.com"));
        assertFalse(IssuerConfigSnapshot.isIssuerAllowed(null));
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
