package com.devtools.csvimport.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.csvimport.ColumnConstraint;
import com.devtools.csvimport.CrossColumnRule;
import com.devtools.csvimport.CsvImportException;
import com.devtools.csvimport.CsvImportRequest;
import com.devtools.csvimport.CsvImportService;
import com.devtools.csvimport.CsvImportValidationResult;
import com.devtools.csvimport.StreamingCsvScanner;
import com.devtools.csvimport.ViolationAggregator;
import com.devtools.csvimport.ViolationItem;

class CsvImportServiceCoreTest {

    private final CsvImportService service = new CsvImportService();

    @Test
    void testMultiColumnSuccessValidation() {
        String csv = "Name,Age,Email\nAlice,30,alice@example.com\nBob,25,bob@example.com";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(
                ColumnConstraint.notBlank("Name"),
                ColumnConstraint.positiveInteger("Age"),
                ColumnConstraint.email("Email")
        );

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                100,
                10,
                1000,
                100000,
                constraints,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportValidationResult result = service.validate(request);

        assertTrue(result.allValid());
        assertEquals(2, result.totalLogicalRows());
        assertEquals(2, result.validRows());
        assertEquals(0, result.invalidRows());
        assertEquals(0, result.totalViolations());
        assertTrue(result.violations().isEmpty());
    }

    @Test
    void testMultiColumnViolationsAggregation() {
        String csv = "Name,Age,Email\nAlice,,invalid-email\n,25,bob@example.com\nCharlie,30,charlie@example.com";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(
                ColumnConstraint.notBlank("Name"),
                ColumnConstraint.positiveInteger("Age"),
                ColumnConstraint.email("Email")
        );

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                100,
                10,
                1000,
                100000,
                constraints,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportValidationResult result = service.validate(request);

        assertFalse(result.allValid());
        assertEquals(3, result.totalLogicalRows());
        assertEquals(1, result.validRows());
        assertEquals(2, result.invalidRows());
        assertEquals(3, result.totalViolations());
        assertEquals(3, result.violations().size());
    }

    @Test
    void testCrossColumnRuleFailure() {
        String csv = "Start,End\n2024-01-10,2024-01-05\n2024-01-01,2024-01-10";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<CrossColumnRule> rules = List.of(
                new CrossColumnRule(
                        "end_after_start",
                        List.of("End"),
                        List.of("Start"),
                        "End > Start",
                        "END_BEFORE_START",
                        "End date must be after start date",
                        null,
                        1,
                        false
                )
        );

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                100,
                10,
                1000,
                100000,
                null,
                rules,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportValidationResult result = service.validate(request);

        assertFalse(result.allValid());
        assertEquals(2, result.totalLogicalRows());
        assertEquals(1, result.validRows());
        assertEquals(1, result.invalidRows());
        assertEquals(1, result.totalViolations());

        ViolationItem violation = result.violations().get(0);
        assertEquals(2, violation.physicalRowNumber());
        assertEquals("end_after_start", violation.ruleId());
        assertEquals("END_BEFORE_START", violation.errorCode());
    }

    @Test
    void testRuleGraphCycle() {
        List<CrossColumnRule> rules = List.of(
                new CrossColumnRule(
                        "rule_a",
                        List.of("B"),
                        List.of("A"),
                        "B > 0",
                        "ERR_B",
                        null,
                        null,
                        1,
                        false
                ),
                new CrossColumnRule(
                        "rule_b",
                        List.of("A"),
                        List.of("B"),
                        "A > 0",
                        "ERR_A",
                        null,
                        null,
                        2,
                        false
                )
        );

        String csv = "A,B\n1,2";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                100,
                10,
                1000,
                100000,
                null,
                rules,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportException exception = assertThrows(CsvImportException.class, () -> service.validate(request));
        assertEquals("RULE_GRAPH_CYCLE", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("cycle"));
    }

    @Test
    void testRowsExceedLimit() {
        StringBuilder csvBuilder = new StringBuilder("Value\n");
        for (int i = 0; i < 10; i++) {
            csvBuilder.append("row").append(i).append("\n");
        }
        byte[] csvBytes = csvBuilder.toString().getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(ColumnConstraint.notBlank("Value"));

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                5,
                10,
                1000,
                100000,
                constraints,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportException exception = assertThrows(CsvImportException.class, () -> service.validate(request));
        assertEquals("ROWS_TOO_MANY", exception.getErrorCode());
    }

    @Test
    void testInvalidEncoding() {
        String csv = "Name\nAlice";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(ColumnConstraint.notBlank("Name"));

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "INVALID_ENCODING_XXX",
                null,
                null,
                100,
                10,
                1000,
                100000,
                constraints,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportException exception = assertThrows(CsvImportException.class, () -> service.validate(request));
        assertEquals("INVALID_ENCODING", exception.getErrorCode());
    }

    @Test
    void testViolationTruncation() {
        String csv = "Value\n" + "\n".repeat(100);
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(ColumnConstraint.notBlank("Value"));

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                200,
                10,
                1000,
                100000,
                constraints,
                null,
                null,
                null,
                null,
                null,
                null,
                50,
                null
        );

        CsvImportValidationResult result = service.validate(request);

        assertEquals(100, result.totalViolations());
        assertTrue(result.violationsTruncated());
        assertEquals(50, result.violations().size());
    }

    @Test
    void testViolationDeduplication() {
        ViolationAggregator aggregator = new ViolationAggregator(10, 100);

        ViolationItem v1 = new ViolationItem(2, 0, "Name", "Name", "rule1", "ERR1", "Error", "value", "2:rule1", null);
        ViolationItem v2 = new ViolationItem(2, 0, "Name", "Name", "rule1", "ERR1", "Error", "value", "2:rule1", null);
        ViolationItem v3 = new ViolationItem(3, 1, "Age", "Age", "rule1", "ERR1", "Error", "value", "3:rule1", null);

        aggregator.add(v1);
        aggregator.add(v2);
        aggregator.add(v3);

        assertEquals(3, aggregator.getTotalViolations());
        assertEquals(2, aggregator.getViolations().size());
    }

    @Test
    void testStreamingScannerUnterminatedQuote() {
        String csv = "Name,Value\nAlice,\"unterminated";
        StreamingCsvScanner scanner = new StreamingCsvScanner(
                StandardCharsets.UTF_8,
                ',',
                '"',
                100,
                10,
                1000,
                100000
        );

        CsvImportException exception = assertThrows(CsvImportException.class,
                () -> scanner.scanString(csv, (rowNum, row) -> {}));
        assertEquals("UNTERMINATED_QUOTE", exception.getErrorCode());
    }

    @Test
    void testHeaderMapping() {
        String csv = "用户姓名,用户年龄,用户邮箱\nAlice,30,alice@example.com";
        byte[] csvBytes = csv.getBytes(StandardCharsets.UTF_8);

        List<ColumnConstraint> constraints = List.of(
                ColumnConstraint.notBlank("name"),
                ColumnConstraint.positiveInteger("age"),
                ColumnConstraint.email("email")
        );

        CsvImportRequest request = new CsvImportRequest(
                null,
                null,
                csvBytes,
                null,
                "UTF-8",
                null,
                null,
                100,
                10,
                1000,
                100000,
                constraints,
                null,
                java.util.Map.of(
                        "用户姓名", "name",
                        "用户年龄", "age",
                        "用户邮箱", "email"
                ),
                null,
                null,
                null,
                null,
                null,
                null
        );

        CsvImportValidationResult result = service.validate(request);

        assertTrue(result.allValid());
        assertEquals(1, result.totalLogicalRows());
    }
}
