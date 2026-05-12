package com.devtools.auditlog.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.auditlog.AuditFieldConfig;
import com.devtools.auditlog.AuditLogEvent;
import com.devtools.auditlog.AuditLogException;
import com.devtools.auditlog.AuditLogResult;
import com.devtools.auditlog.AuditLogService;
import com.devtools.auditlog.AuditLogTemplate;
import com.devtools.auditlog.FieldType;
import com.devtools.auditlog.MaskingRule;
import com.devtools.auditlog.MaskingService;

class AuditLogServiceTest {

    private AuditLogService auditLogService;
    private MaskingService maskingService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService();
        maskingService = new MaskingService();
    }

    @Test
    void testProcessEventSuccessWithMasking() {
        AuditLogTemplate template = auditLogService.getTemplate("user_action", "1.0.0");
        assertNotNull(template);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", "u10001");
        payload.put("userName", "zhangsan");
        payload.put("action", "LOGIN");
        payload.put("phone", "13800138000");
        payload.put("email", "zhangsan@example.com");
        payload.put("idCard", "110101199001011234");
        payload.put("ipAddress", "192.168.1.100");

        AuditLogEvent event = new AuditLogEvent(
                "user_action",
                "1.0.0",
                "evt-test-001",
                1715500800000L,
                payload
        );

        AuditLogResult result = auditLogService.processEvent(event, template);

        assertNotNull(result);
        assertEquals("user_action", result.templateName());
        assertEquals("1.0.0", result.templateVersion());
        assertTrue(result.outputBytes() > 0);

        String json = result.serializedJson();
        assertTrue(json.contains("\"eventId\":\"evt-test-001\""));
        assertTrue(json.contains("\"userId\":\"u10001\""));
        assertTrue(json.contains("\"userName\":\"zhangsan\""));
        assertTrue(json.contains("\"action\":\"LOGIN\""));

        assertTrue(json.contains("\"phone\":\"138****8000\""));
        assertTrue(json.contains("\"email\":\"****@example.com\""));
        assertTrue(json.contains("\"idCard\":\"110101************1234\""));
        assertTrue(json.contains("\"result\":\"success\""));
    }

    @Test
    void testMissingRequiredFieldThrowsException() {
        AuditLogTemplate template = auditLogService.getTemplate("user_action", "1.0.0");
        assertNotNull(template);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", "u10001");

        AuditLogEvent event = new AuditLogEvent(
                "user_action",
                "1.0.0",
                "evt-test-002",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, template)
        );

        assertEquals("MISSING_REQUIRED_FIELD", exception.getErrorCode());
        assertEquals("userName", exception.getMissingField());
    }

    @Test
    void testPhoneMaskingRule() {
        String masked = maskingService.mask("13800138000", MaskingRule.PHONE);
        assertEquals("138****8000", masked);
    }

    @Test
    void testEmailMaskingRule() {
        String masked = maskingService.mask("user.name@domain.com", MaskingRule.EMAIL);
        assertEquals("****@domain.com", masked);
    }

    @Test
    void testIdCardMaskingRule() {
        String masked = maskingService.mask("110101199001011234", MaskingRule.ID_CARD);
        assertEquals("110101************1234", masked);
    }

    @Test
    void testFullMaskingRule() {
        String masked = maskingService.mask("sensitive-data", MaskingRule.FULL_MASK);
        assertEquals("********", masked);
    }

    @Test
    void testSha256Hashing() {
        String original = "device-12345";
        String hash1 = maskingService.mask(original, MaskingRule.SHA256_HASH);
        String hash2 = maskingService.mask(original, MaskingRule.SHA256_HASH);

        assertNotNull(hash1);
        assertEquals(64, hash1.length());
        assertEquals(hash1, hash2);
    }

    @Test
    void testDeterministicKeyOrder() {
        AuditLogTemplate template = auditLogService.getTemplate("user_action", "1.0.0");
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", "u10001");
        payload.put("userName", "zhangsan");
        payload.put("action", "LOGIN");

        AuditLogEvent event = new AuditLogEvent(
                "user_action",
                "1.0.0",
                "evt-det-001",
                1715500800000L,
                payload
        );

        String result1 = auditLogService.processEvent(event, template).serializedJson();
        String result2 = auditLogService.processEvent(event, template).serializedJson();
        String result3 = auditLogService.processEvent(event, template).serializedJson();

        assertEquals(result1, result2);
        assertEquals(result2, result3);
    }

    @Test
    void testNestedDepthExceeded() {
        List<AuditFieldConfig> fields = List.of(
                new AuditFieldConfig("data", FieldType.OBJECT, MaskingRule.NONE, false, null)
        );

        AuditLogTemplate deepTemplate = new AuditLogTemplate(
                "deep_test",
                "1.0.0",
                "TEST",
                fields,
                10,
                2,
                8192
        );
        auditLogService.registerTemplate(deepTemplate);

        Map<String, Object> level4 = new LinkedHashMap<>();
        level4.put("value", "deep");

        Map<String, Object> level3 = new LinkedHashMap<>();
        level3.put("child", level4);

        Map<String, Object> level2 = new LinkedHashMap<>();
        level2.put("child", level3);

        Map<String, Object> level1 = new LinkedHashMap<>();
        level1.put("child", level2);

        Map<String, Object> payload = new HashMap<>();
        payload.put("data", level1);

        AuditLogEvent event = new AuditLogEvent(
                "deep_test",
                "1.0.0",
                "evt-deep-001",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, deepTemplate)
        );

        assertEquals("NESTED_DEPTH_EXCEEDED", exception.getErrorCode());
        assertEquals(Integer.valueOf(5), exception.getActualDepth());
        assertEquals(Integer.valueOf(2), exception.getMaxDepth());
    }

    @Test
    void testLoginEventWithSha256DeviceId() {
        AuditLogTemplate template = auditLogService.getTemplate("login_event", "1.0.0");
        assertNotNull(template);

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", "u10001");
        payload.put("loginTime", 1715500800000L);
        payload.put("ipAddress", "10.0.0.1");
        payload.put("deviceId", "android-device-abc123");

        AuditLogEvent event = new AuditLogEvent(
                "login_event",
                "1.0.0",
                "evt-login-001",
                1715500800000L,
                payload
        );

        AuditLogResult result = auditLogService.processEvent(event, template);
        String json = result.serializedJson();

        assertTrue(json.contains("\"userId\":\"u10001\""));
        assertTrue(json.contains("\"loginTime\":1715500800000"));
        assertTrue(json.contains("\"success\":true"));

        String expectedHash = maskingService.mask("android-device-abc123", MaskingRule.SHA256_HASH);
        assertTrue(json.contains("\"deviceId\":\"" + expectedHash + "\""));
    }
}
