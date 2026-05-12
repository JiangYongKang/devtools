package com.devtools.envkv.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.envkv.EnvKvDuplicateInfo;
import com.devtools.envkv.EnvKvEntry;
import com.devtools.envkv.EnvKvException;
import com.devtools.envkv.EnvKvParseRequest;
import com.devtools.envkv.EnvKvParseResult;
import com.devtools.envkv.EnvKvService;

class EnvKvServiceTest {

    private final EnvKvService service = new EnvKvService();

    @Test
    void testBasicParseSuccess() {
        String content = """
                DB_HOST=localhost
                DB_PORT=5432
                DB_NAME=myapp
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertNotNull(result);
        assertEquals(3, result.entries().size());
        assertEquals(0, result.duplicates().size());

        EnvKvEntry entry1 = result.entries().get(0);
        assertEquals("DB_HOST", entry1.key());
        assertEquals("localhost", entry1.value());
        assertEquals(1, entry1.firstLineNumber());
        assertFalse(entry1.hasQuotes());
    }

    @Test
    void testParseWithQuotes() {
        String content = """
                SINGLE_QUOTED='single value'
                DOUBLE_QUOTED="double value"
                MIXED=no quotes
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(3, result.entries().size());

        EnvKvEntry single = result.entries().get(0);
        assertEquals("SINGLE_QUOTED", single.key());
        assertEquals("single value", single.value());
        assertTrue(single.hasQuotes());
        assertEquals("SINGLE", single.quoteType());

        EnvKvEntry doubleQuoted = result.entries().get(1);
        assertEquals("DOUBLE_QUOTED", doubleQuoted.key());
        assertEquals("double value", doubleQuoted.value());
        assertTrue(doubleQuoted.hasQuotes());
        assertEquals("DOUBLE", doubleQuoted.quoteType());
    }

    @Test
    void testParseWithComments() {
        String content = """
                # This is a comment
                KEY1=value1
                # Another comment
                KEY2=value2
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals(2, result.commentLines());
        assertEquals(2, result.ignoredComments().size());
        assertTrue(result.ignoredComments().get(0).startsWith("#"));
    }

    @Test
    void testParseWithEmptyLines() {
        String content = """
                KEY1=value1

                KEY2=value2

                KEY3=value3
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(3, result.entries().size());
        assertEquals(2, result.emptyLines());
    }

    @Test
    void testExportPrefixStripping() {
        String content = """
                export EXPORTED_VAR=value1
                NOT_EXPORTED=value2
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(
                content,
                true,
                null,
                null,
                null,
                null
        );
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals("EXPORTED_VAR", result.entries().get(0).key());
        assertEquals("value1", result.entries().get(0).value());
        assertEquals("NOT_EXPORTED", result.entries().get(1).key());
    }

    @Test
    void testEscapeSequencesInDoubleQuotes() {
        String content = """
                ESCAPED_NEWLINE="line1\\nline2"
                ESCAPED_TAB="col1\\tcol2"
                ESCAPED_QUOTE="quoted \\"value\\""
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(3, result.entries().size());
        assertTrue(result.entries().get(0).value().contains("\n"));
        assertTrue(result.entries().get(1).value().contains("\t"));
        assertTrue(result.entries().get(2).value().contains("\""));
    }

    @Test
    void testDuplicateKeys() {
        String content = """
                DUP_KEY=first
                DUP_KEY=second
                DUP_KEY=third
                NORMAL_KEY=normal
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals(1, result.duplicates().size());

        EnvKvEntry first = result.entries().get(0);
        assertEquals("DUP_KEY", first.key());
        assertEquals("first", first.value());

        EnvKvDuplicateInfo dup = result.duplicates().get(0);
        assertEquals("DUP_KEY", dup.key());
        assertEquals(1, dup.firstLineNumber());
        assertEquals(2, dup.duplicateLineNumbers().get(0));
        assertEquals(3, dup.duplicateLineNumbers().get(1));
        assertEquals(3, dup.totalOccurrences());
    }

    @Test
    void testKeyOrderPreserved() {
        String content = """
                THIRD=3
                FIRST=1
                SECOND=2
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(3, result.entries().size());
        assertEquals("THIRD", result.entries().get(0).key());
        assertEquals("FIRST", result.entries().get(1).key());
        assertEquals("SECOND", result.entries().get(2).key());
    }

    @Test
    void testNullInputThrowsException() {
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(new EnvKvParseRequest(null)));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidKeyThrowsException() {
        String content = "invalid-key@char=value";
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testMissingEqualsThrowsException() {
        String content = "NO_EQUALS_SIGN";
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("INVALID_LINE", exception.getErrorCode());
    }

    @Test
    void testLineTooLongThrowsException() {
        String longValue = "a".repeat(5000);
        String content = "LONG_KEY=" + longValue;
        EnvKvParseRequest request = new EnvKvParseRequest(
                content,
                null,
                null,
                100,
                null,
                null
        );
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("LINE_TOO_LONG", exception.getErrorCode());
        assertEquals(1, exception.getLineNumber());
    }

    @Test
    void testTooManyLinesThrowsException() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            sb.append("KEY").append(i).append("=value").append(i).append("\n");
        }
        EnvKvParseRequest request = new EnvKvParseRequest(
                sb.toString(),
                null,
                null,
                null,
                10,
                null
        );
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("TOO_MANY_LINES", exception.getErrorCode());
    }

    @Test
    void testInputTooLargeThrowsException() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            sb.append("KEY=value\n");
        }
        EnvKvParseRequest request = new EnvKvParseRequest(
                sb.toString(),
                null,
                null,
                null,
                null,
                1
        );
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testBomSkipping() {
        String content = "\uFEFFBOM_KEY=value";
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(1, result.entries().size());
        assertEquals("BOM_KEY", result.entries().get(0).key());
    }

    @Test
    void testCustomCommentPrefix() {
        String content = """
                ; This is a comment with custom prefix
                KEY1=value1
                KEY2=value2
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(
                content,
                null,
                ";",
                null,
                null,
                null
        );
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals(1, result.commentLines());
    }

    @Test
    void testUnterminatedQuoteThrowsException() {
        String content = "UNTERMINATED=\"missing closing quote";
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        
        EnvKvException exception = assertThrows(EnvKvException.class, () -> service.parse(request));
        assertEquals("UNTERMINATED_QUOTE", exception.getErrorCode());
    }

    @Test
    void testValueWithInlineComment() {
        String content = """
                KEY=value # this is an inline comment
                ANOTHER="quoted # value"
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals("value", result.entries().get(0).value());
        assertEquals("quoted # value", result.entries().get(1).value());
    }

    @Test
    void testEmptyValue() {
        String content = """
                EMPTY=
                ALSO_EMPTY=""
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(2, result.entries().size());
        assertEquals("", result.entries().get(0).value());
        assertEquals("", result.entries().get(1).value());
    }

    @Test
    void testValidKeyCharacters() {
        String content = """
                underscored_key=value1
                with.dots=value2
                with-dashes=value3
                WITH_UPPERCASE=value4
                with123numbers=value5
                """;
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        EnvKvParseResult result = service.parse(request);

        assertEquals(5, result.entries().size());
    }

    @Test
    void testDeterministicOutput() {
        String content = """
                KEY1=value1
                KEY2=value2
                KEY1=duplicate
                KEY3=value3
                """;
        
        EnvKvParseRequest request = new EnvKvParseRequest(content);
        
        EnvKvParseResult result1 = service.parse(request);
        EnvKvParseResult result2 = service.parse(request);

        assertEquals(result1.entries().size(), result2.entries().size());
        assertEquals(result1.duplicates().size(), result2.duplicates().size());
        
        for (int i = 0; i < result1.entries().size(); i++) {
            assertEquals(result1.entries().get(i).key(), result2.entries().get(i).key());
            assertEquals(result1.entries().get(i).value(), result2.entries().get(i).value());
        }
    }
}
