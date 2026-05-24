package com.devtools.mongopipe.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.mongopipe.MongoPipeLimits;
import com.devtools.mongopipe.StageSupportTable;

/**
 * MongoDB 聚合管道边界条件单测。
 * 覆盖：常量锁定上界验证、Stage 支持表稳定、字段路径解析深度、$lookup 必填字段。
 * 禁止使用 @DisplayName。
 */
class MongoPipeBoundaryTest {

    /** 中文说明：常量上界锁定验证——不应被修改。 */
    @Test
    void testLimitsLockedConstantsStable() {
        assertEquals(64, MongoPipeLimits.MAX_STAGES_PER_PIPELINE);
        assertEquals(16384, MongoPipeLimits.MAX_STAGE_BYTES);
        assertEquals(32, MongoPipeLimits.MAX_BATCH_ITEMS);
        assertEquals(3, MongoPipeLimits.COMPLEX_STAGE_DEPTH);
        assertEquals(16, MongoPipeLimits.FIELD_PATH_DEPTH);
        assertEquals("mongodb-stage-table-v1.0.0", MongoPipeLimits.STAGE_TABLE_VERSION);
        assertEquals("mongopipe-summary-v1.0.0", MongoPipeLimits.SUMMARY_VERSION);
    }

    /** 中文说明：Stage 支持表稳定性验证——关键 stage 存在且分类正确。 */
    @Test
    void testStageTableStable() {
        assertNotNull(StageSupportTable.lookup("$match"));
        assertNotNull(StageSupportTable.lookup("$group"));
        assertNotNull(StageSupportTable.lookup("$lookup"));
        assertNotNull(StageSupportTable.lookup("$facet"));
        assertNotNull(StageSupportTable.lookup("$unionWith"));

        assertEquals(StageSupportTable.Category.FILTER, StageSupportTable.lookup("$match").category());
        assertEquals(StageSupportTable.Category.GROUPING, StageSupportTable.lookup("$group").category());
        assertEquals(StageSupportTable.Category.JOIN, StageSupportTable.lookup("$lookup").category());
        assertEquals(StageSupportTable.Category.FACET, StageSupportTable.lookup("$facet").category());

        assertTrue(StageSupportTable.lookup("$lookup").complex());
        assertFalse(StageSupportTable.lookup("$match").complex());

        assertNull(StageSupportTable.lookup("$unknownStage"));
    }

    /** 中文说明：支持表版本号稳定。 */
    @Test
    void testStageTableVersionConsistent() {
        assertTrue(StageSupportTable.allStageNames().contains("$match"));
        assertTrue(StageSupportTable.allStageNames().contains("$project"));
        assertTrue(StageSupportTable.allStageNames().contains("$group"));
        assertTrue(StageSupportTable.allStageNames().contains("$lookup"));
        assertTrue(StageSupportTable.allStageNames().contains("$facet"));
    }

    /** 中文说明：$lookup 摘要字段包含 from 和 as。 */
    @Test
    void testLookupSummaryFields() {
        StageSupportTable.StageMeta meta = StageSupportTable.lookup("$lookup");
        assertTrue(meta.summaryFields().contains("from"));
        assertTrue(meta.summaryFields().contains("as"));
    }

    /** 中文说明：$group 摘要字段包含 _id。 */
    @Test
    void testGroupSummaryFields() {
        StageSupportTable.StageMeta meta = StageSupportTable.lookup("$group");
        assertTrue(meta.summaryFields().contains("_id"));
    }
}
