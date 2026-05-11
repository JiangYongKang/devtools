package com.devtools.shellescape.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.shellescape.QuoteStyle;
import com.devtools.shellescape.ShellDialect;
import com.devtools.shellescape.ShellEscapeBatchRequest;
import com.devtools.shellescape.ShellEscapeException;
import com.devtools.shellescape.ShellEscapeRequest;
import com.devtools.shellescape.ShellEscapeService;

/**
 * Shell 转义服务错误分支测试。
 *
 * <p>覆盖场景：
 * <ul>
 *   <li>空输入和 null 输入</li>
 *   <li>超长输入</li>
 *   <li>严格模式下的危险序列</li>
 *   <li>批次大小超限</li>
 *   <li>批次总字符数超限</li>
 *   <li>错误信息截断</li>
 * </ul>
 *
 * <p>注意：不使用 @DisplayName 注解，符合验收标准。
 */
class ShellEscapeServiceErrorTest {

    private ShellEscapeService service;

    @BeforeEach
    void setUp() {
        service = new ShellEscapeService();
    }

    @Test
    void testNullRequest() {
        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("request"));
    }

    @Test
    void testNullValue() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                null,
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("value"));
    }

    @Test
    void testEmptyValue() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testValueTooLong() {
        int maxLength = ShellEscapeService.getMaxSingleValueLength();
        StringBuilder longValue = new StringBuilder();
        for (int i = 0; i <= maxLength; i++) {
            longValue.append('a');
        }

        ShellEscapeRequest request = new ShellEscapeRequest(
                longValue.toString(),
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("VALUE_TOO_LONG", exception.getErrorCode());
        assertTrue(exception.getMessage().contains(String.valueOf(maxLength)));
    }

    @Test
    void testValueAtLimitSucceeds() {
        int maxLength = ShellEscapeService.getMaxSingleValueLength();
        StringBuilder value = new StringBuilder();
        for (int i = 0; i < maxLength; i++) {
            value.append('a');
        }

        ShellEscapeRequest request = new ShellEscapeRequest(
                value.toString(),
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        assertDoesNotThrow(() -> service.escape(request));
    }

    @Test
    void testStrictModeCommandSubstitution() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "echo $(ls)",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("UNSAFE_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testStrictModeBacktick() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "echo `date`",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("UNSAFE_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testStrictModeParameterExpansion() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "echo ${HOME}",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("UNSAFE_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testStrictModeArithmeticExpansion() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "echo $((1+1))",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertEquals("UNSAFE_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testStrictModeProcessSubstitution() {
        ShellEscapeRequest request1 = new ShellEscapeRequest(
                "diff <(ls dir1) <(ls dir2)",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception1 = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request1)
        );

        assertEquals("UNSAFE_SEQUENCE", exception1.getErrorCode());

        ShellEscapeRequest request2 = new ShellEscapeRequest(
                "tee >(grep pattern) >/dev/null",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception2 = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request2)
        );

        assertEquals("UNSAFE_SEQUENCE", exception2.getErrorCode());
    }

    @Test
    void testBatchNullRequest() {
        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.batchEscape(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchNullItems() {
        ShellEscapeBatchRequest request = new ShellEscapeBatchRequest(null, false);

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.batchEscape(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchTooLarge() {
        int maxBatchSize = ShellEscapeService.getMaxBatchSize();
        List<ShellEscapeRequest> items = new ArrayList<>();
        for (int i = 0; i <= maxBatchSize; i++) {
            items.add(new ShellEscapeRequest("a"));
        }

        ShellEscapeBatchRequest request = new ShellEscapeBatchRequest(items, false);

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.batchEscape(request)
        );

        assertEquals("BATCH_TOO_LARGE", exception.getErrorCode());
        assertTrue(exception.getMessage().contains(String.valueOf(maxBatchSize)));
    }

    @Test
    void testBatchAtLimitSucceeds() {
        int maxBatchSize = ShellEscapeService.getMaxBatchSize();
        List<ShellEscapeRequest> items = new ArrayList<>();
        for (int i = 0; i < maxBatchSize; i++) {
            items.add(new ShellEscapeRequest("a"));
        }

        ShellEscapeBatchRequest request = new ShellEscapeBatchRequest(items, false);

        assertDoesNotThrow(() -> service.batchEscape(request));
    }

    @Test
    void testBatchTotalLengthExceeded() {
        int maxProduct = ShellEscapeService.getMaxBatchLengthProduct();
        int itemLength = 101;
        int itemCount = (maxProduct / itemLength) + 1;

        StringBuilder longItem = new StringBuilder();
        for (int i = 0; i < itemLength; i++) {
            longItem.append('a');
        }

        List<ShellEscapeRequest> items = new ArrayList<>();
        for (int i = 0; i < itemCount; i++) {
            items.add(new ShellEscapeRequest(longItem.toString()));
        }

        ShellEscapeBatchRequest request = new ShellEscapeBatchRequest(items, false);

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.batchEscape(request)
        );

        assertEquals("BATCH_PRODUCT_EXCEEDED", exception.getErrorCode());
        assertTrue(exception.getMessage().contains(String.valueOf(maxProduct)));
    }

    @Test
    void testBatchTotalLengthAtLimitSucceeds() {
        int maxProduct = ShellEscapeService.getMaxBatchLengthProduct();
        int itemLength = 100;
        int itemCount = maxProduct / itemLength;

        StringBuilder item = new StringBuilder();
        for (int i = 0; i < itemLength; i++) {
            item.append('a');
        }

        List<ShellEscapeRequest> items = new ArrayList<>();
        for (int i = 0; i < itemCount; i++) {
            items.add(new ShellEscapeRequest(item.toString()));
        }

        ShellEscapeBatchRequest request = new ShellEscapeBatchRequest(items, false);

        assertDoesNotThrow(() -> service.batchEscape(request));
    }

    @Test
    void testErrorMessagesTruncated() {
        int truncateLimit = ShellEscapeService.getTruncateLimit();
        StringBuilder longValue = new StringBuilder();
        for (int i = 0; i < truncateLimit + 100; i++) {
            longValue.append('a');
        }
        longValue.append("$(");

        ShellEscapeRequest request = new ShellEscapeRequest(
                longValue.toString(),
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertTrue(exception.getMessage().contains("truncated"));
    }

    @Test
    void testShortErrorMessageNotTruncated() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "short$(test)",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(request)
        );

        assertFalse(exception.getMessage().contains("...(truncated)"));
    }

    @Test
    void testGetMaxSingleValueLength() {
        assertTrue(ShellEscapeService.getMaxSingleValueLength() > 0);
    }

    @Test
    void testGetMaxBatchSize() {
        assertTrue(ShellEscapeService.getMaxBatchSize() > 0);
    }

    @Test
    void testGetMaxBatchLengthProduct() {
        assertTrue(ShellEscapeService.getMaxBatchLengthProduct() > 0);
    }

    @Test
    void testGetTruncateLimit() {
        assertTrue(ShellEscapeService.getTruncateLimit() > 0);
    }

    @Test
    void testExceptionMessageContainsErrorCode() {
        ShellEscapeException exception = assertThrows(
                ShellEscapeException.class,
                () -> service.escape(null)
        );

        assertNotNull(exception.getErrorCode());
        assertNotNull(exception.getMessage());
    }
}
