package com.devtools.smsratelimit.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.smsratelimit.SmsRateLimitClock;
import com.devtools.smsratelimit.SmsRateLimitException;
import com.devtools.smsratelimit.SmsRateLimitPolicy;
import com.devtools.smsratelimit.SmsRateLimitReasonCodes;
import com.devtools.smsratelimit.SmsRateLimitRequest;
import com.devtools.smsratelimit.SmsRateLimitResult;
import com.devtools.smsratelimit.SmsRateLimitService;

class SmsRateLimitBoundaryTest {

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

    private FixedClock clock;

    @BeforeEach
    void setUp() {
        clock = new FixedClock(1_700_000_000_000L);
    }

    @Test
    void testShadowModeAllowsBlockedRequests() {
        SmsRateLimitPolicy shadowPolicy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            2,
            2,
            60,
            10,
            5,
            60,
            100,
            20,
            1000,
            5000,
            true,
            1000
        );

        SmsRateLimitService shadowService = new SmsRateLimitService(shadowPolicy, clock);

        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15557890123",
            "shadow-device",
            "shadow-tenant",
            "LOGIN",
            null,
            false
        );

        for (int i = 0; i < 3; i++) {
            SmsRateLimitResult result = shadowService.evaluate(request);
            assertTrue(result.allowed(), "Shadow mode should allow even when limit exceeded");
        }

        SmsRateLimitResult finalResult = shadowService.evaluate(request);
        assertTrue(finalResult.allowed());
        assertTrue(finalResult.shadowMode());
        assertEquals(SmsRateLimitReasonCodes.SHADOW_MODE_PASSTHROUGH, finalResult.reasonCode());
        assertFalse(finalResult.hitDimensions().isEmpty());
    }

    @Test
    void testSupplierRetryableErrorNotCounted() {
        SmsRateLimitPolicy policy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            3,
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

        SmsRateLimitService service = new SmsRateLimitService(policy, clock);

        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15558901234",
            "supplier-device",
            "supplier-tenant",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitResult first = service.evaluate(request);
        assertTrue(first.allowed());

        SmsRateLimitRequest supplierErrorRequest = new SmsRateLimitRequest(
            "+15558901234",
            "supplier-device",
            "supplier-tenant",
            "LOGIN",
            "QUOTA_EXCEEDED_TEMPORARY",
            true
        );

        SmsRateLimitResult supplierResult = service.evaluate(supplierErrorRequest);
        assertFalse(supplierResult.allowed());
        assertEquals(SmsRateLimitReasonCodes.SUPPLIER_RETRYABLE, supplierResult.reasonCode());
        assertEquals(60L, supplierResult.coolDownRemainingSeconds());
    }

    @Test
    void testSupplierNonRetryableErrorNotCounted() {
        SmsRateLimitPolicy policy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            3,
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

        SmsRateLimitService service = new SmsRateLimitService(policy, clock);

        SmsRateLimitRequest supplierErrorRequest = new SmsRateLimitRequest(
            "+15559012345",
            "nonretry-device",
            "nonretry-tenant",
            "LOGIN",
            "INVALID_TEMPLATE",
            false
        );

        SmsRateLimitResult result = service.evaluate(supplierErrorRequest);
        assertFalse(result.allowed());
        assertEquals(SmsRateLimitReasonCodes.SUPPLIER_NON_RETRYABLE, result.reasonCode());
        assertEquals(0L, result.coolDownRemainingSeconds());
    }

    @Test
    void testInvalidPhoneFormatRejected() {
        SmsRateLimitService service = new SmsRateLimitService(
            SmsRateLimitPolicy.defaultPolicy(),
            clock
        );

        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "invalid-phone",
            "device-fp",
            "tenant",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitException exception = assertThrows(
            SmsRateLimitException.class,
            () -> service.evaluate(request)
        );

        assertEquals("INVALID_PHONE_FORMAT", exception.getErrorCode());
        assertEquals(SmsRateLimitReasonCodes.INVALID_PHONE_SEGMENT, exception.getReasonCode());
    }

    @Test
    void testClockSkewWithinBounds() {
        SmsRateLimitPolicy policy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            3,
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

        SmsRateLimitService service = new SmsRateLimitService(policy, clock);

        SmsRateLimitRequest request = new SmsRateLimitRequest(
            "+15550123456",
            "clockskew-device",
            "clockskew-tenant",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitResult first = service.evaluate(request);
        assertTrue(first.allowed());

        clock.rewind(3000L);

        SmsRateLimitResult afterSkew = service.evaluate(request);
        assertTrue(afterSkew.allowed());
    }

    @Test
    void testDeviceDimensionIsolation() {
        SmsRateLimitPolicy policy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            100,
            100,
            60,
            2,
            2,
            60,
            100,
            100,
            1000,
            5000,
            false,
            1000
        );

        SmsRateLimitService service = new SmsRateLimitService(policy, clock);

        SmsRateLimitRequest phone1DeviceA = new SmsRateLimitRequest(
            "+15551234567",
            "shared-device-A",
            "tenant",
            "LOGIN",
            null,
            false
        );

        SmsRateLimitRequest phone2DeviceA = new SmsRateLimitRequest(
            "+15552345678",
            "shared-device-A",
            "tenant",
            "LOGIN",
            null,
            false
        );

        assertTrue(service.evaluate(phone1DeviceA).allowed());
        assertTrue(service.evaluate(phone1DeviceA).allowed());

        SmsRateLimitResult phone2OnSameDevice = service.evaluate(phone2DeviceA);
        assertFalse(phone2OnSameDevice.allowed());
        assertTrue(phone2OnSameDevice.hitDimensions().contains("device_window"));
    }

    @Test
    void testTenantSceneDimension() {
        SmsRateLimitPolicy policy = new SmsRateLimitPolicy(
            "1.0.0",
            60,
            100,
            100,
            60,
            100,
            100,
            60,
            2,
            2,
            1000,
            5000,
            false,
            1000
        );

        SmsRateLimitService service = new SmsRateLimitService(policy, clock);

        for (int i = 0; i < 2; i++) {
            SmsRateLimitRequest request = new SmsRateLimitRequest(
                "+1555345678" + i,
                "device-" + i,
                "scene-tenant",
                "REGISTER",
                null,
                false
            );
            assertTrue(service.evaluate(request).allowed());
        }

        SmsRateLimitRequest thirdRequest = new SmsRateLimitRequest(
            "+15554567890",
            "device-3",
            "scene-tenant",
            "REGISTER",
            null,
            false
        );

        SmsRateLimitResult result = service.evaluate(thirdRequest);
        assertFalse(result.allowed());
        assertTrue(result.hitDimensions().contains("tenant_scene_window"));
    }
}
