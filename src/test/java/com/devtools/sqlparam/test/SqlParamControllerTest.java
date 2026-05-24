package com.devtools.sqlparam.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.devtools.sqlparam.SqlParamApiRequest;
import com.devtools.sqlparam.SqlParamApiResponse;
import com.devtools.sqlparam.SqlParamBatchApiResponse;
import com.devtools.sqlparam.SqlParamController;
import com.devtools.sqlparam.SqlParamErrorResponse;
import com.devtools.sqlparam.SqlParamException;
import com.devtools.sqlparam.SqlParamService;

/**
 * SQL 参数化识别 HTTP 契约单测。
 * 覆盖：请求/响应字段完整性、错误体结构、批量部分失败索引。
 * 禁止使用 @DisplayName。
 * 验证 CURL 示例中的字段名与响应结构与 DOC 一致。
 */
class SqlParamControllerTest {

    private final SqlParamService service = new SqlParamService();
    private final SqlParamController controller = new SqlParamController(service);

    /** 中文说明：单条分析响应字段完整性——与 DOC 字段表对齐。 */
    @Test
    void testSingleAnalyzeResponseStructure() {
        SqlParamApiRequest req = new SqlParamApiRequest(
                "SELECT * FROM users WHERE id = ? AND status = 'active'",
                "ANSI",
                null);
        ResponseEntity<SqlParamApiResponse> resp = controller.analyze(req);
        assertEquals(HttpStatus.OK, resp.getStatusCode());
        SqlParamApiResponse body = resp.getBody();
        assertNotNull(body);
        assertNotNull(body.dialectVersion());
        assertNotNull(body.escapeRuleVersion());
        assertTrue(body.success());
        assertEquals(1, body.whereClauseCount());
        assertEquals(1, body.totalLiteralCount());
        assertEquals(1, body.totalPlaceholderCount());
        assertNotNull(body.whereClauses());
        assertNotNull(body.warnings());
        assertNotNull(body.confidence());
    }

    /** 中文说明：占位符信息字段完整。 */
    @Test
    void testPlaceholderInfoFields() {
        SqlParamApiRequest req = new SqlParamApiRequest(
                "SELECT * FROM users WHERE id = :userId",
                "POSTGRESQL",
                null);
        ResponseEntity<SqlParamApiResponse> resp = controller.analyze(req);
        SqlParamApiResponse.PlaceholderInfo ph = resp.getBody().whereClauses().get(0).placeholders().get(0);
        assertEquals(0, ph.index());
        assertTrue(ph.startOffset() >= 0);
        assertEquals("COLON", ph.style());
        assertEquals("userId", ph.name());
        assertFalse(ph.dialectMismatch());
    }

    /** 中文说明：字面量信息字段完整（含掩码）。 */
    @Test
    void testLiteralInfoFields() {
        SqlParamApiRequest req = new SqlParamApiRequest(
                "SELECT * FROM users WHERE name = 'abcdefghij'",
                "ANSI",
                null);
        ResponseEntity<SqlParamApiResponse> resp = controller.analyze(req);
        SqlParamApiResponse.LiteralInfo lit = resp.getBody().whereClauses().get(0).literals().get(0);
        assertEquals(0, lit.index());
        assertTrue(lit.startOffset() >= 0);
        assertTrue(lit.endOffset() > lit.startOffset());
        assertEquals("STRING", lit.literalType());
        assertNotNull(lit.maskedValue());
        assertTrue(lit.length() > 0);
    }

    /** 中文说明：重复 witness 字段完整。 */
    @Test
    void testDuplicateWitnessFields() {
        SqlParamApiRequest req = new SqlParamApiRequest(
                "SELECT * FROM t WHERE a = 12345 AND b = 12345",
                "ANSI",
                null);
        ResponseEntity<SqlParamApiResponse> resp = controller.analyze(req);
        List<SqlParamApiResponse.DuplicateWitness> dups = resp.getBody().whereClauses().get(0).duplicates();
        assertEquals(1, dups.size());
        assertEquals("NUMBER", dups.get(0).literalType());
        assertNotNull(dups.get(0).maskedValue());
        assertEquals(2, dups.get(0).occurrenceCount());
        assertEquals(2, dups.get(0).indexes().size());
    }

    /** 中文说明：错误响应体字段完整——与 DOC 错误体表对齐。 */
    @Test
    void testErrorResponseStructure() {
        SqlParamException ex = new SqlParamException(
                SqlParamException.ErrorCode.DIALECT_NOT_SUPPORTED,
                "bad dialect",
                "supported: ANSI, MYSQL");
        ResponseEntity<SqlParamErrorResponse> resp = controller.handle(ex);
        assertEquals(HttpStatus.BAD_REQUEST, resp.getStatusCode());
        SqlParamErrorResponse body = resp.getBody();
        assertNotNull(body);
        assertFalse(body.success());
        assertEquals("DIALECT_NOT_SUPPORTED", body.errorCode());
        assertEquals("bad dialect", body.errorMessage());
        assertEquals("supported: ANSI, MYSQL", body.detail());
    }

    /** 中文说明：null 请求体处理。 */
    @Test
    void testNullRequestBodyHandled() {
        assertThrows(SqlParamException.class,
                () -> controller.analyze(null));
    }

    /** 中文说明：批量分析响应结构完整。 */
    @Test
    void testBatchResponseStructure() {
        SqlParamApiRequest.Batch batch = new SqlParamApiRequest.Batch(List.of(
                new SqlParamApiRequest("SELECT * FROM users WHERE id = ?", "ANSI", null),
                new SqlParamApiRequest("SELECT * FROM orders WHERE status = 1", "ANSI", null)));
        ResponseEntity<SqlParamBatchApiResponse> resp = controller.analyzeBatch(batch);
        assertEquals(HttpStatus.OK, resp.getStatusCode());
        SqlParamBatchApiResponse body = resp.getBody();
        assertNotNull(body);
        assertTrue(body.success());
        assertNotNull(body.dialectVersion());
        assertEquals(2, body.results().size());
        assertNotNull(body.partialFailures());
        assertTrue(body.partialFailures().isEmpty());
    }

    /** 中文说明：批量部分失败响应结构完整。 */
    @Test
    void testBatchPartialFailureStructure() {
        SqlParamApiRequest.Batch batch = new SqlParamApiRequest.Batch(List.of(
                new SqlParamApiRequest("SELECT 1 WHERE 1=1", "ANSI", null),
                new SqlParamApiRequest("", "ANSI", null)));
        ResponseEntity<SqlParamBatchApiResponse> resp = controller.analyzeBatch(batch);
        SqlParamBatchApiResponse body = resp.getBody();
        assertFalse(body.success());
        assertEquals(1, body.partialFailures().size());
        assertEquals(1, body.partialFailures().get(0).index());
        assertNotNull(body.partialFailures().get(0).errorCode());
        assertNotNull(body.partialFailures().get(0).message());
    }

    /** 中文说明：输入过大返回 PAYLOAD_TOO_LARGE 状态码。 */
    @Test
    void testInputTooLargeHttpStatus() {
        SqlParamException ex = new SqlParamException(
                SqlParamException.ErrorCode.INPUT_TOO_LARGE,
                "too big",
                "limit: 64K");
        ResponseEntity<SqlParamErrorResponse> resp = controller.handle(ex);
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, resp.getStatusCode());
    }

    /** 中文说明：方言不支持返回 BAD_REQUEST 状态码。 */
    @Test
    void testDialectNotSupportedHttpStatus() {
        SqlParamException ex = new SqlParamException(
                SqlParamException.ErrorCode.DIALECT_NOT_SUPPORTED,
                "no",
                "detail");
        ResponseEntity<SqlParamErrorResponse> resp = controller.handle(ex);
        assertEquals(HttpStatus.BAD_REQUEST, resp.getStatusCode());
    }
}
