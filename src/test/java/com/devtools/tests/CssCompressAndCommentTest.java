package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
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

class CssCompressAndCommentTest {

    private CssToolService service;

    @BeforeEach
    void setUp() {
        service = new CssToolService();
    }

    @Test
    void testCompressBasic() {
        String formatted = """
                body {
                  color: red;
                  margin: 0;
                }
                """;
        CssCompressRequest request = CssCompressRequest.withDefaults(formatted);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("\n"));
        assertTrue(result.output().contains("body{"));
        assertTrue(result.output().contains("color:red"));
        assertTrue(result.output().contains("margin:0"));
    }

    @Test
    void testCompressWhitespace() {
        String input = "body   {   color:   red   ;   }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("  "));
        assertTrue(result.output().contains("body{"));
    }

    @Test
    void testCompressConservativePreservesValues() {
        String input = ".box{color:#ffffff;margin:0px;font-size:1.0em}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("#ffffff"));
        assertTrue(result.output().contains("0px"));
        assertTrue(result.output().contains("1.0em"));
    }

    @Test
    void testAggressiveShortenHex() {
        String input = ".box{color:#ffffff;background:#000000}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                new CssCompressRequest.AggressiveOptions(false, false, false, true, false)
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("#fff"));
        assertTrue(result.output().contains("#000"));
    }

    @Test
    void testAggressiveOmitZeroUnits() {
        String input = ".box{margin:0px;padding:0%;width:0}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                new CssCompressRequest.AggressiveOptions(false, true, false, false, false)
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("margin:0"));
        assertTrue(result.output().contains("padding:0"));
    }

    @Test
    void testAggressiveRemoveTrailingZeros() {
        String input = ".box{font-size:1.000em;line-height:2.50}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                new CssCompressRequest.AggressiveOptions(false, false, true, false, false)
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("1em"));
        assertTrue(result.output().contains("2.5"));
    }

    @Test
    void testAggressiveAllEnabled() {
        String input = ".box{color:#ffffff;margin:0px;font-size:1.0em}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssCompressRequest.AggressiveOptions.allEnabled()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("#fff"));
        assertTrue(result.output().contains("margin:0"));
        assertTrue(result.output().contains("1em"));
    }

    @Test
    void testCommentPolicyRemoveAll() {
        String input = "/*! MIT */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.REMOVE_ALL,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("/*"));
        assertFalse(result.output().contains("MIT"));
        assertFalse(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCommentPolicyKeepLicense() {
        String input = "/*! MIT License */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("MIT License"));
        assertFalse(result.output().contains("regular"));
        assertFalse(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCommentPolicyKeepSourcemap() {
        String input = "/*! MIT */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_SOURCEMAP,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("MIT"));
        assertFalse(result.output().contains("regular"));
        assertTrue(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCommentPolicyKeepLicenseAndSourcemap() {
        String input = "/*! MIT */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("MIT"));
        assertFalse(result.output().contains("regular"));
        assertTrue(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCommentPolicyKeepAll() {
        String input = "/*! MIT */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("MIT"));
        assertTrue(result.output().contains("regular"));
        assertTrue(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testLicenseCommentWithBang() {
        String input = "/*! This is important */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("This is important"));
    }

    @Test
    void testLicenseCommentWithCopyrightKeyword() {
        String input = "/* Copyright 2024 */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("Copyright 2024"));
    }

    @Test
    void testLicenseCommentWithMitKeyword() {
        String input = "/* MIT License */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("MIT License"));
    }

    @Test
    void testLicenseCommentWithGplKeyword() {
        String input = "/* GPL v3 */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("GPL v3"));
    }

    @Test
    void testLicenseCommentWithApacheKeyword() {
        String input = "/* Apache 2.0 */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("Apache 2.0"));
    }

    @Test
    void testLicenseCommentWithBsdKeyword() {
        String input = "/* BSD License */ body{}";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_LICENSE,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("BSD License"));
    }

    @Test
    void testSourcemapCommentWithHash() {
        String input = "body{} /*# sourceMappingURL=style.css.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_SOURCEMAP,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("sourceMappingURL=style.css.map"));
    }

    @Test
    void testSourcemapCommentWithoutHash() {
        String input = "body{} /* sourceMappingURL=style.css.map */";
        CssCompressRequest request = new CssCompressRequest(
                input,
                CssFormatRequest.CommentPolicy.KEEP_SOURCEMAP,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("sourceMappingURL=style.css.map"));
    }

    @Test
    void testDefaultCommentPolicy() {
        String input = "/*! License */ body{color:red} /* regular */ /*# sourceMappingURL=a.map */";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("License"));
        assertFalse(result.output().contains("regular"));
        assertTrue(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCompressNullInput() {
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressNullCssString() {
        CssCompressRequest request = CssCompressRequest.withDefaults(null);
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressEmptyInput() {
        CssCompressRequest request = CssCompressRequest.withDefaults("   \t\n  ");
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(request));
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressNullCommentPolicy() {
        CssCompressRequest request = new CssCompressRequest(
                "body{}",
                null,
                CssCompressRequest.AggressiveOptions.conservative()
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressNullAggressiveOptions() {
        CssCompressRequest request = new CssCompressRequest(
                "body{}",
                CssFormatRequest.CommentPolicy.KEEP_ALL,
                null
        );
        CssToolException exception = assertThrows(CssToolException.class, () -> service.compress(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressMediaQuery() {
        String input = "@media (min-width:768px) { .container { width: 100%; } }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("\n"));
        assertTrue(result.output().contains("@media(min-width:768px)"));
    }

    @Test
    void testCompressKeyframes() {
        String input = "@keyframes fade { from { opacity: 0 } to { opacity: 1 } }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("\n"));
        assertTrue(result.output().contains("@keyframes fade"));
        assertTrue(result.output().contains("opacity:0"));
        assertTrue(result.output().contains("opacity:1"));
    }

    @Test
    void testCompressCalc() {
        String input = ".box { width: calc(100% - 20px) }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("calc(100% - 20px)"));
    }

    @Test
    void testCompressUrl() {
        String input = ".bg { background: url('image.png') }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("url('image.png')"));
    }

    @Test
    void testCompressMultipleRules() {
        String input = ".a { color: red } .b { color: blue }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains(".a{"));
        assertTrue(result.output().contains(".b{"));
    }

    @Test
    void testCompressImportant() {
        String input = ".box { color: red !important }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertTrue(result.output().contains("!important"));
    }

    @Test
    void testAggressiveOptionsDefaultConservative() {
        CssCompressRequest request = CssCompressRequest.withDefaults("body{}");
        assertFalse(request.aggressiveOptions().shortenColors());
        assertFalse(request.aggressiveOptions().omitZeroUnits());
        assertFalse(request.aggressiveOptions().removeTrailingZeros());
        assertFalse(request.aggressiveOptions().shortenHex());
        assertFalse(request.aggressiveOptions().mergeDeclarations());
    }

    @Test
    void testAggressiveOptionsAllEnabled() {
        CssCompressRequest.AggressiveOptions options = CssCompressRequest.AggressiveOptions.allEnabled();
        assertTrue(options.shortenColors());
        assertTrue(options.omitZeroUnits());
        assertTrue(options.removeTrailingZeros());
        assertTrue(options.shortenHex());
        assertTrue(options.mergeDeclarations());
    }

    @Test
    void testFormatKeepLicenseComment() {
        String input = "/*! MIT */ body{}";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("MIT"));
    }

    @Test
    void testFormatKeepSourcemapComment() {
        String input = "body{} /*# sourceMappingURL=a.map */";
        CssFormatRequest request = CssFormatRequest.withDefaults(input);
        CssToolResult result = service.format(request);
        assertTrue(result.output().contains("sourceMappingURL"));
    }

    @Test
    void testCompressRemovesTrailingSemicolon() {
        String input = ".box { color: red; }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains(";}"));
    }

    @Test
    void testCompressRemovesDoubleSemicolon() {
        String input = ".box { color: red;; margin: 0;; }";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains(";;"));
    }

    @Test
    void testNonLicenseCommentRemovedByDefault() {
        String input = "body{color:red} /* this is a regular comment */ .box{}";
        CssCompressRequest request = CssCompressRequest.withDefaults(input);
        CssToolResult result = service.compress(request);
        assertFalse(result.output().contains("regular comment"));
    }
}
