package com.devtools.nosqlfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.nosqlfmt.NoSqlFmtException;
import com.devtools.nosqlfmt.NoSqlFmtService;

/**
 * NoSQL 查询 DSL 格式化服务核心单测。
 * 覆盖：嵌套排版、键序选项、未知运算符警告、语法失败、深度超限、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道差异在注释中重申，不得跨包调用。
 */
class NoSqlFmtServiceTest {

    private final NoSqlFmtService service = new NoSqlFmtService();

    /** 中文说明：典型 MongoDB 查询格式化成功，验证输出不为空与深度统计。 */
    @Test
    void testBasicFormatSuccess() {
        String query = "{\"status\":\"A\",\"$or\":[{\"qty\":{\"$lt\":30}},{\"item\":{\"$regex\":\"^p\"}}]}";
        NoSqlFmtService.FormatResult r = service.format(
                "q1",
                query,
                new NoSqlFmtService.FormatOptions(2, true, true, true));
        assertTrue(r.success());
        assertNotNull(r.formattedText());
        assertTrue(r.formattedText().length() > query.length());
        assertTrue(r.maxNestingDepth() > 0);
        assertTrue(r.totalKeyCount() > 0);
    }

    /** 中文说明：键序排序选项——sortKeys=true 时按键名字典序排列。 */
    @Test
    void testSortKeysOption() {
        String query = "{\"z\":1,\"a\":2,\"m\":3}";
        NoSqlFmtService.FormatResult r = service.format(
                "q2",
                query,
                new NoSqlFmtService.FormatOptions(2, true, true, true));
        assertTrue(r.success());
        int posA = r.formattedText().indexOf("\"a\"");
        int posM = r.formattedText().indexOf("\"m\"");
        int posZ = r.formattedText().indexOf("\"z\"");
        assertTrue(posA < posM && posM < posZ);
    }

    /** 中文说明：未知运算符警告——$unknown 不在白名单触发 UNKNOWN_OPERATOR。 */
    @Test
    void testUnknownOperatorWarning() {
        String query = "{\"field\":{\"$unknown\":\"value\"}}";
        NoSqlFmtService.FormatResult r = service.format(
                "q3",
                query,
                new NoSqlFmtService.FormatOptions(2, true, true, true));
        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "UNKNOWN_OPERATOR".equals(d.code())));
        assertTrue(r.diagnostics().stream().anyMatch(d -> "WARNING".equals(d.severity())));
    }

    /** 中文说明：语法失败——非法 JSON 抛 SYNTAX_ERROR。 */
    @Test
    void testSyntaxError() {
        String invalidJson = "{invalid json content";
        assertThrows(NoSqlFmtException.class, () -> service.format(
                "q4",
                invalidJson,
                new NoSqlFmtService.FormatOptions(2, true, true, true)));
    }

    /** 中文说明：深度超限——构造超过 MAX_NESTING_DEPTH 的嵌套对象。 */
    @Test
    void testDepthExceeded() {
        StringBuilder deep = new StringBuilder("{\"a\":");
        for (int i = 0; i < 40; i++) {
            deep.append("{\"n").append(i).append("\":");
        }
        deep.append("1");
        for (int i = 0; i < 41; i++) {
            deep.append("}");
        }
        assertThrows(NoSqlFmtException.class, () -> service.format(
                "deep",
                deep.toString(),
                new NoSqlFmtService.FormatOptions(2, true, true, true)));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<NoSqlFmtService.BatchItem> items = List.of(
                new NoSqlFmtService.BatchItem(
                        "ok",
                        "{\"status\":\"A\",\"qty\":{\"$gt\":10}}",
                        2, true, true, true),
                new NoSqlFmtService.BatchItem(
                        "bad",
                        "garbage json",
                        2, true, true, true));
        NoSqlFmtService.BatchResult br = service.formatBatch(items);
        assertNotNull(br.results().getFirst());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
    }

    /** 中文说明：批量条数超限 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<NoSqlFmtService.BatchItem> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new NoSqlFmtService.BatchItem(
                    "q" + i,
                    "{\"a\":" + i + "}",
                    2, true, true, true));
        }
        assertThrows(NoSqlFmtException.class, () -> service.formatBatch(items));
    }

    /** 中文说明：深嵌套但未超限的查询应成功格式化。 */
    @Test
    void testDeepNestingWithinLimit() {
        StringBuilder deep = new StringBuilder("{\"a\":");
        for (int i = 0; i < 25; i++) {
            deep.append("{\"n").append(i).append("\":");
        }
        deep.append("1");
        for (int i = 0; i < 26; i++) {
            deep.append("}");
        }
        NoSqlFmtService.FormatResult r = service.format(
                "deep-ok",
                deep.toString(),
                new NoSqlFmtService.FormatOptions(2, true, true, true));
        assertTrue(r.success());
        assertEquals(26, r.maxNestingDepth());
    }

    /** 中文说明：空查询文本抛 INVALID_FORMAT。 */
    @Test
    void testEmptyQuery() {
        assertThrows(NoSqlFmtException.class, () -> service.format(
                "empty",
                "",
                new NoSqlFmtService.FormatOptions(2, true, true, true)));
    }

    /** 中文说明：多个未知运算符应产生多个警告，且按路径排序。 */
    @Test
    void testMultipleUnknownOperators() {
        String query = "{\"a\":{\"$op1\":1},\"b\":{\"$op2\":2}}";
        NoSqlFmtService.FormatResult r = service.format(
                "multi-unknown",
                query,
                new NoSqlFmtService.FormatOptions(2, true, true, true));
        assertTrue(r.success());
        long count = r.diagnostics().stream()
                .filter(d -> "UNKNOWN_OPERATOR".equals(d.code()))
                .count();
        assertEquals(2, count);
        assertTrue(r.diagnostics().getFirst().path().compareTo(
                r.diagnostics().get(1).path()) <= 0);
    }
}
