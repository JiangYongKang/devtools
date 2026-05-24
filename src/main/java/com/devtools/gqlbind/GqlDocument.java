package com.devtools.gqlbind;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GraphQL 文档 AST 快照。
 * 解析完成后为不可变对象，并发批量校验只读此快照，不做任何写操作。
 *
 * 与任务 030 查询排版的差异：
 * - 030 保存完整 token 流用于格式化缩进；本 AST 仅保留变量绑定所需字段。
 * - 本任务不做任何缩进或排版复写，职责单一。
 *
 * 并发语义：所有字段均为不可变集合，多线程只读访问安全。
 */
public final class GqlDocument {

    private final String documentId;
    private final List<GqlOperation> operations;
    private final Map<String, GqlFragment> fragments;
    private final List<ParseError> parseErrors;

    /**
     * 中文说明：构造文档 AST。
     * 所有集合参数均做不可变包装，确保快照语义。
     */
    public GqlDocument(
            String documentId,
            List<GqlOperation> operations,
            Map<String, GqlFragment> fragments,
            List<ParseError> parseErrors) {
        this.documentId = documentId;
        this.operations = operations == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(operations));
        this.fragments = fragments == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(fragments));
        this.parseErrors = parseErrors == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(parseErrors));
    }

    public String documentId() {
        return documentId;
    }

    public List<GqlOperation> operations() {
        return operations;
    }

    public Map<String, GqlFragment> fragments() {
        return fragments;
    }

    public List<ParseError> parseErrors() {
        return parseErrors;
    }

    public boolean hasParseErrors() {
        return !parseErrors.isEmpty();
    }

    /**
     * 中文说明：parse 失败定位记录。
     * 与 GqlBindApiResponse.ParseError 语义对应；解析阶段收集，Service 层直接透传。
     */
    public record ParseError(
            int line,
            int column,
            String message) {
    }

    /**
     * GraphQL Operation AST 节点。
     * 包含变量定义列表与变量引用位置列表；不保存完整 selection set。
     *
     * 作用域栈说明：每个 operation 为独立顶层作用域；fragment 引用展开时压入 fragment 作用域。
     */
    public static final class GqlOperation {
        private final String name;
        private final String operationType;
        private final int definitionLine;
        private final List<GqlVariableDefinition> variableDefinitions;
        private final List<GqlVariableReference> variableReferences;

        public GqlOperation(
                String name,
                String operationType,
                int definitionLine,
                List<GqlVariableDefinition> variableDefinitions,
                List<GqlVariableReference> variableReferences) {
            this.name = name;
            this.operationType = operationType;
            this.definitionLine = definitionLine;
            this.variableDefinitions = variableDefinitions == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(variableDefinitions));
            this.variableReferences = variableReferences == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(variableReferences));
        }

        public String name() {
            return name;
        }

        public String operationType() {
            return operationType;
        }

        public int definitionLine() {
            return definitionLine;
        }

        public List<GqlVariableDefinition> variableDefinitions() {
            return variableDefinitions;
        }

        public List<GqlVariableReference> variableReferences() {
            return variableReferences;
        }
    }

    /**
     * GraphQL Fragment AST 节点。
     * 不允许在 fragment 内静默当作 operation 变量使用；必须通过作用域标记区分。
     *
     * 变量规则版本 inline-fragment-v1.0.0：
     * - fragment 内的 $var 引用在变量绑定检查时，须标记其 scopeKind=FRAGMENT。
     * - 若 fragment 被多个 operation 引用，同一 $var 在不同 operation 作用域下独立判定。
     */
    public static final class GqlFragment {
        private final String name;
        private final int definitionLine;
        private final List<GqlVariableReference> variableReferences;

        public GqlFragment(
                String name,
                int definitionLine,
                List<GqlVariableReference> variableReferences) {
            this.name = name;
            this.definitionLine = definitionLine;
            this.variableReferences = variableReferences == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(variableReferences));
        }

        public String name() {
            return name;
        }

        public int definitionLine() {
            return definitionLine;
        }

        public List<GqlVariableReference> variableReferences() {
            return variableReferences;
        }
    }

    /**
     * GraphQL 变量定义 AST 节点。
     * 变量默认值边界：仅记录是否有默认值，不保存默认值字面量；
     * 有默认值的变量即使未被引用，也不作为严重 ERROR 报告（但仍出 WARNING）。
     */
    public static final class GqlVariableDefinition {
        private final String variableName;
        private final String type;
        private final boolean hasDefault;
        private final int definitionLine;

        public GqlVariableDefinition(
                String variableName,
                String type,
                boolean hasDefault,
                int definitionLine) {
            this.variableName = variableName;
            this.type = type;
            this.hasDefault = hasDefault;
            this.definitionLine = definitionLine;
        }

        public String variableName() {
            return variableName;
        }

        public String type() {
            return type;
        }

        public boolean hasDefault() {
            return hasDefault;
        }

        public int definitionLine() {
            return definitionLine;
        }
    }

    /**
     * GraphQL 变量引用 AST 节点。
     * 记录引用位置与所在作用域名称；用于未定义变量阻断与绑定表构建。
     */
    public static final class GqlVariableReference {
        private final String variableName;
        private final String scopeKind;
        private final String scopeName;
        private final int line;
        private final int column;

        public GqlVariableReference(
                String variableName,
                String scopeKind,
                String scopeName,
                int line,
                int column) {
            this.variableName = variableName;
            this.scopeKind = scopeKind;
            this.scopeName = scopeName;
            this.line = line;
            this.column = column;
        }

        public String variableName() {
            return variableName;
        }

        public String scopeKind() {
            return scopeKind;
        }

        public String scopeName() {
            return scopeName;
        }

        public int line() {
            return line;
        }

        public int column() {
            return column;
        }
    }
}
