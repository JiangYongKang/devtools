package com.devtools.tfdiag;

import java.util.List;

/**
 * Terraform/HCL 依赖图分析响应体。
 * 单文件分析结果，包含图边、环 witness、unresolved 引用、DOT 导出等。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 仅对输入文本做静态引用分析。
 */
public record TfDiagApiResponse(
        String requestId,
        String parserVersion,
        int resourceCount,
        int moduleCount,
        int edgeCount,
        boolean hasCycle,
        boolean hasUnresolved,
        boolean truncated,
        String dotGraph,
        List<GraphEdge> edges,
        List<CycleWitness> cycleWitnesses,
        List<UnresolvedReference> unresolvedReferences,
        List<TfDiagParser.ParseFailure> parseFailures,
        boolean success) {

    /**
     * 中文说明：图边记录。
     * from: 源资源地址；
     * to: 目标资源地址；
     * type: EXPLICIT/IMPLICIT/MODULE_OUTPUT；
     * lineNumber: 引用行号。
     */
    public record GraphEdge(
            String from,
            String to,
            String type,
            int lineNumber) {
    }

    /**
     * 中文说明：环 witness 记录。
     * cycle: 循环路径，以第一个节点重复结尾；
     * witnessLength: 路径长度；
     * truncated: 是否已截断显示。
     */
    public record CycleWitness(
            List<String> cycle,
            int witnessLength,
            boolean truncated) {
    }

    /**
     * 中文说明：未解析引用记录。
     * reference: 引用目标字符串；
     * fromAddress: 引用源地址；
     * lineNumber: 引用行号；
     * column: 引用列号。
     */
    public record UnresolvedReference(
            String reference,
            String fromAddress,
            int lineNumber,
            int column) {
    }
}
