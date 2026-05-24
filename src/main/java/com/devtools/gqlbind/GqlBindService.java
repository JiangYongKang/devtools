package com.devtools.gqlbind;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * GraphQL 变量绑定检查服务。
 * 职责单源：变量绑定表构建、未使用变量警告、未定义变量阻断、重复 operation 冲突检测。
 * 禁止在 Controller 或适配层复制第二套变量名相等语义。
 *
 * 与任务 030 查询排版、109 OpenAPI 边界的差异：
 * - 030 负责查询格式化缩进，本服务不做任何 token 级排版复写。
 * - 109 负责 OpenAPI $ref 语义，本服务不读取 $ref 或修改其缩进。
 * - 三包禁止跨包复写解析或语义逻辑。
 *
 * 并发批量校验语义：只读 GqlDocument AST 快照，不做任何写操作；
 * 结果按输入顺序稳定返回，诊断列表按 (line, column, code) 确定排序。
 */
@Service
public class GqlBindService {

    /**
     * 中文说明：单文档变量绑定检查入口。
     * operation/fragment 作用域栈：每个 operation 为独立顶层作用域；
     * fragment 内的 $var 引用标记为 FRAGMENT 作用域，不静默提升为 operation 变量。
     * 变量默认值边界：有默认值的变量未使用仅出 WARNING，不阻断。
     * parse 深度守卫：AST 已在解析阶段限制，本层不额外检查递归深度。
     * 最坏情况节点上界：MAX_OPERATIONS * (MAX_VARIABLES + 引用扫描)，已在解析阶段拒绝超限。
     *
     * @param documentId       调用方注入的文档标识
     * @param document         GraphQL 文档文本
     * @param failOnUndefined  true 时若存在未定义变量则抛 UNDEFINED_VARIABLE
     * @return 检查结果（永不为 null）
     */
    public AnalysisResult analyze(String documentId, String document, boolean failOnUndefined) {
        GqlDocument doc = GqlBindParser.parse(documentId, document);
        return analyzeParsed(doc, failOnUndefined);
    }

    /**
     * 中文说明：基于已解析的 GqlDocument 执行变量绑定检查。
     * 用于单测直接构造 GqlDocument 对象时复用。
     */
    public AnalysisResult analyzeParsed(GqlDocument doc, boolean failOnUndefined) {
        if (doc == null) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.INVALID_FORMAT,
                    "null document",
                    "document must not be null");
        }

        List<GqlBindApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        Map<String, GqlBindApiResponse.OperationBinding> operationBindings = new LinkedHashMap<>();
        List<GqlBindApiResponse.VariableWitness> unusedVariables = new ArrayList<>();
        List<GqlBindApiResponse.VariableWitness> undefinedVariables = new ArrayList<>();
        List<GqlBindApiResponse.DuplicateOperationWitness> duplicateOperations = new ArrayList<>();
        List<GqlBindApiResponse.ParseError> parseErrors = new ArrayList<>();

        for (GqlDocument.ParseError pe : doc.parseErrors()) {
            parseErrors.add(new GqlBindApiResponse.ParseError(
                    pe.line(),
                    pe.column(),
                    pe.message(),
                    "ERROR"));
        }

        detectDuplicateOperations(doc.operations(), duplicateOperations, diagnostics);

        for (GqlDocument.GqlOperation op : doc.operations()) {
            analyzeOperation(op, doc.fragments(), operationBindings, unusedVariables, undefinedVariables, diagnostics);
        }

        sortDiagnostics(diagnostics);
        sortVariableWitnesses(unusedVariables);
        sortVariableWitnesses(undefinedVariables);
        sortDuplicateOperations(duplicateOperations);
        sortParseErrors(parseErrors);

        boolean hasUndefinedError = !undefinedVariables.isEmpty();
        boolean hasDuplicateError = duplicateOperations.stream().anyMatch(d -> "ERROR".equals(d.severity()));
        boolean hasParseError = !parseErrors.isEmpty();

        if (failOnUndefined && hasUndefinedError) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.UNDEFINED_VARIABLE,
                    "undefined variable blocked",
                    "undefined count=" + undefinedVariables.size());
        }

        boolean success = !hasUndefinedError && !hasDuplicateError && !hasParseError;

        return new AnalysisResult(
                doc.documentId(),
                GqlBindLimits.DIALECT_VERSION,
                GqlBindLimits.INLINE_FRAGMENT_RULE_VERSION,
                doc.operations().size(),
                doc.fragments().size(),
                Collections.unmodifiableMap(operationBindings),
                Collections.unmodifiableList(unusedVariables),
                Collections.unmodifiableList(undefinedVariables),
                Collections.unmodifiableList(duplicateOperations),
                Collections.unmodifiableList(parseErrors),
                Collections.unmodifiableList(diagnostics),
                success);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读 GqlDocument AST 快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<GqlBindApiRequest> items) {
        if (items == null) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > GqlBindLimits.MAX_BATCH_ITEMS) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + GqlBindLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<GqlBindBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            GqlBindApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new GqlBindBatchApiResponse.BatchFailure(
                        i,
                        GqlBindException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.documentId(), r.document(), r.failOnUndefined()));
            } catch (GqlBindException ex) {
                results.add(null);
                failures.add(new GqlBindBatchApiResponse.BatchFailure(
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
     * 中文说明：检测重复 operation 名。
     * 重复名以 ERROR 级别报告，因为 GraphQL 规范要求 operation 名唯一。
     */
    private void detectDuplicateOperations(
            List<GqlDocument.GqlOperation> operations,
            List<GqlBindApiResponse.DuplicateOperationWitness> duplicates,
            List<GqlBindApiResponse.Diagnostic> diagnostics) {
        Map<String, Integer> firstOccurrence = new LinkedHashMap<>();
        for (GqlDocument.GqlOperation op : operations) {
            String name = op.name();
            if (firstOccurrence.containsKey(name)) {
                duplicates.add(new GqlBindApiResponse.DuplicateOperationWitness(
                        name,
                        firstOccurrence.get(name),
                        op.definitionLine(),
                        "ERROR",
                        "duplicate operation name: " + name));
                diagnostics.add(new GqlBindApiResponse.Diagnostic(
                        "DUPLICATE_OPERATION",
                        "ERROR",
                        "operation '" + name + "' defined at line " + firstOccurrence.get(name)
                                + " and " + op.definitionLine()));
            } else {
                firstOccurrence.put(name, op.definitionLine());
            }
        }
    }

    /**
     * 中文说明：分析单个 operation 的变量绑定。
     * 作用域栈说明：
     * 1. 创建 operation 变量名集合（顶层作用域）。
     * 2. 扫描 operation 内的 $var 引用，标记为 OPERATION 作用域。
     * 3. 扫描所有 fragment 内的 $var 引用，标记为 FRAGMENT 作用域（不静默提升）。
     * 4. 对每个引用，判断是否在 operation 变量集合中存在。
     * 5. 对每个定义的变量，判断是否有任何引用（含 fragment 内引用）。
     */
    private void analyzeOperation(
            GqlDocument.GqlOperation op,
            Map<String, GqlDocument.GqlFragment> fragments,
            Map<String, GqlBindApiResponse.OperationBinding> operationBindings,
            List<GqlBindApiResponse.VariableWitness> unusedVariables,
            List<GqlBindApiResponse.VariableWitness> undefinedVariables,
            List<GqlBindApiResponse.Diagnostic> diagnostics) {

        Set<String> definedVarNames = new LinkedHashSet<>();
        Map<String, GqlDocument.GqlVariableDefinition> varDefMap = new LinkedHashMap<>();
        for (GqlDocument.GqlVariableDefinition vd : op.variableDefinitions()) {
            definedVarNames.add(vd.variableName());
            varDefMap.put(vd.variableName(), vd);
        }

        Map<String, List<GqlBindApiResponse.VariableReference>> varRefsMap = new LinkedHashMap<>();
        Set<String> referencedVarNames = new LinkedHashSet<>();

        for (GqlDocument.GqlVariableReference vr : op.variableReferences()) {
            String varName = vr.variableName();
            GqlBindApiResponse.VariableReference ref = new GqlBindApiResponse.VariableReference(
                    vr.scopeKind(),
                    vr.scopeName(),
                    vr.line(),
                    vr.column());
            varRefsMap.computeIfAbsent(varName, k -> new ArrayList<>()).add(ref);
            referencedVarNames.add(varName);

            if (!definedVarNames.contains(varName)) {
                undefinedVariables.add(new GqlBindApiResponse.VariableWitness(
                        varName,
                        "ERROR",
                        op.name(),
                        vr.scopeKind(),
                        vr.scopeName(),
                        "variable $" + varName + " is not defined in operation '" + op.name()
                                + "' (referenced at " + vr.scopeKind().toLowerCase() + " '" + vr.scopeName() + "')"));
                diagnostics.add(new GqlBindApiResponse.Diagnostic(
                        "UNDEFINED_VARIABLE",
                        "ERROR",
                        "$" + varName + " undefined in operation '" + op.name()
                                + "', referenced at line " + vr.line()));
            }
        }

        for (GqlDocument.GqlFragment frag : fragments.values()) {
            for (GqlDocument.GqlVariableReference vr : frag.variableReferences()) {
                String varName = vr.variableName();
                GqlBindApiResponse.VariableReference ref = new GqlBindApiResponse.VariableReference(
                        "FRAGMENT",
                        frag.name(),
                        vr.line(),
                        vr.column());
                varRefsMap.computeIfAbsent(varName, k -> new ArrayList<>()).add(ref);
                referencedVarNames.add(varName);

                if (!definedVarNames.contains(varName)) {
                    undefinedVariables.add(new GqlBindApiResponse.VariableWitness(
                            varName,
                            "ERROR",
                            op.name(),
                            "FRAGMENT",
                            frag.name(),
                            "variable $" + varName + " is not defined in operation '" + op.name()
                                    + "' (referenced in fragment '" + frag.name() + "')"));
                    diagnostics.add(new GqlBindApiResponse.Diagnostic(
                            "UNDEFINED_VARIABLE",
                            "ERROR",
                            "$" + varName + " undefined in operation '" + op.name()
                                    + "', referenced in fragment '" + frag.name() + "'"));
                }
            }
        }

        for (GqlDocument.GqlVariableDefinition vd : op.variableDefinitions()) {
            String varName = vd.variableName();
            if (!referencedVarNames.contains(varName)) {
                String severity = vd.hasDefault() ? "WARNING" : "WARNING";
                unusedVariables.add(new GqlBindApiResponse.VariableWitness(
                        varName,
                        severity,
                        op.name(),
                        "OPERATION",
                        op.name(),
                        "variable $" + varName + " is defined but never used"
                                + (vd.hasDefault() ? " (has default value)" : "")));
                diagnostics.add(new GqlBindApiResponse.Diagnostic(
                        "UNUSED_VARIABLE",
                        severity,
                        "$" + varName + " is defined in operation '" + op.name() + "' but never referenced"));
            }
        }

        List<GqlBindApiResponse.VariableBinding> variableBindings = new ArrayList<>();
        int referencedCount = 0;
        for (GqlDocument.GqlVariableDefinition vd : op.variableDefinitions()) {
            String varName = vd.variableName();
            boolean isReferenced = referencedVarNames.contains(varName);
            if (isReferenced) {
                referencedCount++;
            }
            List<GqlBindApiResponse.VariableReference> refs = varRefsMap.getOrDefault(varName, List.of());
            variableBindings.add(new GqlBindApiResponse.VariableBinding(
                    varName,
                    vd.type(),
                    vd.hasDefault(),
                    isReferenced,
                    Collections.unmodifiableList(refs)));
        }

        operationBindings.put(op.name(), new GqlBindApiResponse.OperationBinding(
                op.name(),
                op.operationType(),
                Collections.unmodifiableList(variableBindings),
                op.variableDefinitions().size(),
                referencedCount));
    }

    /**
     * 中文说明：诊断列表确定排序。
     * 按 (severity desc, code asc, message asc) 排序，确保相同输入输出顺序稳定。
     */
    private void sortDiagnostics(List<GqlBindApiResponse.Diagnostic> diagnostics) {
        diagnostics.sort(Comparator
                .comparing((GqlBindApiResponse.Diagnostic d) -> severityOrder(d.severity()))
                .thenComparing(GqlBindApiResponse.Diagnostic::code)
                .thenComparing(GqlBindApiResponse.Diagnostic::message));
    }

    private int severityOrder(String severity) {
        return "ERROR".equals(severity) ? 0 : 1;
    }

    /**
     * 中文说明：变量 witness 确定排序。
     * 按 (operationName, variableName, scopeKind) 排序。
     */
    private void sortVariableWitnesses(List<GqlBindApiResponse.VariableWitness> witnesses) {
        witnesses.sort(Comparator
                .comparing(GqlBindApiResponse.VariableWitness::operationName)
                .thenComparing(GqlBindApiResponse.VariableWitness::variableName)
                .thenComparing(GqlBindApiResponse.VariableWitness::scopeKind));
    }

    /**
     * 中文说明：重复 operation 冲突确定排序。
     * 按 (firstOccurrenceLine, operationName) 排序。
     */
    private void sortDuplicateOperations(List<GqlBindApiResponse.DuplicateOperationWitness> duplicates) {
        duplicates.sort(Comparator
                .comparingInt(GqlBindApiResponse.DuplicateOperationWitness::firstOccurrenceLine)
                .thenComparing(GqlBindApiResponse.DuplicateOperationWitness::operationName));
    }

    /**
     * 中文说明：parse 错误确定排序。
     * 按 (line, column) 排序。
     */
    private void sortParseErrors(List<GqlBindApiResponse.ParseError> errors) {
        errors.sort(Comparator
                .comparingInt(GqlBindApiResponse.ParseError::line)
                .thenComparingInt(GqlBindApiResponse.ParseError::column));
    }

    /**
     * 中文说明：单文档分析结果。
     * 与 GqlBindApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String documentId,
            String dialectVersion,
            String inlineFragmentRuleVersion,
            int operationCount,
            int fragmentCount,
            Map<String, GqlBindApiResponse.OperationBinding> operationBindings,
            List<GqlBindApiResponse.VariableWitness> unusedVariables,
            List<GqlBindApiResponse.VariableWitness> undefinedVariables,
            List<GqlBindApiResponse.DuplicateOperationWitness> duplicateOperations,
            List<GqlBindApiResponse.ParseError> parseErrors,
            List<GqlBindApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 GqlBindBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<GqlBindBatchApiResponse.BatchFailure> partialFailures) {
    }
}
