package com.devtools.jsfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.jsfmt.JsCompressRequest;
import com.devtools.jsfmt.JsFormatRequest;
import com.devtools.jsfmt.JsToolException;
import com.devtools.jsfmt.JsToolResult;
import com.devtools.jsfmt.JsToolService;

class JsToolServiceTest {

    private JsToolService service;

    @BeforeEach
    void setUp() {
        service = new JsToolService();
    }

    @Test
    void testFormatAndCompressWithCommentsAndKeywords() {
        String input = "// regular comment\n/*! MIT License */\nfunction hello(name){let greeting='Hello, '+name+\"!\";if(name==='World'){return greeting+' Welcome!'}else{return greeting}}\n//# sourceMappingURL=app.js.map";

        JsFormatRequest formatRequest = new JsFormatRequest(
                input,
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolResult formatResult = service.format(formatRequest);

        assertNotNull(formatResult);
        assertEquals(JsToolResult.Mode.FORMAT, formatResult.mode());
        assertTrue(formatResult.outputSize() >= formatResult.originalSize());
        assertTrue(formatResult.output().contains("function"), "Should contain function keyword");
        assertTrue(formatResult.output().contains("let"), "Should contain let keyword");
        assertTrue(formatResult.output().contains("if"), "Should contain if keyword");
        assertTrue(formatResult.output().contains("else"), "Should contain else keyword");
        assertTrue(formatResult.output().contains("return"), "Should contain return keyword");
        assertTrue(formatResult.output().contains("/*! MIT License */"), "Should keep license comment");
        assertTrue(formatResult.output().contains("sourceMappingURL"), "Should keep sourceMappingURL comment");
        assertFalse(formatResult.output().contains("// regular comment"), "Should remove regular comment");
        assertTrue(formatResult.output().contains("{"), "Should contain opening braces");
        assertTrue(formatResult.output().contains("}"), "Should contain closing braces");

        JsCompressRequest compressRequest = new JsCompressRequest(
                input,
                JsFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP,
                JsCompressRequest.QuoteStyle.SHORTEST,
                JsCompressRequest.AggressiveOptions.conservative(),
                1024
        );
        JsToolResult compressResult = service.compress(compressRequest);

        assertNotNull(compressResult);
        assertEquals(JsToolResult.Mode.COMPRESS, compressResult.mode());
        assertTrue(compressResult.outputSize() <= compressResult.originalSize(), "Compressed size should be smaller or equal");
        assertTrue(compressResult.output().contains("function"));
        assertTrue(compressResult.output().contains("let"));
        assertTrue(compressResult.output().contains("if"));
        assertTrue(compressResult.output().contains("/*! MIT License */"));
        assertTrue(compressResult.output().contains("sourceMappingURL"));
    }

    @Test
    void testCommentPoliciesAndOperators() {
        String input = "// line comment\n/* block comment */\n/*! MIT */\nvar x=1+2*3/4;var y=x===5;var z=y!==true;";

        JsFormatRequest keepAll = new JsFormatRequest(
                input,
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolResult resultKeepAll = service.format(keepAll);
        assertTrue(resultKeepAll.output().contains("// line comment"), "Should keep line comment in KEEP_ALL");
        assertTrue(resultKeepAll.output().contains("/* block comment */"), "Should keep block comment in KEEP_ALL");
        assertTrue(resultKeepAll.output().contains("/*! MIT */"), "Should keep MIT comment in KEEP_ALL");
        assertTrue(resultKeepAll.output().contains("1 + 2 * 3 / 4"), "Should format operators with spaces");
        assertTrue(resultKeepAll.output().contains("==="), "Should contain strict equality operator");
        assertTrue(resultKeepAll.output().contains("!=="), "Should contain strict inequality operator");

        JsFormatRequest keepLicense = new JsFormatRequest(
                input,
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_LICENSE,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolResult resultLicense = service.format(keepLicense);
        assertFalse(resultLicense.output().contains("// line comment"), "Should remove line comment in KEEP_LICENSE");
        assertFalse(resultLicense.output().contains("/* block comment */"), "Should remove block comment in KEEP_LICENSE");
        assertTrue(resultLicense.output().contains("/*! MIT */"), "Should keep MIT comment in KEEP_LICENSE");

        JsFormatRequest removeAll = new JsFormatRequest(
                input,
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.REMOVE_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolResult resultRemove = service.format(removeAll);
        assertFalse(resultRemove.output().contains("//"), "Should remove all line comments");
        assertFalse(resultRemove.output().contains("/*"), "Should remove all block comments");
    }

    @Test
    void testErrorConditions() {
        JsFormatRequest nullRequest = new JsFormatRequest(
                null,
                null, 0, null, null, false, 0
        );
        JsToolException e1 = assertThrows(JsToolException.class, () -> service.format(nullRequest));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        JsFormatRequest emptyRequest = new JsFormatRequest(
                "   \n\t  ",
                null, 0, null, null, false, 0
        );
        JsToolException e2 = assertThrows(JsToolException.class, () -> service.format(emptyRequest));
        assertEquals("EMPTY_INPUT", e2.getErrorCode());

        JsFormatRequest invalidIndent = new JsFormatRequest(
                "var x = 1;",
                JsFormatRequest.IndentType.SPACE,
                0,
                JsFormatRequest.CommentPolicy.KEEP_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolException e3 = assertThrows(JsToolException.class, () -> service.format(invalidIndent));
        assertEquals("INVALID_INDENT", e3.getErrorCode());

        StringBuilder largeJs = new StringBuilder();
        for (int i = 0; i < 500; i++) {
            largeJs.append("var x=1;");
        }
        JsFormatRequest tooLarge = new JsFormatRequest(
                largeJs.toString(),
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1
        );
        JsToolException e4 = assertThrows(JsToolException.class, () -> service.format(tooLarge));
        assertEquals("INPUT_TOO_LARGE", e4.getErrorCode());

        JsFormatRequest unterminatedString = new JsFormatRequest(
                "var x = \"this string never ends",
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolException e5 = assertThrows(JsToolException.class, () -> service.format(unterminatedString));
        assertEquals("TRUNCATED_INPUT", e5.getErrorCode());

        JsFormatRequest unterminatedComment = new JsFormatRequest(
                "var x = 1; /* this comment never ends ",
                JsFormatRequest.IndentType.SPACE,
                2,
                JsFormatRequest.CommentPolicy.KEEP_ALL,
                JsFormatRequest.QuoteStyle.PRESERVE,
                false,
                1024
        );
        JsToolException e6 = assertThrows(JsToolException.class, () -> service.format(unterminatedComment));
        assertEquals("TRUNCATED_INPUT", e6.getErrorCode());
    }
}
