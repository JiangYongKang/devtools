package com.devtools.smsratelimit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public class SmsRateLimitKeyNormalizer {

    public static final String PHONE_KEY_PREFIX = "phone:";
    public static final String DEVICE_KEY_PREFIX = "device:";
    public static final String TENANT_KEY_PREFIX = "tenant:";
    public static final String SCENE_KEY_PREFIX = "scene:";
    public static final String TENANT_GLOBAL_KEY_PREFIX = "tenant_global:";

    public String normalizePhoneKey(String phoneNumber) {
        String normalized = normalizePhoneNumber(phoneNumber);
        return PHONE_KEY_PREFIX + hashKey(normalized);
    }

    public String normalizeDeviceKey(String deviceFingerprint) {
        String normalized = (deviceFingerprint == null || deviceFingerprint.isBlank()) 
            ? "unknown" 
            : deviceFingerprint.trim().toLowerCase();
        return DEVICE_KEY_PREFIX + hashKey(normalized);
    }

    public String normalizeTenantKey(String tenantId) {
        String normalized = (tenantId == null || tenantId.isBlank()) 
            ? "default" 
            : tenantId.trim().toUpperCase();
        return TENANT_KEY_PREFIX + hashKey(normalized);
    }

    public String normalizeSceneKey(String businessScene) {
        String normalized = (businessScene == null || businessScene.isBlank()) 
            ? "default" 
            : businessScene.trim().toUpperCase();
        return SCENE_KEY_PREFIX + hashKey(normalized);
    }

    public String normalizeTenantGlobalKey(String tenantId) {
        String normalized = (tenantId == null || tenantId.isBlank()) 
            ? "default" 
            : tenantId.trim().toUpperCase();
        return TENANT_GLOBAL_KEY_PREFIX + hashKey(normalized);
    }

    public boolean isValidPhoneNumber(String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            return false;
        }
        String normalized = phoneNumber.trim().replaceAll("[^0-9+]", "");
        return normalized.matches("^\\+?[1-9]\\d{6,14}$");
    }

    public boolean isBlacklistedSegment(String phoneNumber) {
        String normalized = normalizePhoneNumber(phoneNumber);
        if (normalized.length() < 7) {
            return true;
        }
        if (normalized.startsWith("000000")) {
            return true;
        }
        if (normalized.startsWith("999999")) {
            return true;
        }
        if (normalized.length() == 11 && normalized.startsWith("123456")) {
            return true;
        }
        return false;
    }

    private String normalizePhoneNumber(String phoneNumber) {
        if (phoneNumber == null) {
            return "";
        }
        return phoneNumber.trim().replaceAll("[^0-9]", "");
    }

    private String hashKey(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
