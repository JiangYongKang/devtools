package com.devtools.shellescape.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.shellescape.QuoteStyle;
import com.devtools.shellescape.ShellDialect;
import com.devtools.shellescape.ShellEscapeBatchRequest;
import com.devtools.shellescape.ShellEscapeBatchResult;
import com.devtools.shellescape.ShellEscapeRequest;
import com.devtools.shellescape.ShellEscapeResult;
import com.devtools.shellescape.ShellEscapeService;

/**
 * Shell 转义服务主成功路径测试。
 *
 * <p>覆盖场景：
 * <ul>
 *   <li>单值转义：三种引用风格的基本用例</li>
 *   <li>单值转义：特殊字符处理</li>
 *   <li>批量转义：全部成功的场景</li>
 *   <li>批量转义：部分失败但继续处理的场景</li>
 * </ul>
 *
 * <p>注意：不使用 @DisplayName 注解，符合验收标准。
 */
class ShellEscapeServiceSuccessTest {

    private ShellEscapeService service;

    @BeforeEach
    void setUp() {
        service = new ShellEscapeService();
    }

    @Test
    void testSingleQuoteBasic() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "hello world",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("'hello world'", result.escaped());
        assertEquals(0, result.escapeCount());
        assertFalse(result.hasControlChars());
        assertEquals(QuoteStyle.SINGLE_QUOTE, result.quoteStyle());
    }

    @Test
    void testSingleQuoteWithSingleQuote() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "don't",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("'don'\\''t'", result.escaped());
        assertEquals(1, result.escapeCount());
    }

    @Test
    void testSingleQuoteMultipleSingleQuotes() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "it's a 'test'",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("'it'\\''s a '\\''test'\\'''", result.escaped());
        assertEquals(3, result.escapeCount());
    }

    @Test
    void testDoubleQuoteBasic() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "hello world",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"hello world\"", result.escaped());
        assertEquals(0, result.escapeCount());
    }

    @Test
    void testDoubleQuoteWithDollar() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "price is $100",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"price is \\$100\"", result.escaped());
        assertEquals(1, result.escapeCount());
    }

    @Test
    void testDoubleQuoteWithBacktick() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "cmd `ls`",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                false,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"cmd \\`ls\\`\"", result.escaped());
        assertEquals(2, result.escapeCount());
    }

    @Test
    void testDoubleQuoteWithQuoteAndBackslash() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "say \"hello\" \\ world",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"say \\\"hello\\\" \\\\ world\"", result.escaped());
        assertEquals(3, result.escapeCount());
    }

    @Test
    void testDoubleQuoteWithNewline() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "line1\nline2",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"line1\\nline2\"", result.escaped());
        assertEquals(1, result.escapeCount());
    }

    @Test
    void testDoubleQuoteWithTab() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "col1\tcol2",
                ShellDialect.BASH,
                QuoteStyle.DOUBLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\"col1\\tcol2\"", result.escaped());
        assertEquals(1, result.escapeCount());
    }

    @Test
    void testUnquotedBasic() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "helloworld",
                ShellDialect.BASH,
                QuoteStyle.UNQUOTED,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("helloworld", result.escaped());
        assertEquals(0, result.escapeCount());
    }

    @Test
    void testUnquotedWithSpace() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "hello world",
                ShellDialect.BASH,
                QuoteStyle.UNQUOTED,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("hello\\ world", result.escaped());
        assertEquals(1, result.escapeCount());
    }

    @Test
    void testUnquotedWithMetacharacters() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "file|name&test;cmd",
                ShellDialect.BASH,
                QuoteStyle.UNQUOTED,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("file\\|name\\&test\\;cmd", result.escaped());
        assertEquals(3, result.escapeCount());
    }

    @Test
    void testUnquotedWithDollarAndQuote() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "$test'\"",
                ShellDialect.BASH,
                QuoteStyle.UNQUOTED,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("\\$test\\'\\\"", result.escaped());
        assertEquals(3, result.escapeCount());
    }

    @Test
    void testStrictModeDisabledAllowsDangerousSequence() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "echo $(ls)",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                false,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals("'echo $(ls)'", result.escaped());
    }

    @Test
    void testControlCharDetection() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "test\u0001char",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertTrue(result.hasControlChars());
    }

    @Test
    void testNoControlCharDetectionForWhitespace() {
        ShellEscapeRequest request = new ShellEscapeRequest(
                "line1\nline2\tcol",
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertFalse(result.hasControlChars());
    }

    @Test
    void testBatchAllSuccess() {
        List<ShellEscapeRequest> items = Arrays.asList(
                new ShellEscapeRequest(
                        "hello world",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "price $100",
                        ShellDialect.BASH,
                        QuoteStyle.DOUBLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "file name",
                        ShellDialect.BASH,
                        QuoteStyle.UNQUOTED,
                        true,
                        true
                )
        );

        ShellEscapeBatchRequest batchReq = new ShellEscapeBatchRequest(items, false);
        ShellEscapeBatchResult result = service.batchEscape(batchReq);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());

        assertEquals("'hello world'", result.items().get(0).result().escaped());
        assertEquals("\"price \\$100\"", result.items().get(1).result().escaped());
        assertEquals("file\\ name", result.items().get(2).result().escaped());
    }

    @Test
    void testBatchPartialFailureContinue() {
        List<ShellEscapeRequest> items = Arrays.asList(
                new ShellEscapeRequest(
                        "valid1",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "valid2",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                )
        );

        ShellEscapeBatchRequest batchReq = new ShellEscapeBatchRequest(items, false);
        ShellEscapeBatchResult result = service.batchEscape(batchReq);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("EMPTY_INPUT", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchPartialFailureFailFast() {
        List<ShellEscapeRequest> items = Arrays.asList(
                new ShellEscapeRequest(
                        "valid1",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                ),
                new ShellEscapeRequest(
                        "valid2",
                        ShellDialect.BASH,
                        QuoteStyle.SINGLE_QUOTE,
                        true,
                        true
                )
        );

        ShellEscapeBatchRequest batchReq = new ShellEscapeBatchRequest(items, true);
        ShellEscapeBatchResult result = service.batchEscape(batchReq);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());

        assertEquals(2, result.items().size());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
    }

    @Test
    void testOriginalTruncatedShort() {
        String shortValue = "short text";
        ShellEscapeRequest request = new ShellEscapeRequest(
                shortValue,
                ShellDialect.BASH,
                QuoteStyle.SINGLE_QUOTE,
                true,
                true
        );

        ShellEscapeResult result = service.escape(request);

        assertEquals(shortValue, result.originalTruncated());
    }

    @Test
    void testConvenienceConstructor() {
        ShellEscapeRequest request = new ShellEscapeRequest("test value");

        ShellEscapeResult result = service.escape(request);

        assertEquals("'test value'", result.escaped());
        assertEquals(ShellDialect.BASH, result.dialect());
        assertEquals(QuoteStyle.SINGLE_QUOTE, result.quoteStyle());
    }

    @Test
    void testBatchConvenienceConstructor() {
        List<ShellEscapeRequest> items = Arrays.asList(
                new ShellEscapeRequest("a"),
                new ShellEscapeRequest("b")
        );

        ShellEscapeBatchRequest batchReq = new ShellEscapeBatchRequest(items);
        ShellEscapeBatchResult result = service.batchEscape(batchReq);

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
    }
}
