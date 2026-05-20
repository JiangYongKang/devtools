package com.devtools.openapifmt;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.hutool.core.util.StrUtil;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class OpenApiFormatService {

    public static final int MAX_PATH_DEPTH = 10;
    public static final int MAX_SCHEMA_NODES = 1000;
    public static final int MAX_PATHS = 100;
    public static final int MAX_BATCH_FILES = 50;
    public static final int MAX_REF_DEPTH = 20;
    public static final String SUPPORTED_VERSION = "3.0";
    public static final String TOOL_VERSION = "openapifmt-v1.0";

    /**
     * 校验并格式化 OpenAPI 文档
     * ref 深度守卫：通过 refDepth 计数器限制，超过 MAX_REF_DEPTH 抛出异常
     * 循环检测策略：使用 visitedRefs 集合记录已访问的引用路径，发现重复即判定循环
     * 排版：默认不保留注释，使用标准缩进格式化
     * 最坏情况：节点数上限 MAX_SCHEMA_NODES，字节无硬上界但由节点数间接限制
     */
    public ValidationResponse validateAndFormat(ValidationRequest request) {
        List<String> documents = request.documents();
        if (documents == null || documents.isEmpty()) {
            return ValidationResponse.success("", List.of(), TOOL_VERSION);
        }

        if (documents.size() > MAX_BATCH_FILES) {
            throw new OpenApiFormatException(
                    OpenApiFormatException.ErrorCode.BATCH_LIMIT_EXCEEDED,
                    "Batch file limit exceeded",
                    "Max files: " + MAX_BATCH_FILES + ", actual: " + documents.size()
            );
        }

        List<Diagnostic> syntaxErrors = new ArrayList<>();
        List<Diagnostic> semanticWarnings = new ArrayList<>();
        List<String> formattedDocs = new ArrayList<>();
        List<Integer> failedIndexes = new ArrayList<>();
        List<JSONObject> parsedDocs = new ArrayList<>();

        for (int i = 0; i < documents.size(); i++) {
            String doc = documents.get(i);
            try {
                JSONObject parsed = parseDocument(doc);
                parsedDocs.add(parsed);

                List<Diagnostic> errors = validateStructure(parsed, new HashSet<>(), 0, "$", i, parsed);
                syntaxErrors.addAll(errors);

                if (errors.isEmpty()) {
                    List<Diagnostic> warnings = validateSemantics(parsed, i);
                    semanticWarnings.addAll(warnings);

                    String formatted = formatDocument(parsed, request.options());
                    formattedDocs.add(formatted);
                } else {
                    failedIndexes.add(i);
                }
            } catch (OpenApiFormatException e) {
                syntaxErrors.add(Diagnostic.error(
                        e.getErrorCode().name().toLowerCase(),
                        e.getMessage(),
                        e.getDetail(),
                        "$",
                        i
                ));
                failedIndexes.add(i);
            }
        }

        Collections.sort(syntaxErrors, this::compareDiagnostics);
        Collections.sort(semanticWarnings, this::compareDiagnostics);

        boolean truncated = syntaxErrors.size() > 100 || semanticWarnings.size() > 100;
        if (syntaxErrors.size() > 100) {
            syntaxErrors = syntaxErrors.subList(0, 100);
        }
        if (semanticWarnings.size() > 100) {
            semanticWarnings = semanticWarnings.subList(0, 100);
        }

        String mergedDoc = null;
        if (request.options() != null && request.options().mergeDocuments() && !parsedDocs.isEmpty()) {
            mergedDoc = mergeDocuments(parsedDocs, request.options());
        } else if (!formattedDocs.isEmpty()) {
            mergedDoc = formattedDocs.get(0);
        }

        return new ValidationResponse(
                failedIndexes.isEmpty(),
                TOOL_VERSION,
                mergedDoc,
                formattedDocs,
                syntaxErrors,
                semanticWarnings,
                syntaxErrors.size() + semanticWarnings.size(),
                truncated,
                failedIndexes,
                null,
                generateGatewayMappings(parsedDocs)
        );
    }

    /**
     * 解析文档，支持 JSON 和 YAML 格式
     * 并发批量校验：每个文档独立解析，解析树不可变，线程安全
     */
    private JSONObject parseDocument(String doc) {
        if (doc.trim().startsWith("{")) {
            try {
                return JSONUtil.parseObj(doc);
            } catch (Exception e) {
                throw new OpenApiFormatException(
                        OpenApiFormatException.ErrorCode.INVALID_JSON,
                        "Invalid JSON format",
                        e.getMessage()
                );
            }
        } else {
            try {
                Map<String, Object> map = parseYamlToMap(doc);
                return new JSONObject(map);
            } catch (Exception e) {
                throw new OpenApiFormatException(
                        OpenApiFormatException.ErrorCode.INVALID_YAML,
                        "Invalid YAML format",
                        e.getMessage()
                );
            }
        }
    }

    private Map<String, Object> parseYamlToMap(String yaml) {
        Map<String, Object> result = new LinkedHashMap<>();
        String[] lines = yaml.split("\n");
        Deque<Map<String, Object>> stack = new ArrayDeque<>();
        Deque<Integer> indentStack = new ArrayDeque<>();
        stack.push(result);
        indentStack.push(-1);

        for (String line : lines) {
            if (line.trim().isEmpty() || line.trim().startsWith("#")) {
                continue;
            }

            int indent = 0;
            while (indent < line.length() && line.charAt(indent) == ' ') {
                indent++;
            }

            while (indent <= indentStack.peek()) {
                stack.pop();
                indentStack.pop();
            }

            String content = line.trim();
            if (content.contains(":")) {
                int colonIdx = content.indexOf(':');
                String key = content.substring(0, colonIdx).trim();
                String value = content.substring(colonIdx + 1).trim();

                if (value.isEmpty()) {
                    Map<String, Object> nested = new LinkedHashMap<>();
                    stack.peek().put(key, nested);
                    stack.push(nested);
                    indentStack.push(indent);
                } else {
                    stack.peek().put(key, parseValue(value));
                }
            }
        }
        return result;
    }

    private Object parseValue(String value) {
        if ("true".equals(value)) return true;
        if ("false".equals(value)) return false;
        if ("null".equals(value)) return null;
        if (value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        if (value.startsWith("'") && value.endsWith("'")) {
            return value.substring(1, value.length() - 1);
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e1) {
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException e2) {
                return value;
            }
        }
    }

    /**
     * 验证 OpenAPI 结构
     * ref 深度守卫：通过 refDepth 参数追踪，超过 MAX_REF_DEPTH 抛出异常
     * 循环检测：使用 visitedRefs 集合记录当前遍历链中已遇到的引用
     */
    private List<Diagnostic> validateStructure(JSONObject obj, Set<String> visitedRefs, int refDepth, String jsonPath, int fileIndex, JSONObject rootDoc) {
        List<Diagnostic> errors = new ArrayList<>();

        if (refDepth > MAX_REF_DEPTH) {
            throw new OpenApiFormatException(
                    OpenApiFormatException.ErrorCode.REF_DEPTH_EXCEEDED,
                    "Reference depth limit exceeded",
                    "Max ref depth: " + MAX_REF_DEPTH + ", path: " + jsonPath
            );
        }

        if (obj.size() > MAX_SCHEMA_NODES) {
            throw new OpenApiFormatException(
                    OpenApiFormatException.ErrorCode.NODE_LIMIT_EXCEEDED,
                    "Schema node limit exceeded",
                    "Max nodes: " + MAX_SCHEMA_NODES + ", path: " + jsonPath
            );
        }

        if (obj.containsKey("$ref")) {
            String ref = obj.getStr("$ref");
            if (visitedRefs.contains(ref)) {
                throw new OpenApiFormatException(
                        OpenApiFormatException.ErrorCode.CYCLIC_REF,
                        "Cyclic reference detected",
                        "Reference cycle: " + ref + " at path: " + jsonPath
                );
            }
            visitedRefs.add(ref);

            if (ref.startsWith("#")) {
                JSONObject refTarget = resolveRef(rootDoc, ref);
                if (refTarget != null) {
                    errors.addAll(validateStructure(refTarget, new HashSet<>(visitedRefs), refDepth + 1, ref, fileIndex, rootDoc));
                }
            }
        }

        if (jsonPath.equals("$") && obj.containsKey("openapi")) {
            String version = obj.getStr("openapi");
            if (!version.startsWith(SUPPORTED_VERSION)) {
                errors.add(Diagnostic.error(
                        "unsupported-version",
                        "Unsupported OpenAPI version",
                        "Supported: " + SUPPORTED_VERSION + ".x, actual: " + version,
                        "$.openapi",
                        fileIndex
                ));
            }
        }

        if (jsonPath.equals("$") && obj.containsKey("paths")) {
            JSONObject paths = obj.getJSONObject("paths");
            if (paths != null && paths.size() > MAX_PATHS) {
                throw new OpenApiFormatException(
                        OpenApiFormatException.ErrorCode.PATH_DEPTH_EXCEEDED,
                        "Paths count limit exceeded",
                        "Max paths: " + MAX_PATHS + ", actual: " + paths.size()
                );
            }
        }

        for (String key : obj.keySet()) {
            Object value = obj.get(key);
            String newPath = jsonPath + "." + key;

            if (newPath.split("/").length > MAX_PATH_DEPTH) {
                errors.add(Diagnostic.error(
                        "path-depth-exceeded",
                        "Path depth limit exceeded",
                        "Max depth: " + MAX_PATH_DEPTH + ", path: " + newPath,
                        newPath,
                        fileIndex
                ));
                continue;
            }

            if (value instanceof JSONObject) {
                Set<String> newVisitedRefs = new HashSet<>(visitedRefs);
                errors.addAll(validateStructure((JSONObject) value, newVisitedRefs, refDepth + 1, newPath, fileIndex, rootDoc));
            } else if (value instanceof List) {
                List<?> list = (List<?>) value;
                for (int i = 0; i < list.size(); i++) {
                    Object item = list.get(i);
                    if (item instanceof JSONObject) {
                        Set<String> newVisitedRefs = new HashSet<>(visitedRefs);
                        errors.addAll(validateStructure((JSONObject) item, newVisitedRefs, refDepth + 1, newPath + "[" + i + "]", fileIndex, rootDoc));
                    }
                }
            }
        }

        return errors;
    }

    /**
     * 解析 JSON Pointer 引用，返回目标对象
     */
    private JSONObject resolveRef(JSONObject root, String ref) {
        if (!ref.startsWith("#")) {
            return null;
        }
        String path = ref.substring(1);
        if (path.isEmpty()) {
            return root;
        }
        String[] parts = path.split("/");
        Object current = root;
        for (String part : parts) {
            if (part.isEmpty()) continue;
            part = part.replace("~1", "/").replace("~0", "~");
            if (current instanceof JSONObject) {
                current = ((JSONObject) current).get(part);
            } else {
                return null;
            }
        }
        return current instanceof JSONObject ? (JSONObject) current : null;
    }

    /**
     * 语义校验：检查 operationId、参数冲突、弃用字段等
     */
    private List<Diagnostic> validateSemantics(JSONObject obj, int fileIndex) {
        List<Diagnostic> warnings = new ArrayList<>();

        if (obj.containsKey("paths")) {
            JSONObject paths = obj.getJSONObject("paths");
            if (paths != null) {
                for (String path : paths.keySet()) {
                    JSONObject pathItem = paths.getJSONObject(path);
                    if (pathItem != null) {
                        for (String method : Arrays.asList("get", "post", "put", "delete", "patch", "options", "head")) {
                            if (pathItem.containsKey(method)) {
                                JSONObject operation = pathItem.getJSONObject(method);
                                if (operation != null) {
                                    if (!operation.containsKey("operationId")) {
                                        warnings.add(Diagnostic.warning(
                                                "missing-operation-id",
                                                "Missing operationId",
                                                "Operation " + method.toUpperCase() + " " + path + " is missing operationId",
                                                "$.paths." + path + "." + method,
                                                fileIndex
                                        ));
                                    }

                                    if (operation.containsKey("parameters")) {
                                        List<?> params = operation.getBeanList("parameters", Object.class);
                                        Set<String> paramNames = new HashSet<>();
                                        for (Object p : params) {
                                            if (p instanceof JSONObject) {
                                                JSONObject param = (JSONObject) p;
                                                String name = param.getStr("name");
                                                String in = param.getStr("in");
                                                String key = name + ":" + in;
                                                if (paramNames.contains(key)) {
                                                    warnings.add(Diagnostic.warning(
                                                            "conflicting-parameter",
                                                            "Conflicting parameter definition",
                                                            "Parameter " + name + " in " + in + " is defined multiple times",
                                                            "$.paths." + path + "." + method + ".parameters",
                                                            fileIndex
                                                    ));
                                                }
                                                paramNames.add(key);
                                            }
                                        }
                                    }

                                    if (operation.containsKey("deprecated") && operation.getBool("deprecated")) {
                                        if (!operation.containsKey("description") || !operation.getStr("description").contains("deprecated")) {
                                            warnings.add(Diagnostic.warning(
                                                    "deprecated-without-description",
                                                    "Deprecated operation lacks deprecation description",
                                                    "Operation " + method.toUpperCase() + " " + path + " is marked deprecated but has no deprecation description",
                                                    "$.paths." + path + "." + method,
                                                    fileIndex
                                            ));
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return warnings;
    }

    /**
     * 格式化文档输出
     * preserveComments：当前实现不保留注释，仅结构化格式化
     */
    private String formatDocument(JSONObject obj, ValidationRequest.FormatOptions options) {
        if (options == null) {
            return obj.toStringPretty();
        }

        int indentSize = options.indentSize() > 0 ? options.indentSize() : 2;
        String jsonStr = obj.toStringPretty();

        if (options.outputFormat() != null && "yaml".equalsIgnoreCase(options.outputFormat())) {
            return convertJsonToYaml(jsonStr, indentSize);
        }

        return jsonStr;
    }

    private String convertJsonToYaml(String jsonStr, int indentSize) {
        JSONObject obj = JSONUtil.parseObj(jsonStr);
        StringBuilder sb = new StringBuilder();
        appendYamlObject(sb, obj, 0, indentSize);
        return sb.toString();
    }

    private void appendYamlObject(StringBuilder sb, JSONObject obj, int level, int indentSize) {
        String indent = StrUtil.repeat(' ', level * indentSize);
        for (String key : obj.keySet()) {
            Object value = obj.get(key);
            sb.append(indent).append(key).append(":");

            if (value instanceof JSONObject) {
                sb.append("\n");
                appendYamlObject(sb, (JSONObject) value, level + 1, indentSize);
            } else if (value instanceof List) {
                sb.append("\n");
                List<?> list = (List<?>) value;
                String itemIndent = StrUtil.repeat(' ', (level + 1) * indentSize);
                for (Object item : list) {
                    if (item instanceof JSONObject) {
                        sb.append(itemIndent).append("-").append("\n");
                        appendYamlObject(sb, (JSONObject) item, level + 2, indentSize);
                    } else {
                        sb.append(itemIndent).append("- ").append(formatYamlValue(item)).append("\n");
                    }
                }
            } else {
                sb.append(" ").append(formatYamlValue(value)).append("\n");
            }
        }
    }

    private String formatYamlValue(Object value) {
        if (value == null) return "null";
        if (value instanceof String) {
            String str = (String) value;
            if (str.contains("\n") || str.contains(":") || str.contains("#") || str.trim().isEmpty()) {
                return "\"" + str.replace("\"", "\\\"") + "\"";
            }
            return str;
        }
        return value.toString();
    }

    private String mergeDocuments(List<JSONObject> docs, ValidationRequest.FormatOptions options) {
        if (docs.isEmpty()) return "";
        if (docs.size() == 1) return formatDocument(docs.get(0), options);

        JSONObject merged = new JSONObject(docs.get(0));
        for (int i = 1; i < docs.size(); i++) {
            JSONObject doc = docs.get(i);
            mergeJsonObject(merged, doc);
        }
        return formatDocument(merged, options);
    }

    private void mergeJsonObject(JSONObject target, JSONObject source) {
        for (String key : source.keySet()) {
            Object sourceValue = source.get(key);
            Object targetValue = target.get(key);

            if (sourceValue instanceof JSONObject && targetValue instanceof JSONObject) {
                mergeJsonObject((JSONObject) targetValue, (JSONObject) sourceValue);
            } else {
                target.set(key, sourceValue);
            }
        }
    }

    private List<ValidationResponse.GatewayMapping> generateGatewayMappings(List<JSONObject> docs) {
        List<ValidationResponse.GatewayMapping> mappings = new ArrayList<>();
        for (JSONObject doc : docs) {
            if (doc.containsKey("paths")) {
                JSONObject paths = doc.getJSONObject("paths");
                if (paths != null) {
                    for (String path : paths.keySet()) {
                        JSONObject pathItem = paths.getJSONObject(path);
                        if (pathItem != null) {
                            for (String method : Arrays.asList("get", "post", "put", "delete", "patch")) {
                                if (pathItem.containsKey(method)) {
                                    JSONObject operation = pathItem.getJSONObject(method);
                                    String operationId = operation != null ? operation.getStr("operationId") : null;
                                    mappings.add(new ValidationResponse.GatewayMapping(
                                            path,
                                            method.toUpperCase(),
                                            operationId,
                                            "bearer-jwt",
                                            "/api" + path,
                                            0.8
                                    ));
                                }
                            }
                        }
                    }
                }
            }
        }
        return mappings;
    }

    private int compareDiagnostics(Diagnostic a, Diagnostic b) {
        int severityCompare = a.severity().compareTo(b.severity());
        if (severityCompare != 0) return severityCompare;
        int codeCompare = a.code().compareTo(b.code());
        if (codeCompare != 0) return codeCompare;
        if (a.jsonPath() != null && b.jsonPath() != null) {
            return a.jsonPath().compareTo(b.jsonPath());
        }
        return 0;
    }

    public int getMaxPathDepth() {
        return MAX_PATH_DEPTH;
    }

    public int getMaxSchemaNodes() {
        return MAX_SCHEMA_NODES;
    }

    public int getMaxPaths() {
        return MAX_PATHS;
    }

    public int getMaxBatchFiles() {
        return MAX_BATCH_FILES;
    }

    public int getMaxRefDepth() {
        return MAX_REF_DEPTH;
    }
}
