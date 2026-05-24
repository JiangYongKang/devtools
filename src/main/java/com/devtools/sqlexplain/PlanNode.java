package com.devtools.sqlexplain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SQL 执行计划节点。
 * 流式逐行解析：每行解析为一个节点，通过 indent 层级推断父子关系。
 * 避免整计划物化：节点列表按需构建，不做额外 AST 转换。
 *
 * 各 dialect 行格式说明：
 * - POSTGRES_TEXT: "  ->  Seq Scan on users  (cost=0.00..100.00 rows=1000 width=32)"
 *   indent 为 2 空格 * 层级，"->" 标记节点开始，括号内为 cost/rows/width
 * - POSTGRES_ANALYZE: "  ->  Seq Scan on users  (cost=0.00..100.00 rows=1000 width=32) (actual time=0.010..0.500 rows=987 loops=1)"
 *   增加第二个括号内含 actual time/actual rows/loops
 * - MYSQL_TEXT: "|   |   |->   TABLE SCAN `orders`" 或 "1   SIMPLE  orders  ALL  idx  NULL  1000  Using where"
 *   竖线分隔或空格分隔格式，需按方言分别处理
 *
 * 截断后指标缺失降级：截断时已解析的节点保留，isTruncated=true，缺失字段设为 null。
 * 最坏情况节点数上界：SqlExplainLimits.MAX_NODES_PER_PLAN
 *
 * 节点 ID 相等语义仅在此处定义：nodeId 为解析顺序的唯一标识。
 * 禁止在 Controller 或适配层复制第二套相等语义。
 */
public class PlanNode {

    private final int nodeId;
    private final int indentLevel;
    private final String nodeType;
    private final String tableName;
    private final String indexName;
    private final Double costStart;
    private final Double costTotal;
    private final Long estimatedRows;
    private final Integer estimatedWidth;
    private final Double actualTimeFirst;
    private final Double actualTimeTotal;
    private final Long actualRows;
    private final Integer loops;
    private final boolean isSeqScan;
    private final boolean isIndexScan;
    private final boolean isTruncated;
    private final List<PlanNode> children;

    private PlanNode(Builder b) {
        this.nodeId = b.nodeId;
        this.indentLevel = b.indentLevel;
        this.nodeType = b.nodeType;
        this.tableName = b.tableName;
        this.indexName = b.indexName;
        this.costStart = b.costStart;
        this.costTotal = b.costTotal;
        this.estimatedRows = b.estimatedRows;
        this.estimatedWidth = b.estimatedWidth;
        this.actualTimeFirst = b.actualTimeFirst;
        this.actualTimeTotal = b.actualTimeTotal;
        this.actualRows = b.actualRows;
        this.loops = b.loops;
        this.isSeqScan = b.isSeqScan;
        this.isIndexScan = b.isIndexScan;
        this.isTruncated = b.isTruncated;
        this.children = b.children == null ? new ArrayList<>() : new ArrayList<>(b.children);
    }

    public int nodeId() {
        return nodeId;
    }

    public int indentLevel() {
        return indentLevel;
    }

    public String nodeType() {
        return nodeType;
    }

    public String tableName() {
        return tableName;
    }

    public String indexName() {
        return indexName;
    }

    public Double costStart() {
        return costStart;
    }

    public Double costTotal() {
        return costTotal;
    }

    public Long estimatedRows() {
        return estimatedRows;
    }

    public Integer estimatedWidth() {
        return estimatedWidth;
    }

    public Double actualTimeFirst() {
        return actualTimeFirst;
    }

    public Double actualTimeTotal() {
        return actualTimeTotal;
    }

    public Long actualRows() {
        return actualRows;
    }

    public Integer loops() {
        return loops;
    }

    public boolean isSeqScan() {
        return isSeqScan;
    }

    public boolean isIndexScan() {
        return isIndexScan;
    }

    public boolean isTruncated() {
        return isTruncated;
    }

    public List<PlanNode> children() {
        return Collections.unmodifiableList(children);
    }

    void addChild(PlanNode child) {
        children.add(child);
    }

    /**
     * 中文说明：计算 actual 与 estimate 的行偏差倍数。
     * 返回 null 表示缺少必要字段。
     */
    public Double rowsDeviationRatio() {
        if (actualRows == null || estimatedRows == null || estimatedRows == 0) {
            return null;
        }
        return (double) actualRows / estimatedRows;
    }

    public static Builder builder(int nodeId) {
        return new Builder(nodeId);
    }

    public static final class Builder {
        private final int nodeId;
        private int indentLevel;
        private String nodeType;
        private String tableName;
        private String indexName;
        private Double costStart;
        private Double costTotal;
        private Long estimatedRows;
        private Integer estimatedWidth;
        private Double actualTimeFirst;
        private Double actualTimeTotal;
        private Long actualRows;
        private Integer loops;
        private boolean isSeqScan;
        private boolean isIndexScan;
        private boolean isTruncated;
        private List<PlanNode> children;

        public Builder(int nodeId) {
            this.nodeId = nodeId;
        }

        public Builder indentLevel(int v) {
            this.indentLevel = v;
            return this;
        }

        public Builder nodeType(String v) {
            this.nodeType = v;
            return this;
        }

        public Builder tableName(String v) {
            this.tableName = v;
            return this;
        }

        public Builder indexName(String v) {
            this.indexName = v;
            return this;
        }

        public Builder costStart(Double v) {
            this.costStart = v;
            return this;
        }

        public Builder costTotal(Double v) {
            this.costTotal = v;
            return this;
        }

        public Builder estimatedRows(Long v) {
            this.estimatedRows = v;
            return this;
        }

        public Builder estimatedWidth(Integer v) {
            this.estimatedWidth = v;
            return this;
        }

        public Builder actualTimeFirst(Double v) {
            this.actualTimeFirst = v;
            return this;
        }

        public Builder actualTimeTotal(Double v) {
            this.actualTimeTotal = v;
            return this;
        }

        public Builder actualRows(Long v) {
            this.actualRows = v;
            return this;
        }

        public Builder loops(Integer v) {
            this.loops = v;
            return this;
        }

        public Builder seqScan(boolean v) {
            this.isSeqScan = v;
            return this;
        }

        public Builder indexScan(boolean v) {
            this.isIndexScan = v;
            return this;
        }

        public Builder truncated(boolean v) {
            this.isTruncated = v;
            return this;
        }

        public Builder children(List<PlanNode> v) {
            this.children = v;
            return this;
        }

        public PlanNode build() {
            return new PlanNode(this);
        }
    }
}
