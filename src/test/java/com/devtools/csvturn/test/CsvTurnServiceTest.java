package com.devtools.csvturn.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.csvturn.CsvTurnException;
import com.devtools.csvturn.CsvTurnRequest;
import com.devtools.csvturn.CsvTurnResult;
import com.devtools.csvturn.CsvTurnService;
import com.devtools.csvturn.InputFormat;
import com.devtools.csvturn.IrregularColumnPolicy;
import com.devtools.csvturn.OutputFormat;

class CsvTurnServiceTest {

    private CsvTurnService service;

    @BeforeEach
    void setUp() {
        service = new CsvTurnService();
    }

    @Test
    void testCsvToMarkdownBasic() {
        String csv = "Name,Age,City\nAlice,30,New York\nBob,25,Los Angeles";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.MARKDOWN_TABLE
        );

        CsvTurnResult result = service.transform(request);

        assertTrue(result.outputText().contains("| Name  | Age | City        |"));
        assertTrue(result.outputText().contains("| Alice | 30  | New York    |"));
        assertTrue(result.outputText().contains("| Bob   | 25  | Los Angeles |"));
        assertEquals(3L, result.rowCount());
        assertEquals(3L, result.columnCount());
    }

    @Test
    void testTransposeBasic() {
        String csv = "A,B,C\n1,2,3\n4,5,6";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV,
                true,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvTurnResult result = service.transform(request);

        String output = result.outputText();
        assertTrue(output.startsWith("A,1,4"));
        assertTrue(output.contains("B,2,5"));
        assertTrue(output.contains("C,3,6"));
        assertEquals(3L, result.rowCount());
        assertEquals(3L, result.columnCount());
        assertTrue(result.transposed());
    }

    @Test
    void testQuotedFieldWithNewline() {
        String csv = "Name,Description\nJohn,\"Line1\nLine2\"";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnResult result = service.transform(request);

        assertEquals(2L, result.rowCount());
        assertEquals(2L, result.columnCount());
        assertTrue(result.outputText().contains("\"Line1\nLine2\""));
    }

    @Test
    void testEscapedQuotes() {
        String csv = "Name,Note\nAlice,\"He said \"\"Hello\"\"\"";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnResult result = service.transform(request);

        assertTrue(result.outputText().contains("\"He said \"\"Hello\"\"\""));
    }

    @Test
    void testUnterminatedQuoteError() {
        String csv = "Name,Value\nAlice,\"unterminated";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });

        assertEquals("UNTERMINATED_QUOTE", exception.getErrorCode());
    }

    @Test
    void testColumnMismatchError() {
        String csv = "A,B,C\n1,2\n3,4,5";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });

        assertEquals("COLUMN_MISMATCH", exception.getErrorCode());
    }

    @Test
    void testInputTooLargeError() {
        String csv = "A,B\n1,2";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                null,
                1,
                null,
                null,
                null
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });

        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testIrregularColumnPadPolicy() {
        String csv = "A,B,C\n1\n2,3,4,5";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                IrregularColumnPolicy.PAD_WITH_EMPTY,
                null,
                null,
                null,
                null
        );

        CsvTurnResult result = service.transform(request);

        assertEquals(3L, result.rowCount());
        assertEquals(4L, result.columnCount());
    }

    @Test
    void testIrregularColumnTruncatePolicy() {
        String csv = "A,B,C\n1\n2,3,4,5";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                IrregularColumnPolicy.TRUNCATE_TO_SHORTEST,
                null,
                null,
                null,
                null
        );

        CsvTurnResult result = service.transform(request);

        assertEquals(3L, result.rowCount());
        assertEquals(1L, result.columnCount());
    }

    @Test
    void testWhitespaceSeparatedInput() {
        String text = "Name   Age  City\nAlice  30   NY";

        CsvTurnRequest request = new CsvTurnRequest(
                text,
                InputFormat.WHITESPACE_SEPARATED,
                OutputFormat.CSV
        );

        CsvTurnResult result = service.transform(request);

        assertTrue(result.outputText().contains("Name,Age,City"));
        assertTrue(result.outputText().contains("Alice,30,NY"));
        assertEquals(2L, result.rowCount());
        assertEquals(3L, result.columnCount());
    }

    @Test
    void testFixedWidthAlignedInput() {
        String text = "Name  Age  City\nAlice  30  New York\nBob    25  LA";

        CsvTurnRequest request = new CsvTurnRequest(
                text,
                InputFormat.FIXED_WIDTH_ALIGNED,
                OutputFormat.CSV
        );

        CsvTurnResult result = service.transform(request);

        assertEquals(3L, result.rowCount());
    }

    @Test
    void testTsvInput() {
        String tsv = "Name\tAge\tCity\nAlice\t30\tNY";

        CsvTurnRequest request = new CsvTurnRequest(
                tsv,
                InputFormat.TSV,
                OutputFormat.CSV
        );

        CsvTurnResult result = service.transform(request);

        assertTrue(result.outputText().contains("Name,Age,City"));
        assertTrue(result.outputText().contains("Alice,30,NY"));
    }

    @Test
    void testFixedWidthOutput() {
        String csv = "Name,Age\nAlice,30\nBob,25";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.FIXED_WIDTH_ALIGNED
        );

        CsvTurnResult result = service.transform(request);

        assertTrue(result.outputText().contains("Name"));
        assertTrue(result.outputText().contains("Alice"));
        assertTrue(result.outputText().contains("Bob"));
        assertTrue(result.outputText().contains("Age"));
        assertEquals(3L, result.rowCount());
        assertEquals(2L, result.columnCount());
    }

    @Test
    void testNullInputError() {
        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(null);
        });
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullInputTextError() {
        CsvTurnRequest request = new CsvTurnRequest(
                null,
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyInputError() {
        CsvTurnRequest request = new CsvTurnRequest(
                "",
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testOutputDeterminism() {
        String csv = "A,B\n1,2";

        CsvTurnRequest request = new CsvTurnRequest(
                csv,
                InputFormat.CSV,
                OutputFormat.CSV
        );

        CsvTurnResult r1 = service.transform(request);
        CsvTurnResult r2 = service.transform(request);

        assertEquals(r1.outputText(), r2.outputText());
    }

    @Test
    void testRowsTooManyError() {
        StringBuilder sb = new StringBuilder();
        sb.append("A,B\n");
        for (int i = 0; i < 6; i++) {
            sb.append(i).append(",").append(i * 2).append("\n");
        }

        CsvTurnRequest request = new CsvTurnRequest(
                sb.toString(),
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                null,
                null,
                null,
                5,
                null
        );

        CsvTurnException exception = assertThrows(CsvTurnException.class, () -> {
            service.transform(request);
        });

        assertEquals("ROWS_TOO_MANY", exception.getErrorCode());
    }
}
