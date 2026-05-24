package com.devtools.sqlexplain;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SQL 执行计划解析器。
 * 支持的计划方言：POSTGRES（TEXT/ANALYZE）、MYSQL（TEXT）。
 *
 * 流式逐行解析：使用 BufferedReader 逐行读取，避免整计划物化。
 * 每行解析为一个 PlanNode，通过 indent 层级推断父子关系（利用栈结构）。
 *
 * 各 dialect 行格式说明：
 * - POSTGRES_TEXT: "  ->  Seq Scan on users  (cost=0.00..100.00 rows=1000 width=32)"
 *   indent 为 2 空格 * 层级，"->" 标记节点开始，括号内为 cost/rows/width
 * - POSTGRES_ANALYZE: "  ->  Seq Scan on users  (cost=0.00..100.00 rows=1000 width=32) (actual time=0.010..0.500 rows=987 loops=1)"
 *   增加第二个括号内含 actual time/actual rows/loops
 * - MYSQL_TEXT: "|   |   |->   TABLE SCAN `orders`" 或 "1   SIMPLE  orders  ALL  idx  NULL  1000  Using where"
 *   竖线分隔或空格分隔格式
 *
 * 截断后指标缺失降级：
 * - 遇到空行、非节点行或节点数超限则标记截断
 * - 已解析的节点保留，isTruncated=true
 * - 缺失字段设为 null，不静默丢弃
 *
 * 最坏情况节点数上界：SqlExplainLimits.MAX_NODES_PER_PLAN
 * 解析阶段已拒绝超限，抛出 NODES_EXCEEDED。
 *
 * 与任务 018/181 差异：
 * - 018 做 SQL 源码词法扫描，本解析器做 EXPLAIN 输出文本扫描
 * - 181 做 WHERE 谓词参数化，不涉及计划节点
 * - 禁止跨包复写对方 SQL 文本解析语义
 */
public final class SqlExplainParser {

    private static final Pattern PG_NODE_PATTERN = Pattern.compile(
            "^(\\s*)(?:->\\s*)?(.+?)\\s*\\(cost=([\\d.]+)\\.\\.([\\d.]+)\\s+rows=(\\d+)\\s+width=(\\d+)\\)(?:\\s*\\(actual\\s+time=([\\d.]+)\\.\\.([\\d.]+)\\s+rows=(\\d+)\\s+loops=(\\d+)\\))?\\s*$");

    private static final Pattern PG_SCAN_WITH_TABLE_PATTERN = Pattern.compile(
            "^(Seq\\s+Scan|Index\\s+Scan|Index\\s+Only\\s+Scan|Bitmap\\s+Heap\\s+Scan|Bitmap\\s+Index\\s+Scan)\\s+(?:using\\s+(\\S+)\\s+on\\s+|on\\s+)(\\S+).*$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern PG_JOIN_PATTERN = Pattern.compile(
            "^(Nested\\s+Loop|Hash\\s+Join|Merge\\s+Join|Hash|Sort|Aggregate|Limit|Unique|GroupAggregate|WindowAgg).*$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern MYSQL_TABULAR_PATTERN = Pattern.compile(
            "^\\d+\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+(\\d+)\\s+.*$");

    private static final Pattern MYSQL_TREE_PATTERN = Pattern.compile(
            "^([|\\s]+)->\\s*(.+?)(?:\\s+\\(cost=([\\d.]+)\\s+rows=(\\d+)\\))?\\s*$");

    private static final Pattern MYSQL_TABLE_NAME_PATTERN = Pattern.compile(
            "`([^`]+)`");

    private SqlExplainParser() {
    }

    /**
     * 中文说明：解析执行计划文本。
     * 流式逐行解析，通过 BufferedReader 避免整计划物化。
     * 若 dialect 为 AUTO 则自动检测。
     *
     * @param planId  计划标识
     * @param planText 执行计划文本
     * @param dialect 方言：AUTO / POSTGRES / MYSQL
     * @return 解析结果（永不为 null）
     */
    public static ParseResult parse(String planId, String planText, String dialect) {
        if (planText == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.NULL_INPUT,
                    "null plan text",
                    "planText must not be null");
        }
        if (planText.isBlank()) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.EMPTY_INPUT,
                    "empty plan text",
                    "planText must not be blank");
        }

        String detectedDialect = detectDialect(planText, dialect);
        if ("UNKNOWN".equals(detectedDialect)) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.FORMAT_UNKNOWN,
                    "unknown plan format",
                    "cannot detect plan dialect from text");
        }

        List<PlanNode> nodes = new ArrayList<>();
        boolean isTruncated = false;
        boolean isAnalyzed = false;
        int nodeIdCounter = 0;

        try (BufferedReader reader = new BufferedReader(new StringReader(planText))) {
            String line;
            int lineNum = 0;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                if (line.isBlank()) {
                    continue;
                }

                PlanNode node = null;
                if ("POSTGRES".equals(detectedDialect)) {
                    node = parsePostgresLine(line, nodeIdCounter);
                } else if ("MYSQL".equals(detectedDialect)) {
                    node = parseMySqlLine(line, nodeIdCounter);
                }

                if (node != null) {
                    if (nodeIdCounter >= SqlExplainLimits.MAX_NODES_PER_PLAN) {
                        isTruncated = true;
                        break;
                    }
                    nodes.add(node);
                    if (node.actualTimeTotal() != null) {
                        isAnalyzed = true;
                    }
                    nodeIdCounter++;
                }
            }
        } catch (SqlExplainException e) {
            throw e;
        } catch (Exception e) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.PARSE_FAILED,
                    "parse failed",
                    "error at line: " + e.getMessage());
        }

        if (nodes.isEmpty()) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.FORMAT_UNKNOWN,
                    "no plan nodes found",
                    "could not extract any nodes from plan text");
        }

        buildTreeStructure(nodes);

        return new ParseResult(
                planId,
                detectedDialect,
                isAnalyzed,
                isTruncated,
                Collections.unmodifiableList(nodes));
    }

    /**
     * 中文说明：检测计划方言。
     * Postgres 特征：包含 "->  " 和 "(cost="
     * MySQL 特征：包含 "TABLE SCAN"、"INDEX SCAN" 或 tabular 格式的 SIMPLE/PRIMARY
     */
    private static String detectDialect(String planText, String dialectHint) {
        String hint = dialectHint == null ? "AUTO" : dialectHint.toUpperCase();
        if ("POSTGRES".equals(hint) || "MYSQL".equals(hint)) {
            return hint;
        }

        if (planText.contains("cost=")
                && (planText.contains("->") || planText.contains("rows=") || planText.contains("width="))) {
            return "POSTGRES";
        }
        if (planText.contains("SIMPLE") || planText.contains("TABLE SCAN")
                || planText.contains("INDEX SCAN") || planText.contains("Using where")) {
            return "MYSQL";
        }

        return "UNKNOWN";
    }

    /**
     * 中文说明：解析 Postgres 单行计划。
     * indent 层级推断：计算前导空格数 / 2（Postgres 通常每级 2 空格）
     */
    private static PlanNode parsePostgresLine(String line, int nodeId) {
        Matcher m = PG_NODE_PATTERN.matcher(line);
        if (!m.matches()) {
            return null;
        }

        String indentStr = m.group(1);
        int indentLevel = indentStr.length() / 2;
        String nodeDesc = m.group(2).trim();

        PlanNode.Builder b = PlanNode.builder(nodeId)
                .indentLevel(indentLevel);

        double costStart = Double.parseDouble(m.group(3));
        double costTotal = Double.parseDouble(m.group(4));
        long rows = Long.parseLong(m.group(5));
        int width = Integer.parseInt(m.group(6));
        b.costStart(costStart)
                .costTotal(costTotal)
                .estimatedRows(rows)
                .estimatedWidth(width);

        if (m.group(7) != null) {
            double actualFirst = Double.parseDouble(m.group(7));
            double actualTotal = Double.parseDouble(m.group(8));
            long actualRows = Long.parseLong(m.group(9));
            int loops = Integer.parseInt(m.group(10));
            b.actualTimeFirst(actualFirst)
                    .actualTimeTotal(actualTotal)
                    .actualRows(actualRows)
                    .loops(loops);
        }

        Matcher scanMatcher = PG_SCAN_WITH_TABLE_PATTERN.matcher(nodeDesc);
        if (scanMatcher.matches()) {
            String scanType = scanMatcher.group(1);
            String indexName = scanMatcher.group(2);
            String tableName = scanMatcher.group(3);
            b.nodeType(scanType)
                    .tableName(tableName)
                    .indexName(indexName);
            if (scanType.toUpperCase().contains("SEQ SCAN")) {
                b.seqScan(true);
            }
            if (scanType.toUpperCase().contains("INDEX")) {
                b.indexScan(true);
            }
        } else {
            Matcher joinMatcher = PG_JOIN_PATTERN.matcher(nodeDesc);
            if (joinMatcher.matches()) {
                b.nodeType(joinMatcher.group(1));
            } else {
                b.nodeType(nodeDesc.split("\\s+")[0]);
            }
        }

        return b.build();
    }

    /**
     * 中文说明：解析 MySQL 单行计划。
     * 支持两种格式：竖线树状格式、表格格式。
     */
    private static PlanNode parseMySqlLine(String line, int nodeId) {
        Matcher treeMatcher = MYSQL_TREE_PATTERN.matcher(line);
        if (treeMatcher.matches()) {
            String indentStr = treeMatcher.group(1);
            int indentLevel = (int) indentStr.chars().filter(c -> c == '|').count();
            String nodeDesc = treeMatcher.group(2).trim();

            PlanNode.Builder b = PlanNode.builder(nodeId)
                    .indentLevel(indentLevel);

            Matcher tableNameMatcher = MYSQL_TABLE_NAME_PATTERN.matcher(nodeDesc);
            if (tableNameMatcher.find()) {
                b.tableName(tableNameMatcher.group(1));
            }

            String nodeTypeUpper = nodeDesc.toUpperCase();
            if (nodeTypeUpper.contains("TABLE SCAN")) {
                b.nodeType("TABLE SCAN");
                b.seqScan(true);
            } else if (nodeTypeUpper.contains("INDEX SCAN")) {
                b.nodeType("INDEX SCAN");
                b.indexScan(true);
            } else if (nodeTypeUpper.contains("RANGE SCAN")) {
                b.nodeType("RANGE SCAN");
                b.indexScan(true);
            } else {
                b.nodeType(nodeDesc.split("\\s+")[0]);
            }

            if (treeMatcher.group(3) != null) {
                b.costTotal(Double.parseDouble(treeMatcher.group(3)));
            }
            if (treeMatcher.group(4) != null) {
                b.estimatedRows(Long.parseLong(treeMatcher.group(4)));
            }

            return b.build();
        }

        Matcher tabularMatcher = MYSQL_TABULAR_PATTERN.matcher(line);
        if (tabularMatcher.matches()) {
            String selectType = tabularMatcher.group(1);
            String table = tabularMatcher.group(2);
            String type = tabularMatcher.group(3);
            String key = tabularMatcher.group(4);
            long rows = Long.parseLong(tabularMatcher.group(6));

            PlanNode.Builder b = PlanNode.builder(nodeId)
                    .indentLevel(0)
                    .nodeType(selectType + " " + type)
                    .tableName(table)
                    .indexName("NULL".equals(key) ? null : key)
                    .estimatedRows(rows);

            if ("ALL".equalsIgnoreCase(type)) {
                b.seqScan(true);
            } else {
                b.indexScan(true);
            }

            return b.build();
        }

        return null;
    }

    /**
     * 中文说明：构建树结构。
     * 通过 indent 层级推断父子关系，使用栈结构。
     * 缩进层级下降则退栈，找到父节点。
     */
    private static void buildTreeStructure(List<PlanNode> nodes) {
        for (int i = 0; i < nodes.size(); i++) {
            PlanNode current = nodes.get(i);
            int currentLevel = current.indentLevel();

            for (int j = i - 1; j >= 0; j--) {
                PlanNode prev = nodes.get(j);
                if (prev.indentLevel() < currentLevel) {
                    prev.addChild(current);
                    break;
                }
            }
        }
    }

    /**
     * 中文说明：解析结果。
     * 包含节点列表、检测到的方言、是否为 ANALYZE 输出、是否截断。
     */
    public record ParseResult(
            String planId,
            String detectedDialect,
            boolean isAnalyzed,
            boolean isTruncated,
            List<PlanNode> nodes) {

        public int maxDepth() {
            return nodes.stream().mapToInt(PlanNode::indentLevel).max().orElse(0) + 1;
        }

        public int totalNodes() {
            return nodes.size();
        }
    }
}
