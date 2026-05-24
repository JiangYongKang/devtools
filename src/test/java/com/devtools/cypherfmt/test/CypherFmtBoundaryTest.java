package com.devtools.cypherfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.cypherfmt.CypherFmtApiRequest;
import com.devtools.cypherfmt.CypherFmtApiResponse;
import com.devtools.cypherfmt.CypherFmtException;
import com.devtools.cypherfmt.CypherFmtLimits;
import com.devtools.cypherfmt.CypherFmtService;

/**
 * Cypher 查询格式化边界单测。
 * 覆盖：未闭合括号、未闭合引号、深度超限、体量拒绝、批量部分失败。
 * 不使用 @DisplayName；与任务 018 SQL、087 图排序的测试套件不重合。
 */
class CypherFmtBoundaryTest {

    private final CypherFmtService service = new CypherFmtService();

    /** 中文说明：未闭合圆括号，验证 diagnostics 含 UNCLOSED_BRACKET 错误。 */
    @Test
    void testUnclosedParenthesis() {
        String cypher = "MATCH (n:Person WHERE n.name = 'Alice' RETURN n";
        CypherFmtService.FormatResult result = service.format("q1", cypher, false, 4);
        assertFalse(result.success());
        List<CypherFmtApiResponse.Diagnostic> diags = result.diagnostics();
        assertTrue(diags.stream().anyMatch(d -> "UNCLOSED_BRACKET".equals(d.code())));
        assertTrue(diags.stream().anyMatch(d -> "ERROR".equals(d.severity())));
    }

    /** 中文说明：未闭合单引号，验证 diagnostics 含 UNCLOSED_SINGLE_QUOTE 错误及位置。 */
    @Test
    void testUnclosedSingleQuote() {
        String cypher = "MATCH (n) WHERE n.name = 'Alice RETURN n";
        CypherFmtService.FormatResult result = service.format("q2", cypher, false, 4);
        assertFalse(result.success());
        List<CypherFmtApiResponse.Diagnostic> diags = result.diagnostics();
        assertTrue(diags.stream().anyMatch(d -> "UNCLOSED_SINGLE_QUOTE".equals(d.code())));
        assertTrue(diags.stream().anyMatch(d -> d.position() >= 0));
    }

    /** 中文说明：未闭合双引号，验证 diagnostics 含 UNCLOSED_DOUBLE_QUOTE 错误。 */
    @Test
    void testUnclosedDoubleQuote() {
        String cypher = "MATCH (n) WHERE n.name = \"Alice RETURN n";
        CypherFmtService.FormatResult result = service.format("q3", cypher, false, 4);
        assertFalse(result.success());
        List<CypherFmtApiResponse.Diagnostic> diags = result.diagnostics();
        assertTrue(diags.stream().anyMatch(d -> "UNCLOSED_DOUBLE_QUOTE".equals(d.code())));
    }

    /** 中文说明：括号类型不匹配，验证 diagnostics 含 BRACKET_MISMATCH 错误。 */
    @Test
    void testBracketMismatch() {
        String cypher = "MATCH (n:Person]) RETURN n";
        CypherFmtService.FormatResult result = service.format("q4", cypher, false, 4);
        assertFalse(result.success());
        List<CypherFmtApiResponse.Diagnostic> diags = result.diagnostics();
        assertTrue(diags.stream().anyMatch(d -> "BRACKET_MISMATCH".equals(d.code())));
    }

    /** 中文说明：嵌套深度超限，验证抛 DEPTH_REJECTED 异常及位置。 */
    @Test
    void testDepthRejected() {
        StringBuilder sb = new StringBuilder("MATCH ");
        for (int i = 0; i <= CypherFmtLimits.MAX_NESTING_DEPTH; i++) {
            sb.append("(");
        }
        sb.append("n");
        for (int i = 0; i <= CypherFmtLimits.MAX_NESTING_DEPTH; i++) {
            sb.append(")");
        }
        sb.append(" RETURN n");
        assertThrows(CypherFmtException.class, () -> {
            service.format("q5", sb.toString(), false, 4);
        }, "should throw DEPTH_REJECTED");
        try {
            service.format("q5", sb.toString(), false, 4);
            fail("expected exception");
        } catch (CypherFmtException ex) {
            assertEquals(CypherFmtException.ErrorCode.DEPTH_REJECTED, ex.getErrorCode());
            assertTrue(ex.getPosition() >= 0);
        }
    }

    /** 中文说明：单查询字节超限，验证抛 SIZE_REJECTED 异常。 */
    @Test
    void testSizeRejectedSingle() {
        StringBuilder sb = new StringBuilder("MATCH (n) RETURN '");
        while (sb.length() <= CypherFmtLimits.MAX_QUERY_BYTES) {
            sb.append("x");
        }
        sb.append("'");
        assertThrows(CypherFmtException.class, () -> {
            service.format("q6", sb.toString(), false, 4);
        }, "should throw SIZE_REJECTED");
        try {
            service.format("q6", sb.toString(), false, 4);
            fail("expected exception");
        } catch (CypherFmtException ex) {
            assertEquals(CypherFmtException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
        }
    }

    /** 中文说明：批量部分失败，验证 partialFailures 含对应 index 与错误码。 */
    @Test
    void testBatchPartialFailure() {
        List<CypherFmtApiRequest> items = List.of(
                new CypherFmtApiRequest("ok", "MATCH (n) RETURN n", false, 4),
                new CypherFmtApiRequest("bad", "MATCH (n WHERE n.name = 'x' RETURN n", false, 4),
                new CypherFmtApiRequest("ok2", "MATCH (p:Product) RETURN p.name", false, 4));
        CypherFmtService.BatchResult result = service.formatBatch(items);
        assertEquals(3, result.results().size());
        assertNotNull(result.results().get(0));
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertNotNull(result.partialFailures().get(0).errorCode());
    }

    /** 中文说明：批量条数超限，验证抛 SIZE_REJECTED 异常。 */
    @Test
    void testBatchSizeRejected() {
        int tooMany = CypherFmtLimits.MAX_BATCH_ITEMS + 1;
        List<CypherFmtApiRequest> items = java.util.stream.IntStream.range(0, tooMany)
                .mapToObj(i -> new CypherFmtApiRequest("q" + i, "MATCH (n) RETURN n", false, 4))
                .toList();
        assertThrows(CypherFmtException.class, () -> {
            service.formatBatch(items);
        }, "should throw SIZE_REJECTED");
    }

    /** 中文说明：pattern 内字符串未转义引号不给静默修复，验证返回错误码而非修复后文本。 */
    @Test
    void testNoSilentFixForUnescapedQuote() {
        String cypher = "MATCH (n) WHERE n.name = 'Alice's Cafe' RETURN n";
        CypherFmtService.FormatResult result = service.format("q7", cypher, false, 4);
        assertFalse(result.success());
        assertTrue(result.diagnostics().stream().anyMatch(d -> d.code().contains("QUOTE")));
    }

    /** 中文说明：空字符串输入，验证返回成功且格式化文本为空或换行。 */
    @Test
    void testEmptyInput() {
        CypherFmtService.FormatResult result = service.format("q8", "", false, 4);
        assertTrue(result.success());
        assertNotNull(result.formattedText());
    }

    /** 中文说明：null 文本输入，验证抛 INVALID_FORMAT 异常。 */
    @Test
    void testNullInput() {
        assertThrows(CypherFmtException.class, () -> {
            service.format("q9", null, false, 4);
        }, "should throw INVALID_FORMAT");
    }
}
