package com.devtools.errmap.test;

import com.devtools.errmap.ErrorCodeRegistry;
import com.devtools.errmap.ErrorCodeRegistry.MappingEntry;
import com.devtools.errmap.ErrorMappingService;
import com.devtools.errmap.ErrorMappingService.ErrorMappingResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ErrorMappingServiceCoreTest {

    private ErrorCodeRegistry registry;
    private ErrorMappingService service;

    @BeforeEach
    void setUp() {
        registry = new ErrorCodeRegistry();
        Map<String, MappingEntry> mappings = new HashMap<>();
        mappings.put("VALID_CODE", 
                new MappingEntry("VALID_ERROR", 400, false, true, "参数错误"));
        mappings.put("RETRYABLE_CODE", 
                new MappingEntry("RETRY_ERROR", 503, true, true, "可重试错误"));
        mappings.put("DEPRECATED_CODE", 
                new MappingEntry("OLD_ERROR", 500, false, false, "旧错误", 
                        "Replace with NEW_CODE, removing in v3"));
        Map<String, String> reverse = new HashMap<>();
        reverse.put("VALID_ERROR", "VALID_CODE");
        reverse.put("RETRY_ERROR", "RETRYABLE_CODE");
        reverse.put("OLD_ERROR", "DEPRECATED_CODE");
        
        registry.loadSnapshot("v1-test", mappings, reverse);
        service = new ErrorMappingService(registry);
    }

    @Test
    void testKnownMappingReturnsCorrectExternalCode() {
        ErrorMappingResult result = service.mapError("VALID_CODE", "diagnostic info");
        
        assertEquals("v1-test", result.codeTableVersion());
        assertEquals("VALID_CODE", result.internalCode());
        assertEquals("VALID_ERROR", result.externalCode());
        assertEquals(400, result.httpStatus());
        assertFalse(result.retryable());
        assertTrue(result.idempotent());
        assertEquals("参数错误", result.userMessage());
        assertFalse(result.isUnknown());
        assertFalse(result.isDeprecated());
    }

    @Test
    void testUnknownMappingFallsBackToDefault() {
        ErrorMappingResult result = service.mapError("UNKNOWN_INTERNAL_CODE", "some info");
        
        assertEquals("UNKNOWN_ERROR", result.externalCode());
        assertEquals(500, result.httpStatus());
        assertTrue(result.isUnknown());
        assertFalse(result.isDeprecated());
        assertEquals("系统处理中发生错误，请稍后重试", result.userMessage());
    }

    @Test
    void testRetryableAndIdempotentFlags() {
        ErrorMappingResult result = service.mapError("RETRYABLE_CODE", "timeout info");
        
        assertTrue(result.retryable());
        assertTrue(result.idempotent());
        assertEquals("RETRY_ERROR", result.externalCode());
        assertEquals(503, result.httpStatus());
    }

    @Test
    void testDeprecatedMappingReturnsWarning() {
        ErrorMappingResult result = service.mapError("DEPRECATED_CODE", "old code path");
        
        assertTrue(result.isDeprecated());
        assertEquals("OLD_ERROR", result.externalCode());
        assertEquals("Replace with NEW_CODE, removing in v3", result.deprecationInfo());
    }

    @Test
    void testDiagnosticLengthTruncationWithMarker() {
        StringBuilder longDiag = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            longDiag.append("x");
        }
        String original = longDiag.toString();
        
        ErrorMappingResult result = service.mapError("VALID_CODE", original);
        
        assertNotNull(result.diagnostic());
        assertTrue(result.diagnostic().content().endsWith(ErrorCodeRegistry.TRUNCATED_SUFFIX));
        assertTrue(result.diagnostic().truncated());
        assertTrue(result.diagnostic().content().length() <= ErrorCodeRegistry.MAX_DIAGNOSTIC_LENGTH);
    }

    @Test
    void testDiagnosticDepthLimitation() {
        String deepNested = "{a:{b:{c:{d:{e:1}}}}}";
        
        ErrorMappingResult result = service.mapError("VALID_CODE", deepNested);
        
        assertTrue(result.diagnostic().content().contains("[DEPTH_LIMITED]"));
        assertTrue(result.diagnostic().truncated());
        assertEquals(ErrorCodeRegistry.MAX_DIAGNOSTIC_DEPTH, result.diagnostic().depth());
    }

    @Test
    void testReverseLookupForReconciliation() {
        String internal = service.lookupInternalCode("VALID_ERROR");
        assertEquals("VALID_CODE", internal);
        
        String unknown = service.lookupInternalCode("NONEXISTENT");
        assertNull(unknown);
    }

    @Test
    void testSnapshotVersionSwitching() {
        assertEquals("v1-test", service.getCurrentCodeTableVersion());
        
        Map<String, MappingEntry> v2Mappings = new HashMap<>();
        v2Mappings.put("NEW_CODE", new MappingEntry("NEW_ERROR", 400, false, true, "新错误"));
        registry.loadSnapshot("v2-test", v2Mappings, new HashMap<>());
        
        assertEquals("v2-test", service.getCurrentCodeTableVersion());
        
        ErrorMappingResult result = service.mapError("NEW_CODE", "info");
        assertEquals("v2-test", result.codeTableVersion());
        assertEquals("NEW_ERROR", result.externalCode());
    }
}
