package com.devtools.smsratelimit.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.smsratelimit.SmsRateLimitClock;
import com.devtools.smsratelimit.SmsRateLimitException;
import com.devtools.smsratelimit.SmsRateLimitPolicy;
import com.devtools.smsratelimit.SmsRateLimitReasonCodes;
import com.devtools.smsratelimit.SmsRateLimitRequest;
import com.devtools.smsratelimit.SmsRateLimitResult;
import com.devtools.smsratelimit.SmsRateLimitService;

class SmsRateLimitServiceCoreTest {

    static class FixedClock implements SmsRateLimitClock {
        private long currentTimeMillis;

        public FixedClock(long initialTimeMillis) {
            this.currentTimeMillis = initialTimeMillis;
        }

        @Override
        public long millis() {
            return currentTimeMillis;
        }

        public void advance(long millis) {
            this.currentTimeMillis += millis;
        }

        public void rewind(long millis) {
            this.currentTimeMillis -= millis;
        }
    }

    private SmsRateLimitService service;
    private FixedClock clock;

    @BeforeEach
    void setUp() {
        clock = new FixedClock(1_700_000_000_000L);
        SmsRateLimitPolicy testPolicy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            5,
            3,
            60,
            10,
            5,
            60,
            100,
            20,
            1000,
            5000,
            false,
            1000
        );
        service = new SmsRateLimitService(testPolicy, clock);
    }

    @Test
    void testAllowedWithinLimits() {
        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15551234567",
            "device-fp-001",
            "tenant-001",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitResult result = service.evaluate(request);

        assertTrue(result.allowed());
        assertEquals(SmsRateLimitReasonCodes.ALLOWED, result.reasonCode());
        assertEquals(0, result.hitDimensions().size());
        assertNotNull(result.auditTraceId());
        assertEquals("1.0.0", result.ruleVersion());
    }

    @Test
    void testPhoneWindowLimitExceeded() {
        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15552345678",
            "device-fp-002",
            "tenant-002",
            "REGISTER",
            null,
            false
        );

        for (int i = 0; i < 5; i++) {
            SmsRateLimitResult r = service.evaluate(request);
            assertTrue(r.allowed(), "Request " + i + " should be allowed");
        }

        SmsRateLimitResult result = service.evaluate(request);
        assertFalse(result.allowed());
        assertEquals(SmsRateLimitReasonCodes.PHONE_LIMIT_EXCEEDED, result.reasonCode());
        assertTrue(result.hitDimensions().contains("phone_window"));
        assertNotNull(result.windowSnapshotHash());
        assertTrue(result.coolDownRemainingSeconds() > 0);
    }

    @Test
    void testPhoneBurstLimitExceeded() {
        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15553456789",
            "device-fp-003",
            "tenant-003",
            "FORGOT_PASSWORD",
            null,
            false
        );

        for (int i = 0; i < 3; i++) {
            SmsRateLimitResult r = service.evaluate(request);
            assertTrue(r.allowed(), "Burst request " + i + " should be allowed");
        }

        SmsRateLimitResult result = service.evaluate(request);
        assertFalse(result.allowed());
        assertEquals(SmsRateLimitReasonCodes.PHONE_BURST_EXCEEDED, result.reasonCode());
        assertTrue(result.hitDimensions().contains("phone_burst"));
    }

    @Test
    void testInvalidPhoneSegmentRejected() {
        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "12345678901",
            "device-fp-004",
            "tenant-004",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitException exception = assertThrows(
            SmsRateLimitException.class,
            () -> service.evaluate(request)
        );

        assertEquals("BLACKLISTED_PHONE", exception.getErrorCode());
        assertEquals(SmsRateLimitReasonCodes.INVALID_PHONE_SEGMENT, exception.getReasonCode());
        assertNotNull(exception.getErrorDetail());
    }

    @Test
    void testWindowSlidingOverTime() {
        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15554567890",
            "device-fp-005",
            "tenant-005",
            "LOGIN",
            null,
            false
        );

        for (int i = 0; i < 5; i++) {
            service.evaluate(request);
        }

        SmsRateLimitResult before = service.evaluate(request);
        assertFalse(before.allowed());

        clock.advance(61000L);

        SmsRateLimitResult after = service.evaluate(request);
        assertTrue(after.allowed());
        assertEquals(SmsRateLimitReasonCodes.ALLOWED, after.reasonCode());
    }

    @Test
    void testMultiDimensionHit() {
        SmsRateLimitRequest phoneOnly = new SmsRateLimitRequest(
            "+15555678901",
            "unique-device-1",
            "tenant-006",
            "LOGIN",
            null,
            false
        );

        for (int i = 0; i < 5; i++) {
            service.evaluate(phoneOnly);
        }

        SmsRateLimitRequest sharedDevice = new SmsRateLimitRequest(
            "+15556789012",
            "shared-device",
            "tenant-006",
            "LOGIN",
            null,
            false
        );

        for (int i = 0; i < 10; i++) {
            service.evaluate(sharedDevice);
        }

        SmsRateLimitRequest combinedRequest = new SmsRateLimitRequest(
            "+15555678901",
            "shared-device",
            "tenant-006",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitResult result = service.evaluate(combinedRequest);
        assertFalse(result.allowed());
        assertEquals(SmsRateLimitReasonCodes.MULTI_DIMENSION_HIT, result.reasonCode());
        assertTrue(result.hitDimensions().size() >= 2);
    }
}
