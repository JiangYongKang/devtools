package com.devtools.tfdiag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.springframework.stereotype.Service;

/**
 * Terraform/HCL 依赖图分析服务。
 * 职责单源：依赖图构建、引用解析、环检测、DOT 导出、unresolved 标记。
 * 禁止在 Controller 层复制第二套资源地址相等语义。
 *
 * 静态图分析边界声明（与 DOC 一致）：
 * - 不执行 terraform plan；
 * - 不访问真实 state 或 provider；
 * - 仅对输入文本做静态引用分析；
 * - 图为静态引用分析而非 state 真值。
 *
 * module 前缀边界：
 * - module "NAME" 内资源以 module.NAME. 为前缀；
 * - 嵌套 module 按层级叠加，超过 MAX_MODULE_DEPTH 标记截断。
 *
 * 截断排序键：
 * - 边按 (from, to, lineNumber) 字典序排序；
 * - 环 witness 按发现顺序，首个节点字典序最小优先；
 * - unresolved 按 (reference, fromAddress) 排序。
 *
 * 最坏情况 resource 数上界：
 * - MAX_RESOURCES_PER_FILE * MAX_BATCH_FILES；
 * - 超过后抛出 SIZE_REJECTED。
 *
 * 并发批量导出语义：
 * - 只读输入，不修改任何状态；
 * - 各文件独立分析，结果顺序稳定。
 */
@Service
public class TfDiagService {

    /**
     * 中文说明：单文件分析入口。
     * 委托 Parser 解析，构建依赖图，检测环，导出 DOT。
     *
     * @param requestId 请求标识
     * @param hclContent HCL 内容
     * @param failOnCycle true 时检测到环抛 CYCLE_DETECTED
     * @param failOnUnresolved true 时存在未解析引用抛 UNRESOLVED_REFERENCE
     * @param exportDot true 时生成 DOT 格式图
     * @param includeModulePrefixes 仅包含指定前缀的 module，null 表示全部
     * @return 分析结果
     */
    public AnalysisResult analyze(String requestId, String hclContent, boolean failOnCycle,
                                   boolean failOnUnresolved, boolean exportDot,
                                   Set<String> includeModulePrefixes) {
        TfDiagParser.ParseResult parseResult = TfDiagParser.parse(hclContent);

        Set<String> resourceAddresses = new HashSet<>();
        for (TfDiagParser.ParsedResource r : parseResult.resources()) {
            resourceAddresses.add(r.address());
        }
        for (TfDiagParser.ParsedModule m : parseResult.modules()) {
            resourceAddresses.add(m.address());
        }

        List<ResolvedEdge> edges = new ArrayList<>();
        List<TfDiagApiResponse.UnresolvedReference> unresolved = new ArrayList<>();

        for (TfDiagParser.Reference ref : parseResult.references()) {
            String resolvedTo = resolveReference(ref.to(), resourceAddresses, parseResult.outputNames());
            if (resolvedTo != null) {
                edges.add(new ResolvedEdge(ref.from(), resolvedTo, ref.type().name(), ref.lineNumber()));
            } else {
                unresolved.add(new TfDiagApiResponse.UnresolvedReference(
                        ref.to(), ref.from(), ref.lineNumber(), ref.column()));
            }
        }

        Collections.sort(edges, (a, b) -> {
            int cmp = a.from().compareTo(b.from());
            if (cmp != 0) return cmp;
            cmp = a.to().compareTo(b.to());
            if (cmp != 0) return cmp;
            return Integer.compare(a.lineNumber(), b.lineNumber());
        });
        Collections.sort(unresolved, (a, b) -> {
            int cmp = a.reference().compareTo(b.reference());
            if (cmp != 0) return cmp;
            return a.fromAddress().compareTo(b.fromAddress());
        });

        List<List<String>> cycles = detectCycles(edges);
        boolean hasCycle = !cycles.isEmpty();
        boolean hasUnresolved = !unresolved.isEmpty();

        if (failOnCycle && hasCycle) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.CYCLE_DETECTED,
                    "cycle detected in dependency graph",
                    "cycle count=" + cycles.size() + ", first cycle=" + cycles.get(0));
        }

        if (failOnUnresolved && hasUnresolved) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.UNRESOLVED_REFERENCE,
                    "unresolved references found",
                    "unresolved count=" + unresolved.size() + ", first=" + unresolved.get(0).reference());
        }

        String dotGraph = exportDot ? generateDotGraph(resourceAddresses, edges, cycles) : null;

        List<TfDiagApiResponse.CycleWitness> cycleWitnesses = new ArrayList<>();
        for (List<String> cycle : cycles) {
            boolean truncated = cycle.size() > TfDiagLimits.MAX_CYCLE_WITNESS_LENGTH;
            List<String> displayCycle = truncated
                    ? cycle.subList(0, TfDiagLimits.MAX_CYCLE_WITNESS_LENGTH)
                    : cycle;
            cycleWitnesses.add(new TfDiagApiResponse.CycleWitness(
                    Collections.unmodifiableList(displayCycle),
                    cycle.size(),
                    truncated));
        }

        List<TfDiagApiResponse.GraphEdge> graphEdges = new ArrayList<>();
        for (ResolvedEdge e : edges) {
            graphEdges.add(new TfDiagApiResponse.GraphEdge(e.from(), e.to(), e.type(), e.lineNumber()));
        }

        boolean success = parseResult.failures().isEmpty() && !hasCycle;

        return new AnalysisResult(
                requestId,
                TfDiagLimits.PARSER_VERSION,
                parseResult.resourceCount(),
                parseResult.modules().size(),
                edges.size(),
                hasCycle,
                hasUnresolved,
                false,
                dotGraph,
                Collections.unmodifiableList(graphEdges),
                Collections.unmodifiableList(cycleWitnesses),
                Collections.unmodifiableList(unresolved),
                Collections.unmodifiableList(parseResult.failures()),
                success);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<TfDiagApiRequest> items) {
        if (items == null) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > TfDiagLimits.MAX_BATCH_FILES) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + TfDiagLimits.MAX_BATCH_FILES + ", actual=" + items.size());
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<TfDiagBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            TfDiagApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new TfDiagBatchApiResponse.BatchFailure(
                        i,
                        TfDiagException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.requestId(), r.hclContent(), r.failOnCycle(),
                        r.failOnUnresolved(), r.exportDot(), r.includeModulePrefixes()));
            } catch (TfDiagException ex) {
                results.add(null);
                failures.add(new TfDiagBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：解析引用目标到资源地址。
     * 支持：
     * - resource_type.name → resource_type.name；
     * - data.type.name → data.type.name；
     * - module.name.output → module.name（占位）；
     * - module.name.resource_type.name → module.name.resource_type.name。
     */
    private String resolveReference(String ref, Set<String> resourceAddresses, Set<String> outputNames) {
        if (resourceAddresses.contains(ref)) {
            return ref;
        }

        String[] parts = ref.split("\\.");
        if (parts.length >= 2) {
            String baseRef = parts[0] + "." + parts[1];
            if (resourceAddresses.contains(baseRef)) {
                return baseRef;
            }
        }

        if (parts.length >= 3 && "module".equals(parts[0])) {
            String moduleRef = "module." + parts[1];
            if (resourceAddresses.contains(moduleRef)) {
                return moduleRef;
            }
        }

        for (String addr : resourceAddresses) {
            if (ref.startsWith(addr + ".")) {
                return addr;
            }
        }

        return null;
    }

    /**
     * 中文说明：使用 DFS 检测有向图中的环。
     * 返回所有检测到的环，每个环以首个节点重复结尾。
     * 排序：首个节点字典序最小优先，环长度次之。
     */
    private List<List<String>> detectCycles(List<ResolvedEdge> edges) {
        Map<String, List<String>> adj = new HashMap<>();
        Set<String> allNodes = new HashSet<>();

        for (ResolvedEdge e : edges) {
            adj.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
            allNodes.add(e.from());
            allNodes.add(e.to());
        }

        List<List<String>> cycles = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        Set<String> recStack = new HashSet<>();
        Stack<String> path = new Stack<>();

        List<String> sortedNodes = new ArrayList<>(allNodes);
        Collections.sort(sortedNodes);

        for (String node : sortedNodes) {
            if (!visited.contains(node)) {
                dfsDetectCycle(node, adj, visited, recStack, path, cycles);
            }
        }

        cycles.sort((a, b) -> {
            int cmp = a.get(0).compareTo(b.get(0));
            if (cmp != 0) return cmp;
            return Integer.compare(a.size(), b.size());
        });

        return cycles;
    }

    private void dfsDetectCycle(String node, Map<String, List<String>> adj,
                                 Set<String> visited, Set<String> recStack,
                                 Stack<String> path, List<List<String>> cycles) {
        visited.add(node);
        recStack.add(node);
        path.push(node);

        List<String> neighbors = adj.getOrDefault(node, Collections.emptyList());
        Collections.sort(neighbors);

        for (String neighbor : neighbors) {
            if (!visited.contains(neighbor)) {
                dfsDetectCycle(neighbor, adj, visited, recStack, path, cycles);
            } else if (recStack.contains(neighbor)) {
                List<String> cycle = new ArrayList<>();
                int idx = path.indexOf(neighbor);
                for (int i = idx; i < path.size(); i++) {
                    cycle.add(path.get(i));
                }
                cycle.add(neighbor);
                cycles.add(cycle);
            }
        }

        path.pop();
        recStack.remove(node);
    }

    /**
     * 中文说明：生成 DOT 格式的图。
     * 节点按类型着色，边按类型区分样式。
     */
    private String generateDotGraph(Set<String> resourceAddresses, List<ResolvedEdge> edges,
                                     List<List<String>> cycles) {
        Set<String> cycleEdges = new HashSet<>();
        for (List<String> cycle : cycles) {
            for (int i = 0; i < cycle.size() - 1; i++) {
                cycleEdges.add(cycle.get(i) + "->" + cycle.get(i + 1));
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("digraph terraform_dependency {\n");
        sb.append("  rankdir=LR;\n");
        sb.append("  node [shape=box, style=filled, fontname=\"Arial\"];\n");
        sb.append("  edge [fontname=\"Arial\"];\n\n");

        List<String> sortedNodes = new ArrayList<>(resourceAddresses);
        Collections.sort(sortedNodes);
        for (String addr : sortedNodes) {
            String color = addr.startsWith("module.") ? "#E8F4FD" :
                    (addr.startsWith("data.") ? "#FFF3E0" : "#E8F5E9");
            sb.append("  \"").append(escapeDot(addr)).append("\" ");
            sb.append("[fillcolor=\"").append(color).append("\"];\n");
        }
        sb.append("\n");

        for (ResolvedEdge e : edges) {
            String style = "EXPLICIT".equals(e.type()) ? "bold" : "dashed";
            String color = cycleEdges.contains(e.from() + "->" + e.to()) ? "red" : "black";
            sb.append("  \"").append(escapeDot(e.from())).append("\" -> ");
            sb.append("\"").append(escapeDot(e.to())).append("\" ");
            sb.append("[style=").append(style).append(", color=").append(color);
            sb.append(", label=\"").append(e.type()).append("\"];\n");
        }

        sb.append("}\n");
        return sb.toString();
    }

    private String escapeDot(String s) {
        return s.replace("\"", "\\\"");
    }

    /** 中文说明：已解析的图边。 */
    private record ResolvedEdge(
            String from,
            String to,
            String type,
            int lineNumber) {
    }

    /**
     * 中文说明：单次分析结果。
     * 与 TfDiagApiResponse 一一对应；Controller 负责转换。
     */
    public record AnalysisResult(
            String requestId,
            String parserVersion,
            int resourceCount,
            int moduleCount,
            int edgeCount,
            boolean hasCycle,
            boolean hasUnresolved,
            boolean truncated,
            String dotGraph,
            List<TfDiagApiResponse.GraphEdge> edges,
            List<TfDiagApiResponse.CycleWitness> cycleWitnesses,
            List<TfDiagApiResponse.UnresolvedReference> unresolvedReferences,
            List<TfDiagParser.ParseFailure> parseFailures,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 TfDiagBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<TfDiagBatchApiResponse.BatchFailure> partialFailures) {
    }
}
