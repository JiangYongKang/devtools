package com.devtools.gqlbind;

import java.util.List;
import java.util.Map;

/**
 * GraphQL 变量绑定检查响应体（单条）。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 * 包含变量绑定表、未使用/未定义 witness、重复 operation 冲突与 parse 失败定位。
 */
public record GqlBindApiResponse(
        String documentId,
        String dialectVersion,
        String inlineFragmentRuleVersion,
        int operationCount,
        int fragmentCount,
        Map<String, OperationBinding> operationBindings,
        List<VariableWitness> unusedVariables,
        List<VariableWitness> undefinedVariables,
        List<DuplicateOperationWitness> duplicateOperations,
        List<ParseError> parseErrors,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：单 operation 的变量绑定表。
     * 记录变量名、类型、默认值（若有）、是否被引用、引用位置。
     */
    public record OperationBinding(
            String operationName,
            String operationType,
            List<VariableBinding> variableBindings,
            int variableCount,
            int referencedCount) {
    }

    /**
     * 中文说明：单变量绑定信息。
     * 包含变量名、GraphQL 类型字符串、是否有默认值、是否被引用。
     */
    public record VariableBinding(
            String variableName,
            String type,
            boolean hasDefault,
            boolean isReferenced,
            List<VariableReference> references) {
    }

    /**
     * 中文说明：变量引用位置。
     * 包含作用域类型（operation / fragment）、作用域名、行号/列号定位（若可获得）。
     */
    public record VariableReference(
            String scopeKind,
            String scopeName,
            int line,
            int column) {
    }

    /**
     * 中文说明：变量 witness（未使用或未定义）。
     * severity 取值 WARNING（未使用）或 ERROR（未定义）。
     */
    public record VariableWitness(
            String variableName,
            String severity,
            String operationName,
            String scopeKind,
            String scopeName,
            String message) {
    }

    /**
     * 中文说明：重复 operation 冲突 witness。
     * 首次出现位置与重复位置均记录，用于 CI 闸门精确定位。
     */
    public record DuplicateOperationWitness(
            String operationName,
            int firstOccurrenceLine,
            int duplicateLine,
            String severity,
            String message) {
    }

    /**
     * 中文说明：parse 失败定位。
     * 记录行号、列号与错误消息，便于 SDK 生成时跳转到对应位置。
     */
    public record ParseError(
            int line,
            int column,
            String message,
            String severity) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message) {
    }
}
