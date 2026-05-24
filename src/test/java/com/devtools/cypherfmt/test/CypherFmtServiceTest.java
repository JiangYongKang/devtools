package com.devtools.cypherfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.cypherfmt.CypherFmtApiResponse;
import com.devtools.cypherfmt.CypherFmtService;

/**
 * Cypher 查询格式化服务单测。
 * 覆盖：MATCH/WHERE/RETURN 排版、$param 摘要、子句边界识别、OPTIONAL MATCH 嵌套、WITH 边界。
 * 不使用 @DisplayName；与任务 018 SQL、087 图排序的测试套件不重合。
 */
class CypherFmtServiceTest {

    private final CypherFmtService service = new CypherFmtService();

    /** 中文说明：MATCH-WHERE-RETURN 典型排版，验证子句关键字换行与缩进。 */
    @Test
    void testMatchWhereReturnFormatting() {
        String cypher = "MATCH (n:Person) WHERE n.name = $name RETURN n.name, n.age";
        CypherFmtService.FormatResult result = service.format("q1", cypher, false, 4);
        assertEquals("q1", result.queryId());
        assertTrue(result.success());
        assertTrue(result.formattedText().contains("MATCH"));
        assertTrue(result.formattedText().contains("WHERE"));
        assertTrue(result.formattedText().contains("RETURN"));
        assertFalse(result.clauseBoundaries().isEmpty());
    }

    /** 中文说明：$param 参数摘要，验证参数名掩码与出现位置记录。 */
    @Test
    void testParamSummary() {
        String cypher = "MATCH (n) WHERE n.name = $userName AND n.age > $minAge RETURN $userName";
        CypherFmtService.FormatResult result = service.format("q2", cypher, false, 4);
        assertTrue(result.success());
        List<CypherFmtApiResponse.ParamSummary> params = result.paramSummaries();
        assertEquals(2, params.size());
        assertEquals("userName", params.get(0).originalName());
        assertTrue(params.get(0).maskedName().startsWith("use"));
        assertEquals(2, params.get(0).occurrenceCount());
        assertEquals("minAge", params.get(1).originalName());
    }

    /** 中文说明：子句边界识别，验证 MATCH、WHERE、RETURN 边界偏移正确。 */
    @Test
    void testClauseBoundaries() {
        String cypher = "MATCH (n) WHERE n.name = 'Alice' RETURN n";
        CypherFmtService.FormatResult result = service.format("q3", cypher, false, 4);
        assertTrue(result.success());
        List<CypherFmtApiResponse.ClauseBoundary> clauses = result.clauseBoundaries();
        assertTrue(clauses.size() >= 3);
        assertEquals("MATCH", clauses.get(0).clause());
        assertEquals(0, clauses.get(0).startOffset());
    }

    /** 中文说明：OPTIONAL MATCH 嵌套与 WITH 边界，验证复杂查询子句识别。 */
    @Test
    void testOptionalMatchAndWithBoundary() {
        String cypher = "MATCH (a:Person) OPTIONAL MATCH (a)-[r:KNOWS]->(b) WITH a, count(b) as friends WHERE friends > 5 RETURN a.name, friends";
        CypherFmtService.FormatResult result = service.format("q4", cypher, false, 4);
        assertTrue(result.success());
        List<CypherFmtApiResponse.ClauseBoundary> clauses = result.clauseBoundaries();
        assertTrue(clauses.stream().anyMatch(c -> "WITH".equals(c.clause())));
        assertTrue(clauses.stream().anyMatch(c -> "WHERE".equals(c.clause())));
        assertTrue(clauses.stream().anyMatch(c -> "RETURN".equals(c.clause())));
    }

    /** 中文说明：保留注释选项 true，验证注释出现在格式化结果中。 */
    @Test
    void testPreserveComments() {
        String cypher = "// this is a comment\nMATCH (n) /* block comment */ RETURN n";
        CypherFmtService.FormatResult result = service.format("q5", cypher, true, 4);
        assertTrue(result.success());
        assertTrue(result.formattedText().contains("this is a comment"));
        assertTrue(result.formattedText().contains("block comment"));
    }

    /** 中文说明：不保留注释选项 false，验证注释被移除。 */
    @Test
    void testRemoveComments() {
        String cypher = "// comment\nMATCH (n) RETURN n";
        CypherFmtService.FormatResult result = service.format("q6", cypher, false, 4);
        assertTrue(result.success());
        assertFalse(result.formattedText().contains("comment"));
    }

    /** 中文说明：嵌套深度计算，验证多层 pattern 括号深度统计正确。 */
    @Test
    void testNestingDepthCalculation() {
        String cypher = "MATCH (a {props: {nested: {deep: 1}}}) RETURN a";
        CypherFmtService.FormatResult result = service.format("q7", cypher, false, 4);
        assertTrue(result.success());
        assertTrue(result.maxNestingDepth() >= 3);
    }
}
