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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.devtools.oauth2cc.*;

class OAuth2CcControllerContractTest {

    private MockTokenEndpointClient mockClient;
    private AtomicLong mockTime;
    private Clock mockClock;
    private OAuth2CcService service;
    private OAuth2CcController controller;

    @BeforeEach
    void setUp() {
        mockTime = new AtomicLong(1000000L);
        mockClock = Clock.fixed(Instant.ofEpochMilli(mockTime.get()), ZoneId.systemDefault());
        mockClient = new MockTokenEndpointClient();
        mockClient.setClock(mockClock);
        service = new OAuth2CcService(mockClient, mockClock, 100);
        controller = new OAuth2CcController(service);

        mockClient.registerClient(new MockTokenEndpointClient.ClientConfig(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                3600,
                "api-token-"
        ));
    }

    @Test
    void testHealthCheck() {
        ResponseEntity<OAuth2CcApiResponse<OAuth2CcController.HealthView>> response = controller.health();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().success());
        assertEquals("UP", response.getBody().data().status());
        assertEquals(0, response.getBody().data().cacheSize());
        assertEquals(IssuerConfigSnapshot.MAX_ISSUER_SCOPE_COMBINATIONS, response.getBody().data().maxCacheSize());
    }

    @Test
    void testTokenRequestNullBody() {
        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(null);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertFalse(response.getBody().success());
        assertNotNull(response.getBody().errorCode());
    }

    @Test
    void testTokenRequestMissingIssuer() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                null,
                "test-client",
                "test-secret",
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("ISSUER_REQUIRED", response.getBody().errorCode());
    }

    @Test
    void testIssuerNotAllowed() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://unauthorized-issuer.com",
                "test-client",
                "test-secret",
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertFalse(response.getBody().success());
        assertEquals("ISSUER_NOT_ALLOWED", response.getBody().errorCode());
    }

    @Test
    void testMissingClientId() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                null,
                "test-secret",
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("CLIENT_ID_REQUIRED", response.getBody().errorCode());
    }

    @Test
    void testMissingClientSecret() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                null,
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("CLIENT_SECRET_REQUIRED", response.getBody().errorCode());
    }

    @Test
    void testInvalidScopeCharacters() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read@admin",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("SCOPE_INVALID", response.getBody().errorCode());
    }

    @Test
    void testClientSecretTooLong() {
        StringBuilder longSecret = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            longSecret.append("x");
        }

        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                longSecret.toString(),
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("CLIENT_SECRET_TOO_LONG", response.getBody().errorCode());
    }

    @Test
    void testResponseStructureValidation() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read write",
                0,
                false,
                3600,
                60
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data().accessToken());
        assertTrue(response.getBody().data().accessToken().startsWith("api-token-"));
        assertEquals("Bearer", response.getBody().data().tokenType());
        assertTrue(response.getBody().data().expiresIn() > 0);
        assertNotNull(response.getBody().data().issuedAt());
        assertNotNull(response.getBody().data().expiresAt());
        assertEquals("read write", response.getBody().data().scope());
        assertNotNull(response.getBody().data().cacheKey());
        assertFalse(response.getBody().data().fromCache());
        assertFalse(response.getBody().data().refreshed());
        assertEquals(0, response.getBody().data().concurrentRequestsMerged());
    }

    @Test
    void testForceRefreshFlag() {
        OAuth2CcApiRequest request1 = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read",
                0,
                false,
                3600,
                60
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response1 =
                controller.getToken(request1);
        String token1 = response1.getBody().data().accessToken();

        OAuth2CcApiRequest request2 = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read",
                0,
                true,
                3600,
                60
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response2 =
                controller.getToken(request2);

        assertEquals(HttpStatus.OK, response2.getStatusCode());
        assertTrue(response2.getBody().success());
        assertFalse(response2.getBody().data().fromCache());
        assertNotEquals(token1, response2.getBody().data().accessToken());
        assertEquals(2, mockClient.getFetchCount());
    }

    @Test
    void testCredVersionParameter() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read",
                1,
                false,
                3600,
                60
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data().accessToken());
    }

    @Test
    void testCustomCacheTtlAndRefreshWindow() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read",
                0,
                false,
                1800,
                30
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data().accessToken());
    }

    @Test
    void testCredentialsRejectedReturns401() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "wrong-secret",
                "read",
                null,
                null,
                null,
                null
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response =
                controller.getToken(request);

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertFalse(response.getBody().success());
        assertEquals("CREDENTIALS_REJECTED", response.getBody().errorCode());
    }

    @Test
    void testCacheHitSecondRequest() {
        OAuth2CcApiRequest request = new OAuth2CcApiRequest(
                "https://auth.example.com",
                "test-client",
                "test-secret",
                "read",
                0,
                false,
                3600,
                60
        );

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response1 =
                controller.getToken(request);
        String token1 = response1.getBody().data().accessToken();

        ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> response2 =
                controller.getToken(request);

        assertTrue(response2.getBody().data().fromCache());
        assertEquals(token1, response2.getBody().data().accessToken());
        assertEquals(1, mockClient.getFetchCount());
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
