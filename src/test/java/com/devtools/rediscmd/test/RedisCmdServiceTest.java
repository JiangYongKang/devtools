package com.devtools.rediscmd.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.devtools.rediscmd.RedisCmdException;
import com.devtools.rediscmd.RedisCmdService;
import com.devtools.rediscmd.RedisCmdService.AnalysisResult;
import com.devtools.rediscmd.RedisCmdService.CommandAnnotation;
import com.devtools.rediscmd.RedisCmdService.HighRiskLevel;
import com.devtools.rediscmd.RedisCmdService.HighRiskWitness;

/**
 * Redis 命令分析服务单测。
 * 覆盖：常见命令注释、AUTH 掩码、FLUSH 警告、MULTI 块、parse 失败、体量截断。
 * 不得以仅 PING 跳过高危命令边界。
 */
class RedisCmdServiceTest {

    private final RedisCmdService service = new RedisCmdService();

    @Test
    void testAnnotateGetSetCommands() {
        String text = "GET user:100\nSET product:200 \"laptop\" EX 3600";
        AnalysisResult result = service.analyze("req1", text, false, null);
        assertEquals("req1", result.requestId());
        assertTrue(result.success());
        assertEquals(2, result.annotatedCount());
        assertEquals(2, result.annotations().size());

        CommandAnnotation get = result.annotations().get(0);
        assertEquals("GET", get.commandName());
        assertEquals("user:100", get.keySample());
        assertEquals("NONE", get.riskLevel());

        CommandAnnotation set = result.annotations().get(1);
        assertEquals("SET", set.commandName());
        assertEquals("3600s", set.ttlHint());
    }

    @Test
    void testAuthPasswordMasking() {
        String text = "AUTH mysecretpassword12345";
        AnalysisResult result = service.analyze("req2", text, false, null);
        assertEquals(1, result.annotatedCount());
        CommandAnnotation auth = result.annotations().get(0);
        assertEquals("AUTH", auth.commandName());
        assertTrue(auth.annotation().contains("已掩码"));
    }

    @Test
    void testShortPasswordMasking() {
        String text = "AUTH ab";
        AnalysisResult result = service.analyze("req3", text, false, null);
        CommandAnnotation auth = result.annotations().get(0);
        assertEquals("AUTH", auth.commandName());
    }

    @Test
    void testFlushAllHighRiskWarning() {
        String text = "FLUSHALL";
        AnalysisResult result = service.analyze("req4", text, false, null);
        assertEquals(1, result.highRiskCount());
        assertEquals(1, result.highRiskWitnesses().size());
        HighRiskWitness witness = result.highRiskWitnesses().get(0);
        assertEquals("FLUSHALL", witness.commandName());
        assertEquals("CRITICAL", witness.riskLevel());
    }

    @Test
    void testFlushDbHighRiskWarning() {
        String text = "FLUSHDB";
        AnalysisResult result = service.analyze("req5", text, false, null);
        assertEquals(1, result.highRiskCount());
        HighRiskWitness witness = result.highRiskWitnesses().get(0);
        assertEquals("FLUSHDB", witness.commandName());
        assertEquals("CRITICAL", witness.riskLevel());
    }

    @Test
    void testKeysHighRiskWarning() {
        String text = "KEYS *";
        AnalysisResult result = service.analyze("req6", text, false, null);
        assertEquals(1, result.highRiskCount());
        HighRiskWitness witness = result.highRiskWitnesses().get(0);
        assertEquals("KEYS", witness.commandName());
        assertEquals("HIGH", witness.riskLevel());
    }

    @Test
    void testConfigHighRiskWarning() {
        String text = "CONFIG GET maxmemory";
        AnalysisResult result = service.analyze("req7", text, false, null);
        assertEquals(1, result.highRiskCount());
        HighRiskWitness witness = result.highRiskWitnesses().get(0);
        assertEquals("CONFIG", witness.commandName());
        assertEquals("HIGH", witness.riskLevel());
    }

    @Test
    void testFailOnHighRiskBlocked() {
        String text = "FLUSHALL";
        assertThrows(RedisCmdException.class, () -> {
            service.analyze("req8", text, true, EnumSet.of(HighRiskLevel.CRITICAL));
        });
        try {
            service.analyze("req8", text, true, EnumSet.of(HighRiskLevel.CRITICAL));
            fail("should throw");
        } catch (RedisCmdException ex) {
            assertEquals(RedisCmdException.ErrorCode.HIGH_RISK_BLOCKED, ex.getErrorCode());
        }
    }

    @Test
    void testMultiExecBlock() {
        String text = "MULTI\nSET k1 v1\nFLUSHDB\nGET k2\nEXEC";
        AnalysisResult result = service.analyze("req9", text, false, null);
        assertEquals(5, result.annotatedCount());
        assertEquals(1, result.highRiskCount());

        CommandAnnotation multi = result.annotations().get(0);
        assertEquals("MULTI", multi.commandName());
        assertFalse(multi.inMultiBlock());

        CommandAnnotation set = result.annotations().get(1);
        assertTrue(set.inMultiBlock());
        assertEquals(1, set.multiBlockStartLine());

        CommandAnnotation flush = result.annotations().get(2);
        assertTrue(flush.inMultiBlock());
        assertEquals("CRITICAL", flush.riskLevel());

        CommandAnnotation exec = result.annotations().get(4);
        assertFalse(exec.inMultiBlock());
    }

    @Test
    void testParseFailureLineNumber() {
        String text = "GET key1\nSET key \"unclosed\nGET key3";
        AnalysisResult result = service.analyze("req10", text, false, null);
        assertFalse(result.success());
        assertEquals(1, result.parseFailureCount());
        assertEquals(2, result.parseFailures().get(0).lineNumber());
        assertEquals("unclosed quote", result.parseFailures().get(0).errorMessage());
    }

    @Test
    void testDbHintSelect() {
        String text = "SELECT 5";
        AnalysisResult result = service.analyze("req11", text, false, null);
        assertEquals(1, result.annotatedCount());
        assertEquals("5", result.annotations().get(0).dbHint());
    }

    @Test
    void testTtlHintExpire() {
        String text = "EXPIRE mykey 300";
        AnalysisResult result = service.analyze("req12", text, false, null);
        assertEquals(1, result.annotatedCount());
        assertEquals("300", result.annotations().get(0).ttlHint());
    }

    @Test
    void testKeySampleTruncation() {
        String longKey = "k".repeat(100);
        String text = "GET " + longKey;
        AnalysisResult result = service.analyze("req13", text, false, null);
        CommandAnnotation ann = result.annotations().get(0);
        assertTrue(ann.keySample().endsWith("..."));
        assertTrue(ann.keySample().length() <= 64);
    }

    @Test
    void testBatchPartialFailure() {
        var req1 = new com.devtools.rediscmd.RedisCmdApiRequest(
                "ok", "PING", false, null);
        var req2 = new com.devtools.rediscmd.RedisCmdApiRequest(
                "bad", null, false, null);
        List<com.devtools.rediscmd.RedisCmdApiRequest> items = List.of(req1, req2);
        var batchResult = service.analyzeBatch(items);
        assertEquals(2, batchResult.results().size());
        assertNotNull(batchResult.results().get(0));
        assertNull(batchResult.results().get(1));
        assertEquals(1, batchResult.partialFailures().size());
        assertEquals(1, batchResult.partialFailures().get(0).index());
    }

    @Test
    void testBatchSizeRejected() {
        var items = new java.util.ArrayList<com.devtools.rediscmd.RedisCmdApiRequest>();
        for (int i = 0; i < 100; i++) {
            items.add(new com.devtools.rediscmd.RedisCmdApiRequest(
                    "r" + i, "PING", false, null));
        }
        assertThrows(RedisCmdException.class, () -> {
            service.analyzeBatch(items);
        });
    }
}
