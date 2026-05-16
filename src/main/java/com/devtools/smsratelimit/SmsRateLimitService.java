package com.devtools.smsratelimit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

@Service
public class SmsRateLimitService {

    private final SmsRateLimitPolicy policy;
    private final SmsRateLimitWindowStore windowStore;
    private final SmsRateLimitKeyNormalizer keyNormalizer;
    private final SmsRateLimitClock clock;
    private final ConcurrentHashMap<String, Long> tenantQpsTracker = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> tenantQpsBucketStart = new ConcurrentHashMap<>();

    public SmsRateLimitService() {
        this(SmsRateLimitPolicy.defaultPolicy(), 
             new SmsRateLimitSystemClock());
    }

    public SmsRateLimitService(SmsRateLimitPolicy policy, SmsRateLimitClock clock) {
        this.policy = policy;
        this.clock = clock;
        this.windowStore = new SmsRateLimitWindowStore(clock);
        this.keyNormalizer = new SmsRateLimitKeyNormalizer();
    }

    public SmsRateLimitResult evaluate(SmsRateLimitRequest request) {
        String auditTraceId = UUID.randomUUID().toString();
        List<String> hitDimensions = new ArrayList<>();
        String finalReasonCode = SmsRateLimitReasonCodes.ALLOWED;
        String finalSnapshotHash = null;
        long finalCoolDownSeconds = 0;

        if (!keyNormalizer.isValidPhoneNumber(request.phoneNumber())) {
            throw new SmsRateLimitException(
                "INVALID_PHONE_FORMAT",
                "Invalid phone number format",
                SmsRateLimitReasonCodes.INVALID_PHONE_SEGMENT,
                null,
                0L,
                "Phone number failed format validation"
            );
        }

        if (request.supplierResponse() != null && !request.supplierResponse().isBlank()) {
            if (request.isRetryableSupplierError()) {
                return new SmsRateLimitResult(
                    false,
                    SmsRateLimitReasonCodes.SUPPLIER_RETRYABLE,
                    null,
                    60L,
                    policy.ruleVersion(),
                    List.of(),
                    policy.shadowMode(),
                    auditTraceId
                );
            } else {
                return new SmsRateLimitResult(
                    false,
                    SmsRateLimitReasonCodes.SUPPLIER_NON_RETRYABLE,
                    null,
                    0L,
                    policy.ruleVersion(),
                    List.of(),
                    policy.shadowMode(),
                    auditTraceId
                );
            }
        }

        if (keyNormalizer.isBlacklistedSegment(request.phoneNumber())) {
            throw new SmsRateLimitException(
                "BLACKLISTED_PHONE",
                "Phone number in blacklisted segment",
                SmsRateLimitReasonCodes.INVALID_PHONE_SEGMENT,
                null,
                0L,
                "Phone segment is blacklisted and will not be counted"
            );
        }

        String phoneKey = keyNormalizer.normalizePhoneKey(request.phoneNumber());
        SmsRateLimitWindowStore.WindowDecision phoneDecision = windowStore.checkAndIncrement(
            phoneKey,
            policy.phoneWindowSeconds(),
            policy.phoneLimitPerWindow(),
            policy.phoneBurstLimit(),
            policy.maxClockSkewMillis()
        );

        if (phoneDecision.windowLimitExceeded()) {
            hitDimensions.add("phone_window");
            finalReasonCode = SmsRateLimitReasonCodes.PHONE_LIMIT_EXCEEDED;
            finalSnapshotHash = phoneDecision.snapshotHash();
            finalCoolDownSeconds = phoneDecision.coolDownRemainingSeconds();
        } else if (phoneDecision.burstLimitExceeded()) {
            hitDimensions.add("phone_burst");
            finalReasonCode = SmsRateLimitReasonCodes.PHONE_BURST_EXCEEDED;
            finalSnapshotHash = phoneDecision.snapshotHash();
            finalCoolDownSeconds = Math.max(1, phoneDecision.coolDownRemainingSeconds());
        }

        String deviceKey = keyNormalizer.normalizeDeviceKey(request.deviceFingerprint());
        SmsRateLimitWindowStore.WindowDecision deviceDecision = windowStore.checkAndIncrement(
            deviceKey,
            policy.deviceWindowSeconds(),
            policy.deviceLimitPerWindow(),
            policy.deviceBurstLimit(),
            policy.maxClockSkewMillis()
        );

        if (deviceDecision.windowLimitExceeded()) {
            hitDimensions.add("device_window");
            if (finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED)) {
                finalReasonCode = SmsRateLimitReasonCodes.DEVICE_LIMIT_EXCEEDED;
                finalSnapshotHash = deviceDecision.snapshotHash();
                finalCoolDownSeconds = deviceDecision.coolDownRemainingSeconds();
            }
        } else if (deviceDecision.burstLimitExceeded()) {
            hitDimensions.add("device_burst");
            if (finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED)) {
                finalReasonCode = SmsRateLimitReasonCodes.DEVICE_BURST_EXCEEDED;
                finalSnapshotHash = deviceDecision.snapshotHash();
                finalCoolDownSeconds = Math.max(1, deviceDecision.coolDownRemainingSeconds());
            }
        }

        String sceneKey = keyNormalizer.normalizeSceneKey(request.businessScene());
        String tenantSceneKey = keyNormalizer.normalizeTenantKey(request.tenantId()) + ":" + sceneKey;
        SmsRateLimitWindowStore.WindowDecision tenantSceneDecision = windowStore.checkAndIncrement(
            tenantSceneKey,
            policy.tenantSceneWindowSeconds(),
            policy.tenantSceneLimitPerWindow(),
            policy.tenantSceneBurstLimit(),
            policy.maxClockSkewMillis()
        );

        if (tenantSceneDecision.windowLimitExceeded()) {
            hitDimensions.add("tenant_scene_window");
            if (finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED)) {
                finalReasonCode = SmsRateLimitReasonCodes.TENANT_SCENE_LIMIT_EXCEEDED;
                finalSnapshotHash = tenantSceneDecision.snapshotHash();
                finalCoolDownSeconds = tenantSceneDecision.coolDownRemainingSeconds();
            }
        } else if (tenantSceneDecision.burstLimitExceeded()) {
            hitDimensions.add("tenant_scene_burst");
            if (finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED)) {
                finalReasonCode = SmsRateLimitReasonCodes.TENANT_SCENE_BURST_EXCEEDED;
                finalSnapshotHash = tenantSceneDecision.snapshotHash();
                finalCoolDownSeconds = Math.max(1, tenantSceneDecision.coolDownRemainingSeconds());
            }
        }

        boolean tenantQpsExceeded = checkTenantGlobalQps(request.tenantId());
        if (tenantQpsExceeded) {
            hitDimensions.add("tenant_global_qps");
            if (finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED)) {
                finalReasonCode = SmsRateLimitReasonCodes.TENANT_GLOBAL_QPS_EXCEEDED;
                finalCoolDownSeconds = 1L;
            }
        }

        if (hitDimensions.size() > 1) {
            finalReasonCode = SmsRateLimitReasonCodes.MULTI_DIMENSION_HIT;
        }

        boolean allowed = finalReasonCode.equals(SmsRateLimitReasonCodes.ALLOWED);

        if (policy.shadowMode() && !allowed) {
            finalReasonCode = SmsRateLimitReasonCodes.SHADOW_MODE_PASSTHROUGH;
            allowed = true;
        }

        return new SmsRateLimitResult(
            allowed,
            finalReasonCode,
            finalSnapshotHash,
            finalCoolDownSeconds,
            policy.ruleVersion(),
            hitDimensions,
            policy.shadowMode(),
            auditTraceId
        );
    }

    private boolean checkTenantGlobalQps(String tenantId) {
        String normalizedTenant = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId.trim().toUpperCase();
        long currentTime = clock.millis();
        long currentSecond = currentTime / 1000;

        Long bucketStart = tenantQpsBucketStart.get(normalizedTenant);
        if (bucketStart == null || bucketStart != currentSecond) {
            tenantQpsBucketStart.put(normalizedTenant, currentSecond);
            tenantQpsTracker.put(normalizedTenant, 1L);
            return false;
        }

        long current = tenantQpsTracker.merge(normalizedTenant, 1L, Long::sum);
        return current > policy.tenantGlobalQps();
    }

    public SmsRateLimitPolicy getPolicy() {
        return policy;
    }

    public void resetPhoneWindow(String phoneNumber) {
        String key = keyNormalizer.normalizePhoneKey(phoneNumber);
        windowStore.resetWindow(key);
    }

    public int getWindowStoreSize() {
        return windowStore.getWindowCount();
    }
}
