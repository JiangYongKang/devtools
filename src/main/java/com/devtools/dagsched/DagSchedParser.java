package com.devtools.dagsched;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DAG 依赖文本解析器。
 * 依赖解析、节点相等语义、边去重单源实现，禁止在 Service/Controller 复制第二套。
 *
 * 支持的依赖语法子集：
 * - task_a >> task_b              : 单条边，a 先于 b
 * - task_a >> task_b >> task_c   : 链式声明 a->b, b->c
 * - task_a, task_b >> task_c     : a->c, b->c（并列依赖）
 * - task_a >> task_b, task_c     : a->b, a->c（并列依赖）
 *
 * 注释规则：行首 # 或 // 开头为注释行，跳过解析。
 *
 * 并发语义：纯函数，无状态，线程安全。
 */
public final class DagSchedParser {

    private static final Pattern DEP_PATTERN = Pattern.compile("\\s*>>\\s*");
    private static final Pattern SPLIT_PATTERN = Pattern.compile("\\s*,\\s*");
    private static final Pattern NODE_NAME_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_\\-]*$");

    private DagSchedParser() {
    }

    /**
     * 中文说明：解析依赖文本，返回 ParsedDAG。
     * 边去重规则：使用 LinkedHashSet 存储边，自动去重，保留首次出现顺序。
     * 并列稳定排序键：节点名称字典序，确保相同输入解析结果确定。
     *
     * 体量检查：节点数超 MAX_NODES 或边数超 MAX_EDGES 时抛 SIZE_REJECTED。
     * 最坏情况节点数：文本中每行声明的节点数之和，解析阶段已拒绝超限。
     * 最坏情况边数：链式声明 n 个节点产生 n-1 条边，并列声明产生 m*n 条边。
     *
     * @param dagId DAG 标识
     * @param depText 依赖文本，每行一条依赖声明
     * @return 解析后的 DAG 结构
     */
    public static ParsedDag parse(String dagId, String depText) {
        if (depText == null || depText.isBlank()) {
            return new ParsedDag(
                    dagId,
                    Collections.emptySet(),
                    Collections.emptySet(),
                    Collections.emptyList(),
                    false);
        }

        Set<String> allNodes = new LinkedHashSet<>();
        Set<Edge> edges = new LinkedHashSet<>();
        List<DagSchedApiResponse.IllegalRef> illegalRefs = new ArrayList<>();
        boolean truncated = false;

        String[] lines = depText.split("\\r?\\n");
        int lineNum = 0;

        for (String line : lines) {
            lineNum++;
            String trimmed = line.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                continue;
            }

            if (trimmed.length() > DagSchedLimits.MAX_LINE_CHARS) {
                truncated = true;
                trimmed = trimmed.substring(0, DagSchedLimits.MAX_LINE_CHARS);
            }

            try {
                parseLine(trimmed, lineNum, allNodes, edges, illegalRefs);
            } catch (DagSchedException ex) {
                throw ex;
            }

            if (allNodes.size() > DagSchedLimits.MAX_NODES) {
                throw new DagSchedException(
                        DagSchedException.ErrorCode.SIZE_REJECTED,
                        "节点数超过上界",
                        "maxNodes=" + DagSchedLimits.MAX_NODES + ", actual=" + allNodes.size());
            }
            if (edges.size() > DagSchedLimits.MAX_EDGES) {
                throw new DagSchedException(
                        DagSchedException.ErrorCode.SIZE_REJECTED,
                        "边数超过上界",
                        "maxEdges=" + DagSchedLimits.MAX_EDGES + ", actual=" + edges.size());
            }
        }

        List<String> sortedNodes = new ArrayList<>(allNodes);
        Collections.sort(sortedNodes);
        Set<String> sortedNodeSet = new LinkedHashSet<>(sortedNodes);

        return new ParsedDag(
                dagId,
                sortedNodeSet,
                edges,
                Collections.unmodifiableList(illegalRefs),
                truncated);
    }

    /**
     * 中文说明：解析单行依赖声明。
     * 支持链式和并列语法：
     * - a >> b >> c 解析为 (a,b), (b,c)
     * - a, b >> c 解析为 (a,c), (b,c)
     * - a >> b, c 解析为 (a,b), (a,c)
     *
     * 非法节点引用检测：边中引用的节点名若不符合命名规则，记录到 illegalRefs。
     */
    private static void parseLine(
            String line,
            int lineNum,
            Set<String> allNodes,
            Set<Edge> edges,
            List<DagSchedApiResponse.IllegalRef> illegalRefs) {

        String[] parts = DEP_PATTERN.split(line);
        if (parts.length < 2) {
            throw new DagSchedException(
                    DagSchedException.ErrorCode.INVALID_DEP_SYNTAX,
                    "依赖语法错误",
                    "line " + lineNum + ": expected '>>' operator in: " + line);
        }

        for (int i = 0; i < parts.length - 1; i++) {
            String leftPart = parts[i].trim();
            String rightPart = parts[i + 1].trim();

            List<String> leftNodes = splitNodes(leftPart, lineNum, illegalRefs);
            List<String> rightNodes = splitNodes(rightPart, lineNum, illegalRefs);

            allNodes.addAll(leftNodes);
            allNodes.addAll(rightNodes);

            for (String from : leftNodes) {
                for (String to : rightNodes) {
                    edges.add(new Edge(from, to));
                }
            }
        }
    }

    /**
     * 中文说明：分割逗号分隔的节点列表。
     * 并列稳定排序键：按字典序返回节点列表，确保结果确定性。
     * 非法节点名检测：长度或格式不符合要求的节点名被记录到 illegalRefs。
     */
    private static List<String> splitNodes(
            String part,
            int lineNum,
            List<DagSchedApiResponse.IllegalRef> illegalRefs) {

        String[] nodeNames = SPLIT_PATTERN.split(part);
        List<String> result = new ArrayList<>();
        for (String name : nodeNames) {
            String trimmed = name.trim();
            if (!trimmed.isEmpty()) {
                if (!isValidNodeName(trimmed)) {
                    illegalRefs.add(new DagSchedApiResponse.IllegalRef(trimmed, null, trimmed, lineNum));
                } else {
                    result.add(trimmed);
                }
            }
        }
        Collections.sort(result);
        return result;
    }

    /**
     * 中文说明：验证节点名称格式。
     * 合法节点名：字母或下划线开头，后续字母、数字、下划线、减号。
     */
    private static boolean isValidNodeName(String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (name.length() > DagSchedLimits.MAX_NODE_NAME_LENGTH) {
            return false;
        }
        Matcher matcher = NODE_NAME_PATTERN.matcher(name);
        return matcher.matches();
    }

    /**
     * 中文说明：边记录类型。
     * 节点相等语义：字符串相等，禁止在其他包复写此逻辑。
     */
    public record Edge(String from, String to) {
        public Edge {
            if (from == null || to == null) {
                throw new IllegalArgumentException("from/to must not be null");
            }
        }
    }

    /**
     * 中文说明：解析后的 DAG 结构。
     * 节点已按字典序排序，边已去重。
     */
    public record ParsedDag(
            String dagId,
            Set<String> nodes,
            Set<Edge> edges,
            List<DagSchedApiResponse.IllegalRef> illegalRefs,
            boolean truncated) {

        public ParsedDag {
            nodes = Collections.unmodifiableSet(nodes != null ? nodes : Collections.emptySet());
            edges = Collections.unmodifiableSet(edges != null ? edges : Collections.emptySet());
            illegalRefs = Collections.unmodifiableList(illegalRefs != null ? illegalRefs : Collections.emptyList());
        }

        public boolean isEmpty() {
            return nodes.isEmpty() && edges.isEmpty();
        }
    }
}
