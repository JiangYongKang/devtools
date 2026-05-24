package com.devtools.gqlbind;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GraphQL 文档解析器。
 * 仅解析变量绑定检查所需的子集：operation 定义、变量定义、fragment 定义、$var 引用位置。
 * 不做完整 GraphQL 语义解析，不保存 selection set 完整结构。
 *
 * 语法子集锁定（DOC 声明）：
 * - 支持 query/mutation/subscription operation 定义（可匿名，匿名名用 "Anonymous"）。
 * - 支持变量定义 ($name: Type = defaultValue)。
 * - 支持 fragment 定义与 ...FragmentName 引用。
 * - 支持 inline fragment ... on Type { ... }。
 * - 不支持 subscription 之外的高级特性（directives 参数解析等），但变量引用仍扫描。
 *
 * parse 深度守卫：通过正则分段解析，不做递归下降，天然避免栈溢出；
 * 最坏情况节点上界：MAX_OPERATIONS + MAX_FRAGMENTS，解析阶段已拒绝超限。
 *
 * 与任务 030 查询排版的差异：
 * - 030 保存完整 token 流与原始缩进；本解析器仅提取变量相关信息。
 * - 本任务不做任何 token 级格式化或缩进复写。
 */
public final class GqlBindParser {

    private static final Pattern OPERATION_DEF_PATTERN = Pattern.compile(
            "(^|\\})(\\s*)(query|mutation|subscription)");

    private static final Pattern FRAGMENT_DEF_PATTERN = Pattern.compile(
            "(^|\\})(\\s*)fragment\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+on");

    private static final Pattern SHORT_QUERY_PATTERN = Pattern.compile(
            "(^|\\})(\\s*)\\{");

    private static final Pattern VARIABLE_DEF_PATTERN = Pattern.compile(
            "\\$([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*([A-Za-z_][A-Za-z0-9_!\\[\\]]+)(?:\\s*=\\s*([^,)]+))?");

    private static final Pattern VARIABLE_REF_PATTERN = Pattern.compile("\\$([A-Za-z_][A-Za-z0-9_]*)");

    private static final String ANONYMOUS_OP_NAME = "Anonymous";

    private GqlBindParser() {
    }

    /**
     * 中文说明：解析 GraphQL 文档为 AST 快照。
     * 解析阶段检查体量上界与语法子集合法性；不做变量绑定语义检查（由 Service 层完成）。
     *
     * 体量上界检查顺序：
     * 1. 单文档最大字节 → 拒绝。
     * 2. operation 数超限 → 拒绝。
     * 3. fragment 数超限 → 拒绝。
     * 4. 单 operation 变量数超限 → 拒绝。
     *
     * @param documentId 调用方注入的文档标识
     * @param document   GraphQL 文档字符串
     * @return 解析后的不可变 GqlDocument，永不为 null
     */
    public static GqlDocument parse(String documentId, String document) {
        if (document == null || document.isBlank()) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.INVALID_FORMAT,
                    "empty document",
                    "document must not be empty");
        }

        byte[] bytes = document.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > GqlBindLimits.MAX_DOCUMENT_BYTES) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.SIZE_REJECTED,
                    "document too large",
                    "max=" + GqlBindLimits.MAX_DOCUMENT_BYTES + " bytes, actual=" + bytes.length);
        }

        List<GqlDocument.ParseError> parseErrors = new ArrayList<>();
        List<GqlDocument.GqlOperation> operations = new ArrayList<>();
        Map<String, GqlDocument.GqlFragment> fragments = new LinkedHashMap<>();

        String[] lines = document.split("\\r?\\n");

        List<DefinitionInfo> definitions = findAllDefinitions(document, lines);

        if (countOperations(definitions) > GqlBindLimits.MAX_OPERATIONS_PER_DOCUMENT) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.SIZE_REJECTED,
                    "too many operations",
                    "max=" + GqlBindLimits.MAX_OPERATIONS_PER_DOCUMENT + ", actual=" + countOperations(definitions));
        }

        if (countFragments(definitions) > GqlBindLimits.MAX_FRAGMENTS_PER_DOCUMENT) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.SIZE_REJECTED,
                    "too many fragments",
                    "max=" + GqlBindLimits.MAX_FRAGMENTS_PER_DOCUMENT + ", actual=" + countFragments(definitions));
        }

        int anonymousCount = 0;
        for (int i = 0; i < definitions.size(); i++) {
            DefinitionInfo def = definitions.get(i);
            int endOffset = (i + 1 < definitions.size()) ? definitions.get(i + 1).startOffset : document.length();

            if (def.isOperation) {
                String opName = def.name;
                if (opName == null || opName.isEmpty()) {
                    anonymousCount++;
                    opName = ANONYMOUS_OP_NAME + (anonymousCount > 1 ? "_" + anonymousCount : "");
                }

                String opBody = extractSelectionSetBody(document, def.startOffset, endOffset, def.startLine);

                List<GqlDocument.GqlVariableDefinition> varDefs = parseVariableDefinitions(
                        def.variableDefinitionsText, def.startLine);
                if (varDefs.size() > GqlBindLimits.MAX_VARIABLES_PER_OPERATION) {
                    throw new GqlBindException(
                            GqlBindException.ErrorCode.SIZE_REJECTED,
                            "too many variables in operation",
                            "operation=" + opName + ", max=" + GqlBindLimits.MAX_VARIABLES_PER_OPERATION
                                    + ", actual=" + varDefs.size());
                }

                List<GqlDocument.GqlVariableReference> varRefs = findVariableReferences(
                        opBody, "OPERATION", opName, def.startLine);

                operations.add(new GqlDocument.GqlOperation(
                        opName,
                        def.operationType,
                        def.startLine,
                        varDefs,
                        varRefs));
            } else {
                if (fragments.containsKey(def.name)) {
                    parseErrors.add(new GqlDocument.ParseError(
                            def.startLine,
                            def.startColumn,
                            "duplicate fragment name: " + def.name));
                    continue;
                }

                String fragBody = extractSelectionSetBody(document, def.startOffset, endOffset, def.startLine);
                List<GqlDocument.GqlVariableReference> varRefs = findVariableReferences(
                        fragBody, "FRAGMENT", def.name, def.startLine);
                fragments.put(def.name, new GqlDocument.GqlFragment(
                        def.name,
                        def.startLine,
                        varRefs));
            }
        }

        return new GqlDocument(documentId, operations, fragments, parseErrors);
    }

    private static int countOperations(List<DefinitionInfo> definitions) {
        int count = 0;
        for (DefinitionInfo def : definitions) {
            if (def.isOperation) {
                count++;
            }
        }
        return count;
    }

    private static int countFragments(List<DefinitionInfo> definitions) {
        int count = 0;
        for (DefinitionInfo def : definitions) {
            if (!def.isOperation) {
                count++;
            }
        }
        return count;
    }

    /**
     * 中文说明：查找文档中所有顶层定义（operation 和 fragment）。
     * 支持同一行内有多个定义，通过查找 } 后面的 operation/fragment 关键字来识别。
     */
    private static List<DefinitionInfo> findAllDefinitions(String document, String[] lines) {
        List<DefinitionInfo> result = new ArrayList<>();

        int[] lineStartOffsets = computeLineStartOffsets(lines);

        findOperationDefinitions(document, lines, lineStartOffsets, result);
        findFragmentDefinitions(document, lines, lineStartOffsets, result);
        findShortQueryDefinitions(document, lines, lineStartOffsets, result);

        result.sort((a, b) -> Integer.compare(a.startOffset, b.startOffset));

        fillVariableDefinitions(document, result);

        return result;
    }

    private static int[] computeLineStartOffsets(String[] lines) {
        int[] offsets = new int[lines.length];
        int offset = 0;
        for (int i = 0; i < lines.length; i++) {
            offsets[i] = offset;
            offset += lines[i].length() + 1;
        }
        return offsets;
    }

    private static int offsetToLine(int offset, int[] lineStartOffsets) {
        for (int i = lineStartOffsets.length - 1; i >= 0; i--) {
            if (offset >= lineStartOffsets[i]) {
                return i + 1;
            }
        }
        return 1;
    }

    private static void findOperationDefinitions(String document, String[] lines, int[] lineStartOffsets,
            List<DefinitionInfo> result) {
        Matcher m = OPERATION_DEF_PATTERN.matcher(document);
        while (m.find()) {
            String opType = m.group(3);
            int startOffset = m.start(3);
            int startLine = offsetToLine(startOffset, lineStartOffsets);
            int startColumn = startOffset - lineStartOffsets[startLine - 1] + 1;

            result.add(new DefinitionInfo(
                    true,
                    opType,
                    null,
                    null,
                    startLine,
                    startColumn,
                    "",
                    startOffset));
        }
    }

    private static void findFragmentDefinitions(String document, String[] lines, int[] lineStartOffsets,
            List<DefinitionInfo> result) {
        Matcher m = FRAGMENT_DEF_PATTERN.matcher(document);
        while (m.find()) {
            String fragName = m.group(3);
            int startOffset = m.start(2);
            int startLine = offsetToLine(startOffset, lineStartOffsets);
            int startColumn = startOffset - lineStartOffsets[startLine - 1] + 1;

            result.add(new DefinitionInfo(
                    false,
                    null,
                    fragName,
                    null,
                    startLine,
                    startColumn,
                    "",
                    startOffset));
        }
    }

    private static void findShortQueryDefinitions(String document, String[] lines, int[] lineStartOffsets,
            List<DefinitionInfo> result) {
        Matcher m = SHORT_QUERY_PATTERN.matcher(document);
        while (m.find()) {
            int startOffset = m.start(2);
            int startLine = offsetToLine(startOffset, lineStartOffsets);

            boolean overlaps = false;
            for (DefinitionInfo existing : result) {
                if (Math.abs(existing.startOffset - startOffset) < 10) {
                    overlaps = true;
                    break;
                }
            }
            if (overlaps) {
                continue;
            }

            int startColumn = startOffset - lineStartOffsets[startLine - 1] + 1;

            result.add(new DefinitionInfo(
                    true,
                    "query",
                    null,
                    null,
                    startLine,
                    startColumn,
                    "",
                    startOffset));
        }
    }

    private static void fillVariableDefinitions(String document, List<DefinitionInfo> definitions) {
        for (DefinitionInfo def : definitions) {
            if (!def.isOperation) {
                continue;
            }

            int parenStart = -1;
            int parenEnd = -1;
            int braceStart = -1;
            int depth = 0;

            for (int i = def.startOffset; i < document.length(); i++) {
                char c = document.charAt(i);
                if (c == '(' && depth == 0 && braceStart < 0) {
                    parenStart = i;
                    depth++;
                } else if (c == '(' && depth > 0) {
                    depth++;
                } else if (c == ')' && depth > 0) {
                    depth--;
                    if (depth == 0) {
                        parenEnd = i;
                    }
                } else if (c == '{' && depth == 0) {
                    braceStart = i;
                    break;
                }
            }

            if (parenStart >= 0 && parenEnd > parenStart) {
                String varText = document.substring(parenStart + 1, parenEnd);
                def.variableDefinitionsText = varText;
            }

            int nameEnd = (parenStart >= 0) ? parenStart : (braceStart >= 0 ? braceStart : def.startOffset + 100);
            String afterType = document.substring(def.startOffset + def.operationType.length(), nameEnd).trim();
            if (!afterType.isEmpty() && !afterType.startsWith("(") && !afterType.startsWith("{")) {
                int spaceIdx = afterType.indexOf(' ');
                if (spaceIdx > 0) {
                    def.name = afterType.substring(0, spaceIdx).trim();
                } else if (afterType.length() > 0) {
                    def.name = afterType.trim();
                }
            }
        }
    }

    /**
     * 中文说明：提取 selection set body（从第一个 { 开始）。
     * 用于扫描变量引用，避免将变量定义中的 $var 误判为引用。
     */
    private static String extractSelectionSetBody(String document, int startOffset, int endOffset, int startLine) {
        int braceStart = -1;
        for (int i = startOffset; i < endOffset && i < document.length(); i++) {
            if (document.charAt(i) == '{') {
                braceStart = i;
                break;
            }
        }
        if (braceStart < 0) {
            return "";
        }
        return document.substring(braceStart, Math.min(endOffset, document.length()));
    }

    /**
     * 中文说明：解析变量定义字符串为变量定义列表。
     * 变量默认值边界：仅记录 hasDefault 布尔值，不保存默认值字面量。
     */
    private static List<GqlDocument.GqlVariableDefinition> parseVariableDefinitions(
            String varDefsText, int lineNum) {
        List<GqlDocument.GqlVariableDefinition> result = new ArrayList<>();
        if (varDefsText == null || varDefsText.isBlank()) {
            return result;
        }

        Matcher m = VARIABLE_DEF_PATTERN.matcher(varDefsText);
        while (m.find()) {
            String varName = m.group(1);
            String type = m.group(2);
            boolean hasDefault = m.group(3) != null;
            result.add(new GqlDocument.GqlVariableDefinition(varName, type, hasDefault, lineNum));
        }

        return result;
    }

    /**
     * 中文说明：扫描文本段中的所有 $var 引用。
     * 为每个引用记录作用域类型（OPERATION/FRAGMENT）、作用域名、行号偏移。
     */
    private static List<GqlDocument.GqlVariableReference> findVariableReferences(
            String text, String scopeKind, String scopeName, int baseLine) {
        List<GqlDocument.GqlVariableReference> result = new ArrayList<>();
        String[] lines = text.split("\\r?\\n");

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher m = VARIABLE_REF_PATTERN.matcher(line);
            while (m.find()) {
                String varName = m.group(1);
                result.add(new GqlDocument.GqlVariableReference(
                        varName,
                        scopeKind,
                        scopeName,
                        baseLine + i,
                        m.start() + 1));
            }
        }

        return result;
    }

    private static class DefinitionInfo {
        final boolean isOperation;
        String operationType;
        String name;
        final String typeCondition;
        final int startLine;
        final int startColumn;
        String variableDefinitionsText;
        final int startOffset;

        DefinitionInfo(
                boolean isOperation,
                String operationType,
                String name,
                String typeCondition,
                int startLine,
                int startColumn,
                String variableDefinitionsText,
                int startOffset) {
            this.isOperation = isOperation;
            this.operationType = operationType;
            this.name = name;
            this.typeCondition = typeCondition;
            this.startLine = startLine;
            this.startColumn = startColumn;
            this.variableDefinitionsText = variableDefinitionsText;
            this.startOffset = startOffset;
        }
    }
}
