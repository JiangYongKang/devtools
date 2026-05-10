package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.css.CssFormatRequest;
import com.devtools.css.CssToolException;
import com.devtools.css.CssToolResult;
import com.devtools.css.CssToolService;

class CssFormatTest {

    private CssToolService service;

    @BeforeEach
    void setUp() {
        service = new CssToolService();
    }

    @Test
    void testFormatSimpleRule() {
        String input = "body { color: red; margin: 0; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("\n"));
        assertTrue(result.output().contains("color: red;"));
        assertTrue(result.output().contains("margin: 0;"));
    }

    @Test
    void testFormatWithSpaces() {
        String input = ".box{color:blue}";
        CssFormatRequest request = new CssFormatRequest(
                input,
                CssFormatRequest.IndentType.SPACE,
                2,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("\n"));
        assertTrue(result.output().contains(".box"));
    }

    @Test
    void testFormatWithTab() {
        String input = ".box{color:blue}";
        CssFormatRequest request = new CssFormatRequest(
                input,
                CssFormatRequest.IndentType.TAB,
                1,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("\n"));
        assertTrue(result.output().contains("\t"));
    }

    @Test
    void testFormatWithDifferentIndentWidths() {
        String input = ".a{.b{c:1}}";
        CssFormatRequest request2 = new CssFormatRequest(
                input,
                CssFormatRequest.IndentType.SPACE,
                2,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolResult result2 = service.format(request2);
        assertTrue(result2.output().contains("\n"));

        CssFormatRequest request4 = new CssFormatRequest(
                input,
                CssFormatRequest.IndentType.SPACE,
                4,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolResult result4 = service.format(request4);
        assertTrue(result4.output().contains("\n"));
    }

    @Test
    void testFormatMediaQuery() {
        String input = "@media (min-width:768px){.container{width:100%}}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@media"));
        assertTrue(result.output().contains(".container"));
        assertTrue(result.output().contains("width: 100%"));
    }

    @Test
    void testFormatSupports() {
        String input = "@supports (display:flex){.flex{display:flex}}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@supports"));
        assertTrue(result.output().contains("display: flex"));
    }

    @Test
    void testFormatKeyframes() {
        String input = "@keyframes fadeIn{from{opacity:0}to{opacity:1}}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@keyframes fadeIn"));
        assertTrue(result.output().contains("from"));
        assertTrue(result.output().contains("to"));
        assertTrue(result.output().contains("opacity: 0"));
        assertTrue(result.output().contains("opacity: 1"));
    }

    @Test
    void testFormatFontFace() {
        String input = "@font-face{font-family:Arial;src:url(a.woff)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@font-face"));
        assertTrue(result.output().contains("font-family: Arial"));
        assertTrue(result.output().contains("src: url(a.woff)"));
    }

    @Test
    void testFormatImport() {
        String input = "@import url('style.css');";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@import"));
    }

    @Test
    void testFormatCharset() {
        String input = "@charset 'UTF-8';";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@charset"));
    }

    @Test
    void testFormatCustomProperties() {
        String input = ":root{--primary:#f00;--secondary:#0f0}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("--primary: #f00"));
        assertTrue(result.output().contains("--secondary: #0f0"));
    }

    @Test
    void testFormatVarFunction() {
        String input = ".card{color:var(--primary)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("var(--primary)"));
    }

    @Test
    void testFormatCalc() {
        String input = ".box{width:calc(100%-20px)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("calc(100% - 20px)"));
    }

    @Test
    void testFormatNestedCalc() {
        String input = ".box{width:calc(100% - 20px + calc(10px * 2))}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("calc("));
        assertTrue(result.output().contains("*"));
    }

    @Test
    void testFormatUrlNoQuotes() {
        String input = ".bg{background:url(img.png)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("url(img.png)"));
    }

    @Test
    void testFormatUrlSingleQuotes() {
        String input = ".bg{background:url('img.png')}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("url('img.png')"));
    }

    @Test
    void testFormatUrlDoubleQuotes() {
        String input = ".bg{background:url(\"img.png\")}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("url(\"img.png\")"));
    }

    @Test
    void testFormatComplexSelector() {
        String input = "div.container > ul.nav li.active a:hover{color:red}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("div.container > ul.nav li.active a:hover"));
    }

    @Test
    void testFormatPseudoClass() {
        String input = "a:hover{color:red}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("a:hover"));
    }

    @Test
    void testFormatPseudoElement() {
        String input = "p::first-line{font-weight:bold}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("p::first-line"));
    }

    @Test
    void testFormatAttributeSelector() {
        String input = "input[type=\"text\"]{border:1px solid #000}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("input[type=\"text\"]"));
    }

    @Test
    void testNullInputThrowsException() {
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullCssStringThrowsException() {
        CssFormatRequest request = CssFormatRequest.withDefaults(null);
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyCssStringThrowsException() {
        CssFormatRequest request = CssFormatRequest.withDefaults("   ");
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooSmall() {
        CssFormatRequest request = new CssFormatRequest(
                "body{}",
                CssFormatRequest.IndentType.SPACE,
                0,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooLarge() {
        CssFormatRequest request = new CssFormatRequest(
                "body{}",
                CssFormatRequest.IndentType.SPACE,
                9,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testValidIndentWidthBoundaries() {
        String css = "body{}";

        CssFormatRequest requestMin = new CssFormatRequest(
                css,
                CssFormatRequest.IndentType.SPACE,
                1,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        assertDoesNotThrow(() -> service.format(requestMin));

        CssFormatRequest requestMax = new CssFormatRequest(
                css,
                CssFormatRequest.IndentType.SPACE,
                8,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        assertDoesNotThrow(() -> service.format(requestMax));
    }

    @Test
    void testNullIndentTypeThrowsException() {
        CssFormatRequest request = new CssFormatRequest(
                "body{}",
                null,
                2,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testNullCommentPolicyThrowsException() {
        CssFormatRequest request = new CssFormatRequest(
                "body{}",
                CssFormatRequest.IndentType.SPACE,
                2,
                null,
                CssFormatRequest.LineWidthPolicy.DISABLED,
                80
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullLineWidthPolicyThrowsException() {
        CssFormatRequest request = new CssFormatRequest(
                "body{}",
                CssFormatRequest.IndentType.SPACE,
                2,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                null,
                80
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testFormatMultipleSelectors() {
        String input = "h1,h2,h3{font-family:Arial}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("h1, h2, h3"));
    }

    @Test
    void testFormatMultipleDeclarations() {
        String input = ".box{width:100px;height:200px;background:red}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("width: 100px;"));
        assertTrue(result.output().contains("height: 200px;"));
        assertTrue(result.output().contains("background: red"));
    }

    @Test
    void testFormatImportant() {
        String input = ".box{color:red!important}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("!important"));
    }

    @Test
    void testFormatRgba() {
        String input = ".box{background:rgba(255,0,0,0.5)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("rgba(255, 0, 0, 0.5)"));
    }

    @Test
    void testFormatHsla() {
        String input = ".box{color:hsla(120,100%,50%,0.8)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("hsla(120, 100%, 50%, 0.8)"));
    }

    @Test
    void testFormatLinearGradient() {
        String input = ".bg{background:linear-gradient(red,blue)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("linear-gradient(red, blue)"));
    }

    @Test
    void testFormatVendorPrefix() {
        String input = ".box{-webkit-transform:rotate(45deg);transform:rotate(45deg)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("-webkit-transform"));
        assertTrue(result.output().contains("transform"));
    }

    @Test
    void testFormatNegativeValues() {
        String input = ".box{margin:-10px;padding:-5em}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("margin: -10px"));
        assertTrue(result.output().contains("padding: -5em"));
    }

    @Test
    void testFormatDecimalValues() {
        String input = ".box{font-size:1.5em;line-height:1.6}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("font-size: 1.5em"));
        assertTrue(result.output().contains("line-height: 1.6"));
    }

    @Test
    void testFormatHexColors() {
        String input = ".box{color:#fff;background:#000000;border:#abcdef}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("#fff"));
        assertTrue(result.output().contains("#000000"));
        assertTrue(result.output().contains("#abcdef"));
    }

    @Test
    void testFormatEmptyBlock() {
        String input = ".empty{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(".empty"));
        assertTrue(result.output().contains("{}"));
    }

    @Test
    void testFormatMultipleBlocks() {
        String input = ".a{c:1}.b{d:2}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(".a"));
        assertTrue(result.output().contains(".b"));
    }

    @Test
    void testFormatWithEscapedString() {
        String input = ".box{content:\"hello\\\"world\"}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("hello\\\"world"));
    }
}
