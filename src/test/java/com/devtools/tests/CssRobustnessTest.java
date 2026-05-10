package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.css.CssCompressRequest;
import com.devtools.css.CssFormatRequest;
import com.devtools.css.CssToolException;
import com.devtools.css.CssToolResult;
import com.devtools.css.CssToolService;

class CssRobustnessTest {

    private CssToolService service;

    @BeforeEach
    void setUp() {
        service = new CssToolService();
    }

    @Test
    void testLargeInputWithinLimit() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            sb.append(".rule" + i + "{color:red;}");
        }
        String input = sb.toString();
        assertTrue(input.length() < 1024 * 1024);

        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertFalse(result.output().isEmpty());
    }

    @Test
    void testInputTooLarge() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100000; i++) {
            sb.append(".a{color:red;}");
        }
        String input = sb.toString();
        assertTrue(input.length() > 1024 * 1024);

        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolException exception = assertThrows(CssToolException.class, () -> service.format(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testCompressInputTooLarge() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100000; i++) {
            sb.append(".a{color:red;}");
        }
        String input = sb.toString();

        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testNestedCalc() {
        String input = ".box{width:calc(100% - 20px + calc(10px * 2) - calc(5% / 2)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("calc("));
    }

    @Test
    void testNestedFunctions() {
        String input = ".box{transform:rotate(calc(45deg + 15deg))}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("rotate("));
        assertTrue(result.output().contains("calc("));
    }

    @Test
    void testComplexSelectors() {
        String input = "div#id.class[attr=\"value\"].pseudo::before{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("div#id.class[attr=\"value\"].pseudo::before"));
    }

    @Test
    void testMultipleSelectors() {
        String input = "h1,h2,h3,h4,h5,h6{margin:0}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("h1, h2, h3, h4, h5, h6"));
    }

    @Test
    void testAttributeSelectorWithVariousOperators() {
        String input = "a[href^=\"https\"][href$=\".com\"][href*=\"example\"][class~=\"active\"][lang|=\"en\"]{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("href^=\"https\""));
        assertTrue(result.output().contains("href$=\".com\""));
        assertTrue(result.output().contains("href*=\"example\""));
    }

    @Test
    void testPseudoClasses() {
        String input = "a:hover,a:link,a:visited,a:active,a:focus{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(":hover"));
        assertTrue(result.output().contains(":link"));
        assertTrue(result.output().contains(":visited"));
    }

    @Test
    void testPseudoElements() {
        String input = "p::first-line,p::first-letter,li::marker,div::before,div::after{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("::first-line"));
        assertTrue(result.output().contains("::before"));
        assertTrue(result.output().contains("::after"));
    }

    @Test
    void testEmptyBlock() {
        String input = ".empty{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(".empty"));
        assertTrue(result.output().contains("{}"));
    }

    @Test
    void testEmptyMediaQuery() {
        String input = "@media screen{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@media screen"));
    }

    @Test
    void testVendorPrefixes() {
        String input = ".box{-webkit-transform:rotate(45deg);-moz-transform:rotate(45deg);-o-transform:rotate(45deg);transform:rotate(45deg)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("-webkit-transform"));
        assertTrue(result.output().contains("-moz-transform"));
        assertTrue(result.output().contains("-o-transform"));
        assertTrue(result.output().contains("transform"));
    }

    @Test
    void testGradients() {
        String input = ".bg{background:linear-gradient(180deg,red,blue);background:radial-gradient(circle,red,yellow,blue)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("linear-gradient"));
        assertTrue(result.output().contains("radial-gradient"));
    }

    @Test
    void testRgbaAndHsla() {
        String input = ".box{background:rgba(255,0,0,0.5);color:hsla(120,100%,50%,0.8)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("rgba("));
        assertTrue(result.output().contains("hsla("));
    }

    @Test
    void testMultipleBackgrounds() {
        String input = ".bg{background:url(a.png),url(b.png),linear-gradient(red,blue)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("url(a.png)"));
        assertTrue(result.output().contains("url(b.png)"));
    }

    @Test
    void testBoxShadow() {
        String input = ".box{box-shadow:10px 10px 5px #000,inset 0 0 10px rgba(0,0,0,0.5)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("box-shadow"));
    }

    @Test
    void testNegativeValues() {
        String input = ".box{margin:-10px -20px -30px -40px;top:-5em;left:-10%}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("-10px"));
        assertTrue(result.output().contains("-5em"));
        assertTrue(result.output().contains("-10%"));
    }

    @Test
    void testDecimalValues() {
        String input = ".box{font-size:0.8em;line-height:1.5;opacity:0.5}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("0.8em"));
        assertTrue(result.output().contains("1.5"));
        assertTrue(result.output().contains("0.5"));
    }

    @Test
    void testHexColors() {
        String input = ".box{color:#fff;background:#000000;border:#abcdef;outline:#123456}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("#fff"));
        assertTrue(result.output().contains("#000000"));
        assertTrue(result.output().contains("#abcdef"));
    }

    @Test
    void testFormatIdempotency() {
        String input = "body { color: red; margin: 0; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result1 = service.format(request);
        CssToolResult result2 = service.format(CssFormatRequest.withDefaults(result1.output()));
        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testCompressIdempotency() {
        String input = "body { color: red; margin: 0; }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result1 = service.compress(request);
        CssToolResult result2 = service.compress(CssCompressRequest.withDefaults(result1.output()));
        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testComplexMediaQuery() {
        String input = "@media only screen and (min-width: 768px) and (max-width: 1024px), print { .container { width: 100%; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@media"));
        assertTrue(result.output().contains("only screen"));
        assertTrue(result.output().contains("and"));
    }

    @Test
    void testKeyframesWithPercentages() {
        String input = "@keyframes slide { 0% { left: 0; } 50% { left: 50%; } 100% { left: 100%; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("0%"));
        assertTrue(result.output().contains("50%"));
        assertTrue(result.output().contains("100%"));
    }

    @Test
    void testFontFace() {
        String input = "@font-face { font-family: 'MyFont'; src: url('myfont.woff2') format('woff2'), url('myfont.woff') format('woff'); font-weight: bold; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@font-face"));
        assertTrue(result.output().contains("font-family"));
        assertTrue(result.output().contains("src"));
    }

    @Test
    void testSupports() {
        String input = "@supports (display: grid) { .grid { display: grid; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@supports"));
        assertTrue(result.output().contains("display: grid"));
    }

    @Test
    void testDocument() {
        String input = "@document url(http://example.com) { body { background: yellow; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@document"));
    }

    @Test
    void testCounterStyles() {
        String input = "@counter-style decimal { system: extends decimal; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@counter-style"));
    }

    @Test
    void testNamespace() {
        String input = "@namespace url(http://www.w3.org/1999/xhtml);";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@namespace"));
    }

    @Test
    void testPage() {
        String input = "@page :first { margin: 2cm; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@page"));
    }

    @Test
    void testCustomPropertiesAndVar() {
        String input = ":root { --primary: #ff0000; --secondary: #00ff00; } .box { color: var(--primary); background: var(--secondary); }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("--primary"));
        assertTrue(result.output().contains("--secondary"));
        assertTrue(result.output().contains("var(--primary)"));
        assertTrue(result.output().contains("var(--secondary)"));
    }

    @Test
    void testCalcWithVariousOperators() {
        String input = ".box{width:calc(100% - 20px);height:calc(50% + 10px);top:calc(100px * 2);left:calc(100px / 2)}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("calc(100% - 20px)"));
        assertTrue(result.output().contains("calc(50% + 10px)"));
    }

    @Test
    void testUrlWithVariousQuotes() {
        String input = ".a{background:url(a.png)}.b{background:url('b.png')}.c{background:url(\"c.png\")}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("url(a.png)"));
        assertTrue(result.output().contains("url('b.png')"));
        assertTrue(result.output().contains("url(\"c.png\")"));
    }

    @Test
    void testImportant() {
        String input = ".box{color:red!important;margin:0!important;padding:10px}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("!important"));
    }

    @Test
    void testCombinators() {
        String input = "div > p, div + p, div ~ p, div p {}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(">"));
        assertTrue(result.output().contains("~"));
    }

    @Test
    void testUnicodeRange() {
        String input = "@media (width >= 500px) and (width <= 1000px) {}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains(">="));
        assertTrue(result.output().contains("<="));
    }

    @Test
    void testContainer() {
        String input = "@container (min-width: 500px) { .box { width: 100%; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@container"));
    }

    @Test
    void testLayer() {
        String input = "@layer utilities { .box { margin: 0; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@layer"));
    }

    @Test
    void testStartingStyle() {
        String input = "@starting-style { .box { opacity: 0; } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@starting-style"));
    }

    @Test
    void testProperty() {
        String input = "@property --custom { syntax: '<color>'; initial-value: #000; inherits: false; }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@property"));
    }

    @Test
    void testComplexNesting() {
        String input = "@media screen { @supports (display:flex) { .flex { display: flex; @media (min-width: 768px) { .child { color: red; } } } }";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("@media screen"));
        assertTrue(result.output().contains("@supports"));
        assertTrue(result.output().contains("display: flex"));
    }

    @Test
    @SuppressWarnings("deprecation")
    void testFormatAndCompressRoundTrip() {
        String original = "body { color: red; margin: 0; }";
        CssFormatRequest formatReq = CssFormatRequest.withDefaults(original);
        CssToolResult formatted = service.format(formatReq);

        CssCompressRequest compressReq = CssCompressRequest.withDefaults(formatted.output());
        CssToolResult compressed = service.compress(compressReq);

        assertFalse(compressed.output().contains("\n"));
        assertTrue(compressed.output().contains("body{"));
    }
}
