package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.html.HtmlCompressRequest;
import com.devtools.html.HtmlFormatRequest;
import com.devtools.html.HtmlStructureResult;
import com.devtools.html.HtmlToolException;
import com.devtools.html.HtmlToolResult;
import com.devtools.html.HtmlToolService;

class HtmlToolServiceTest {

    private HtmlToolService service;

    @BeforeEach
    void setUp() {
        service = new HtmlToolService();
    }

    @Test
    void testFormatSimpleHtmlWithSpaces() {
        String input = "<html><head><title>Test</title></head><body><p>Hello</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("\n"));
        assertTrue(result.output().contains("<title>Test</title>"));
        assertTrue(result.output().contains("<p>Hello</p>"));
        assertNull(result.structure());
    }

    @Test
    void testFormatSimpleHtmlWithTab() {
        String input = "<html><body><p>Hello</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.TAB,
                1,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("\n"));
    }

    @Test
    void testFormatWithDifferentIndentWidths() {
        String input = "<html><body><div><p>Test</p></div></body></html>";

        HtmlFormatRequest request4 = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                4,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
        HtmlToolResult result4 = service.format(request4);
        assertTrue(result4.output().contains("\n"));

        HtmlFormatRequest request2 = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
        HtmlToolResult result2 = service.format(request2);
        assertTrue(result2.output().contains("\n"));
    }

    @Test
    void testFormatNestedStructure() {
        String input = "<html><body><div><ul><li>Item</li></ul></div></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<html>"));
        assertTrue(result.output().contains("<body>"));
        assertTrue(result.output().contains("<div>"));
        assertTrue(result.output().contains("<li>Item</li>"));
    }

    @Test
    void testCompressRemovesWhitespace() {
        String formatted = """
                <html>
                  <head>
                    <title>Test</title>
                  </head>
                  <body>
                    <p>Hello</p>
                  </body>
                </html>
                """;
        HtmlCompressRequest request = new HtmlCompressRequest(
                formatted,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertFalse(result.output().contains("\n"));
    }

    @Test
    void testCompressEmptyElement() {
        String input = "<html><body><br/><hr/><p>Test</p></body></html>";
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("<br>") || result.output().contains("<br/>"));
        assertTrue(result.output().contains("<hr>") || result.output().contains("<hr/>"));
        assertTrue(result.output().contains("<p>Test</p>"));
    }

    @Test
    void testFormatWithScriptKeep() {
        String input = """
                <html>
                <head>
                <script>
                function test() {
                    console.log("hello");
                }
                </script>
                </head>
                <body></body>
                </html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<script>"));
        assertTrue(result.output().contains("function test()"));
        assertTrue(result.output().contains("console.log"));
    }

    @Test
    void testFormatWithScriptCompress() {
        String input = """
                <html><head><script>
                /* comment */
                function test() {
                    // line comment
                    console.log("hello");
                }
                </script></head><body></body></html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.COMPRESS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<script>"));
        assertTrue(result.output().contains("function test(){"));
    }

    @Test
    void testFormatWithScriptRemove() {
        String input = "<html><head><script>alert('xss');</script></head><body><p>Safe</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.REMOVE,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertFalse(result.output().contains("<script>"));
        assertFalse(result.output().contains("alert('xss')"));
        assertTrue(result.output().contains("<p>Safe</p>"));
    }

    @Test
    void testFormatWithStyleKeep() {
        String input = """
                <html>
                <head>
                <style>
                .class {
                    color: red;
                    font-size: 12px;
                }
                </style>
                </head>
                <body></body>
                </html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<style>"));
        assertTrue(result.output().contains(".class"));
        assertTrue(result.output().contains("color: red"));
    }

    @Test
    void testFormatWithStyleCompress() {
        String input = """
                <html><head><style>
                /* comment */
                .class {
                    color: red;
                    font-size: 12px;
                }
                </style></head><body></body></html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.COMPRESS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<style>"));
        assertTrue(result.output().contains(".class{"));
        assertTrue(result.output().contains("color:red"));
    }

    @Test
    void testFormatWithStyleRemove() {
        String input = "<html><head><style>.bad{display:none}</style></head><body><p>Text</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.REMOVE,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertFalse(result.output().contains("<style>"));
        assertFalse(result.output().contains(".bad"));
        assertTrue(result.output().contains("<p>Text</p>"));
    }

    @Test
    void testFormatWithCommentKeep() {
        String input = "<html><body><!-- comment --><p>Test</p><!-- another --></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<!--"));
        assertTrue(result.output().contains("comment"));
        assertTrue(result.output().contains("another"));
    }

    @Test
    void testFormatWithCommentRemove() {
        String input = "<html><body><!-- comment --><p>Test</p><!-- another --></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.REMOVE,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertFalse(result.output().contains("<!--"));
        assertFalse(result.output().contains("comment"));
        assertFalse(result.output().contains("another"));
    }

    @Test
    void testCompressWithCommentRemove() {
        String input = "<html><body><!-- comment --><p>Test</p><!-- another --></body></html>";
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.REMOVE,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertFalse(result.output().contains("<!--"));
    }

    @Test
    void testFormatIncludeStructure() {
        String input = "<html><body><div><p>1</p><p>2</p></div><span/></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.format(request);

        assertNotNull(result.structure());
        assertEquals("body", result.structure().rootElementName());
        assertTrue(result.structure().totalElements() >= 4);
        assertTrue(result.structure().maxDepth() >= 3);
        assertTrue(result.structure().elementPaths().contains("/body"));
        assertTrue(result.structure().elementPaths().contains("/body/div"));
        assertTrue(result.structure().elementPaths().contains("/body/div/p"));
    }

    @Test
    void testCompressIncludeStructure() {
        String input = "<html><body><ul><li>A</li><li>B</li></ul></body></html>";
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertNotNull(result.structure());
        assertTrue(result.structure().elementPaths().contains("/body/ul/li"));
    }

    @Test
    void testNullInputThrowsException() {
        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testEmptyHtmlStringThrowsException() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "   ",
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testNullHtmlStringThrowsException() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                null,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooSmall() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "<html/>",
                HtmlFormatRequest.IndentType.SPACE,
                0,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooLarge() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "<html/>",
                HtmlFormatRequest.IndentType.SPACE,
                9,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testValidIndentWidthBoundaries() {
        String html = "<html><body><p>Test</p></body></html>";

        HtmlFormatRequest requestMin = new HtmlFormatRequest(
                html,
                HtmlFormatRequest.IndentType.SPACE,
                1,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
        assertDoesNotThrow(() -> service.format(requestMin));

        HtmlFormatRequest requestMax = new HtmlFormatRequest(
                html,
                HtmlFormatRequest.IndentType.SPACE,
                8,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );
        assertDoesNotThrow(() -> service.format(requestMax));
    }

    @Test
    void testNullIndentTypeThrowsException() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "<html/>",
                null,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testFormatWithAttributes() {
        String input = "<html><body><div id=\"container\" class=\"box\"><a href=\"#\" title=\"link\">text</a></div></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("id=\"container\""));
        assertTrue(result.output().contains("class=\"box\""));
        assertTrue(result.output().contains("href=\"#\""));
        assertTrue(result.output().contains("title=\"link\""));
    }

    @Test
    void testCompressPreservesAttributes() {
        String input = "<html><body><input type=\"text\" name=\"test\" value=\"123\"/></body></html>";
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("type=\"text\""));
        assertTrue(result.output().contains("name=\"test\""));
        assertTrue(result.output().contains("value=\"123\""));
    }

    @Test
    void testFormatWithSelfClosingElement() {
        String input = "<html><body><br/><img src=\"test.png\"/><p>content</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<br>") || result.output().contains("<br/>"));
        assertTrue(result.output().contains("<img"));
        assertTrue(result.output().contains("src=\"test.png\""));
    }

    @Test
    void testCompressNullInput() {
        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.compress(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressEmptyInput() {
        HtmlCompressRequest request = new HtmlCompressRequest(
                "  \t\n  ",
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.compress(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullCommentPolicyThrows() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "<html/>",
                HtmlFormatRequest.IndentType.SPACE,
                2,
                null,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullScriptStylePolicyThrows() {
        HtmlFormatRequest request = new HtmlFormatRequest(
                "<html/>",
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                null,
                false,
                512
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testFormatWithSpecialCharactersInText() {
        String input = "<html><body><p>price: 100 EUR with special chars: &lt;tag&gt; &amp; more</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<p>"));
        assertTrue(result.output().contains("&amp;"));
        assertTrue(result.output().contains("&lt;"));
        assertTrue(result.output().contains("&gt;"));
    }

    @Test
    void testDeeplyNestedStructure() {
        String html = "<html><body>" +
                "<div>".repeat(10) +
                "<span>value</span>" +
                "</div>".repeat(10) +
                "</body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                html,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<span>value</span>"));
        assertNotNull(result.structure());
        assertTrue(result.structure().maxDepth() >= 10);
    }

    @Test
    void testStructureCountsElementsCorrectly() {
        String input = """
                <html>
                    <body>
                        <div>
                            <p>1</p>
                            <div>
                                <span>2</span>
                            </div>
                        </div>
                        <p/>
                    </body>
                </html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.format(request);

        HtmlStructureResult structure = result.structure();
        assertNotNull(structure);
        assertEquals("body", structure.rootElementName());
        assertTrue(structure.maxDepth() >= 4);
        assertTrue(structure.elementPaths().contains("/body/div/div/span"));
    }

    @Test
    void testLargeInputThrowsException() {
        String largeHtml = "<html><body>" +
                "<p>This is a test paragraph with some content to make it longer.</p>".repeat(1000) +
                "</body></html>";

        HtmlFormatRequest request = new HtmlFormatRequest(
                largeHtml,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                1
        );

        HtmlToolException exception = assertThrows(
                HtmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testIdempotentFormat() {
        String input = "<html><head><title>Test</title></head><body><p>Hello</p></body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result1 = service.format(request);

        HtmlFormatRequest request2 = new HtmlFormatRequest(
                result1.output(),
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result2 = service.format(request2);

        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testIdempotentCompress() {
        String input = "<html><head><title>Test</title></head><body><p>Hello</p></body></html>";
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result1 = service.compress(request);

        HtmlCompressRequest request2 = new HtmlCompressRequest(
                result1.output(),
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result2 = service.compress(request2);

        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testMalformedHtmlAutoCorrect() {
        String malformed = "<html><body><p>unclosed<p>another</body></html>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                malformed,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.format(request);

        assertNotNull(result);
        assertNotNull(result.output());
        assertTrue(result.output().contains("<p>unclosed</p>"));
        assertTrue(result.output().contains("<p>another</p>"));
    }

    @Test
    void testWithDefaultsMethod() {
        String input = "<html><body><p>Test</p></body></html>";

        HtmlFormatRequest formatRequest = HtmlFormatRequest.withDefaults(input);
        HtmlToolResult formatResult = service.format(formatRequest);
        assertNotNull(formatResult);
        assertTrue(formatResult.output().contains("<html>"));

        HtmlCompressRequest compressRequest = HtmlCompressRequest.withDefaults(input);
        HtmlToolResult compressResult = service.compress(compressRequest);
        assertNotNull(compressResult);
        assertTrue(compressResult.output().contains("<html>"));
    }

    @Test
    void testFormatWithTables() {
        String input = """
                <html><body><table>
                <thead><tr><th>Col1</th><th>Col2</th></tr></thead>
                <tbody><tr><td>A</td><td>B</td></tr></tbody>
                </table></body></html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                true,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<table>"));
        assertTrue(result.output().contains("<thead>"));
        assertTrue(result.output().contains("<tbody>"));
        assertTrue(result.output().contains("<th>Col1</th>"));
        assertTrue(result.output().contains("<td>A</td>"));
        assertTrue(result.structure().elementPaths().contains("/body/table/thead/tr/th"));
    }

    @Test
    void testFormatWithForms() {
        String input = """
                <html><body><form action="/submit" method="post">
                <input type="text" name="username">
                <textarea name="comment"></textarea>
                <button type="submit">Send</button>
                </form></body></html>
                """;
        HtmlFormatRequest request = new HtmlFormatRequest(
                input,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<form"));
        assertTrue(result.output().contains("action=\"/submit\""));
        assertTrue(result.output().contains("name=\"username\""));
        assertTrue(result.output().contains("<textarea"));
        assertTrue(result.output().contains("<button"));
    }

    @Test
    void testCompressWithScriptsAndStyles() {
        String input = """
                <html>
                <head>
                <style>
                body { color: red; }
                </style>
                <script>
                console.log("test");
                </script>
                </head>
                <body>
                <p>Hello</p>
                </body>
                </html>
                """;
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.COMPRESS,
                false,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("<style>"));
        assertTrue(result.output().contains("<script>"));
        assertFalse(result.output().contains("\n"));
    }

    @Test
    void testRemoveAllCommentsAndScripts() {
        String input = """
                <html>
                <head>
                <!-- meta comment -->
                <script>alert('xss')</script>
                </head>
                <body>
                <!-- body comment -->
                <style>body{display:none}</style>
                <p>Content</p>
                </body>
                </html>
                """;
        HtmlCompressRequest request = new HtmlCompressRequest(
                input,
                HtmlFormatRequest.CommentPolicy.REMOVE,
                HtmlFormatRequest.ScriptStylePolicy.REMOVE,
                true,
                512
        );

        HtmlToolResult result = service.compress(request);

        assertFalse(result.output().contains("<!--"));
        assertFalse(result.output().contains("<script>"));
        assertFalse(result.output().contains("alert"));
        assertFalse(result.output().contains("<style>"));
        assertTrue(result.output().contains("<p>Content</p>"));
        assertNotNull(result.structure());
    }

    @Test
    void testPartialHtmlFragment() {
        String fragment = "<div><p>Paragraph 1</p><p>Paragraph 2</p></div>";
        HtmlFormatRequest request = new HtmlFormatRequest(
                fragment,
                HtmlFormatRequest.IndentType.SPACE,
                2,
                HtmlFormatRequest.CommentPolicy.KEEP,
                HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS,
                false,
                512
        );

        HtmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<div>"));
        assertTrue(result.output().contains("<p>Paragraph 1</p>"));
        assertTrue(result.output().contains("<p>Paragraph 2</p>"));
    }
}
