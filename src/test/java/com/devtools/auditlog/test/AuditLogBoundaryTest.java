package com.devtools.auditlog.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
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
import java.util.List;

class AuditLogBoundaryTest {

    private AuditLogService auditLogService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService();
    }

    @Test
    void testOutputTooLargeThrowsException() {
        List<AuditFieldConfig> fields = List.of(
                new AuditFieldConfig("content", FieldType.STRING, MaskingRule.NONE, true, null)
        );

        AuditLogTemplate smallTemplate = new AuditLogTemplate(
                "small_output",
                "1.0.0",
                "TEST",
                fields,
                10,
                1,
                100
        );
        auditLogService.registerTemplate(smallTemplate);

        Map<String, Object> payload = new HashMap<>();
        payload.put("content", "X".repeat(200));

        AuditLogEvent event = new AuditLogEvent(
                "small_output",
                "1.0.0",
                "evt-boundary-001",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, smallTemplate)
        );

        assertEquals("OUTPUT_TOO_LARGE", exception.getErrorCode());
        assertTrue(exception.getActualSize() > 100);
        assertEquals(Long.valueOf(100), exception.getMaxSize());
    }

    @Test
    void testTooManyFieldsThrowsException() {
        List<AuditFieldConfig> fields = List.of(
                new AuditFieldConfig("field1", FieldType.STRING, MaskingRule.NONE, false, null),
                new AuditFieldConfig("field2", FieldType.STRING, MaskingRule.NONE, false, null)
        );

        AuditLogTemplate strictTemplate = new AuditLogTemplate(
                "strict_fields",
                "1.0.0",
                "TEST",
                fields,
                1,
                1,
                8192
        );
        auditLogService.registerTemplate(strictTemplate);

        Map<String, Object> payload = new HashMap<>();
        payload.put("field1", "value1");
        payload.put("field2", "value2");
        payload.put("extra1", "extra");
        payload.put("extra2", "extra");

        AuditLogEvent event = new AuditLogEvent(
                "strict_fields",
                "1.0.0",
                "evt-boundary-002",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, strictTemplate)
        );

        assertEquals("TOO_MANY_FIELDS", exception.getErrorCode());
        assertEquals(Long.valueOf(4), exception.getActualSize());
        assertEquals(Long.valueOf(1), exception.getMaxSize());
    }

    @Test
    void testDefaultValueApplied() {
        AuditLogTemplate template = auditLogService.getTemplate("user_action", "1.0.0");

        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", "u99999");
        payload.put("userName", "default_test");
        payload.put("action", "CHECK_DEFAULT");

        AuditLogEvent event = new AuditLogEvent(
                "user_action",
                "1.0.0",
                "evt-default-001",
                1715500800000L,
                payload
        );

        AuditLogResult result = auditLogService.processEvent(event, template);
        String json = result.serializedJson();

        assertTrue(json.contains("\"result\":\"success\""));
    }

    @Test
    void testNullInputThrowsException() {
        AuditLogTemplate template = auditLogService.getTemplate("user_action", "1.0.0");

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(null, template)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullTemplateThrowsException() {
        Map<String, Object> payload = new HashMap<>();
        AuditLogEvent event = new AuditLogEvent(
                "user_action",
                "1.0.0",
                "evt-null-tpl",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, null)
        );

        assertEquals("NULL_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testInvalidFieldTypeThrowsException() {
        List<AuditFieldConfig> fields = List.of(
                new AuditFieldConfig("count", FieldType.INTEGER, MaskingRule.NONE, true, null)
        );

        AuditLogTemplate typeTemplate = new AuditLogTemplate(
                "type_check",
                "1.0.0",
                "TEST",
                fields,
                10,
                1,
                8192
        );
        auditLogService.registerTemplate(typeTemplate);

        Map<String, Object> payload = new HashMap<>();
        payload.put("count", "not-a-number");

        AuditLogEvent event = new AuditLogEvent(
                "type_check",
                "1.0.0",
                "evt-type-001",
                1715500800000L,
                payload
        );

        AuditLogException exception = assertThrows(
                AuditLogException.class,
                () -> auditLogService.processEvent(event, typeTemplate)
        );

        assertEquals("INVALID_FIELD_TYPE", exception.getErrorCode());
    }

    @Test
    void testValidIntegerFieldType() {
        List<AuditFieldConfig> fields = List.of(
                new AuditFieldConfig("count", FieldType.INTEGER, MaskingRule.NONE, true, null)
        );

        AuditLogTemplate typeTemplate = new AuditLogTemplate(
                "type_check_valid",
                "1.0.0",
                "TEST",
                fields,
                10,
                1,
                8192
        );
        auditLogService.registerTemplate(typeTemplate);

        Map<String, Object> payload = new HashMap<>();
        payload.put("count", 42);

        AuditLogEvent event = new AuditLogEvent(
                "type_check_valid",
                "1.0.0",
                "evt-type-002",
                1715500800000L,
                payload
        );

        AuditLogResult result = auditLogService.processEvent(event, typeTemplate);
        String json = result.serializedJson();

        assertTrue(json.contains("\"count\":42"));
    }
}
