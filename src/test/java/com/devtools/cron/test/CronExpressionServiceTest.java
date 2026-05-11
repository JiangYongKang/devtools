package com.devtools.cron.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.cron.CronException;
import com.devtools.cron.CronExplainRequest;
import com.devtools.cron.CronExplainResult;
import com.devtools.cron.CronExpressionService;

class CronExpressionServiceTest {

    private CronExpressionService service;

    @BeforeEach
    void setUp() {
        service = new CronExpressionService();
    }

    @Test
    void testValidFiveFieldExpression() {
        CronExplainRequest request = CronExplainRequest.of("0 12 * * ?");
        CronExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals("0 12 * * ?", result.originalExpression());
        assertEquals(5, result.fieldCount());
        assertNotNull(result.description());
        assertEquals("未指定", result.secondsDescription());
        assertEquals("0分", result.minutesDescription());
        assertEquals("12时", result.hoursDescription());
        assertEquals("每日", result.dayOfMonthDescription());
        assertEquals("每月", result.monthDescription());
        assertEquals("不指定星期", result.dayOfWeekDescription());
    }

    @Test
    void testValidSixFieldExpression() {
        CronExplainRequest request = CronExplainRequest.of("0 30 10 * * ?");
        CronExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals("0 30 10 * * ?", result.originalExpression());
        assertEquals(6, result.fieldCount());
        assertEquals("0秒", result.secondsDescription());
        assertEquals("30分", result.minutesDescription());
        assertEquals("10时", result.hoursDescription());
    }

    @Test
    void testInvalidFieldCountThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0 12 * * ? * extra");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_FIELD_COUNT", e.getErrorCode());
    }

    @Test
    void testBlankExpressionThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("   ");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
    }

    @Test
    void testNullExpressionThrowsException() {
        CronExplainRequest request = CronExplainRequest.of(null);
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testValueOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("60 12 * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testHourOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0 24 * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testDayOfMonthOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0 12 32 * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testMonthOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0 12 * 13 ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testDayOfWeekOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0 12 * * 8");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testSixFieldSecondOutOfRangeThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("60 30 10 * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testUnsupportedLanguageThrowsException() {
        CronExplainRequest request = new CronExplainRequest(
                "0 12 * * ?",
                null,
                "FR",
                null,
                null,
                null
        );
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("UNSUPPORTED_LANGUAGE", e.getErrorCode());
    }

    @Test
    void testInvalidTimezoneThrowsException() {
        CronExplainRequest request = new CronExplainRequest(
                "0 12 * * ?",
                "Invalid/Timezone",
                "ZH",
                null,
                true,
                5
        );
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_TIMEZONE", e.getErrorCode());
    }

    @Test
    void testRangeStartGreaterThanEndThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("10-5 * * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testNegativeStepThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0/-1 * * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testZeroStepThrowsException() {
        CronExplainRequest request = CronExplainRequest.of("0/0 * * * ?");
        CronException e = assertThrows(CronException.class, () -> service.explain(request));
        assertEquals("INVALID_VALUE", e.getErrorCode());
    }

    @Test
    void testComplexValidExpressionWithRange() {
        CronExplainRequest request = CronExplainRequest.of("30 8-18 * * 1-5");
        CronExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals("30 8-18 * * 1-5", result.originalExpression());
        assertEquals(5, result.fieldCount());
        assertEquals("30分", result.minutesDescription());
        assertTrue(result.hoursDescription().contains("8"));
        assertTrue(result.hoursDescription().contains("18"));
        assertTrue(result.dayOfWeekDescription().contains("周一"));
        assertTrue(result.dayOfWeekDescription().contains("周五"));
    }

    @Test
    void testValidExpressionWithStep() {
        CronExplainRequest request = CronExplainRequest.of("0/5 * * * ?");
        CronExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals("0/5 * * * ?", result.originalExpression());
        assertEquals(5, result.fieldCount());
        assertTrue(result.minutesDescription().contains("5"));
    }

    @Test
    void testEnglishLanguageOutput() {
        CronExplainRequest request = new CronExplainRequest(
                "0 12 * * ?",
                null,
                "EN",
                null,
                null,
                null
        );
        CronExplainResult result = service.explain(request);

        assertNotNull(result);
        assertTrue(result.description().contains("Minutes"));
        assertTrue(result.description().contains("Hours"));
    }

    @Test
    void testNullRequestThrowsException() {
        CronException e = assertThrows(CronException.class, () -> service.explain(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }
}
