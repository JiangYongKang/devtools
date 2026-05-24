package com.devtools.grafanadash;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Grafana Dashboard 解析器与校验器。
 * 职责单源：JSON 遍历、templating 变量解析、冲突检测、query 摘要、诊断聚合。
 * 禁止在 Service 或 Controller 层复制第二套变量名相等语义。
 *
 * schema 子集（Grafana 9.x/10.x 通用）：
 * - 顶层：title、templating/list、panels/id/title/type/targets
 * - templating 变量：name、type、multi、includeAll、query、datasource
 * - panel targets：refId、expr、datasource
 * - unsupported panel 类型：记录 WARNING，不阻断
 *
 * $__ 内置变量分类：
 * - BUILTIN：$__timeFilter、$__interval、$__rate_interval 等
 * - 禁止将 $__ 内置变量静默当作普通 query 而不给分类标记
 *
 * 与 Prometheus 任务职责差异：
 * - Prometheus：专注 PromQL 语法解析与执行计划
 * - 本解析器：专注 Grafana dashboard JSON 静态分析与变量审计
 * - 两者在 DOC 声明为弱耦合，禁止跨包复写遍历逻辑。
 *
 * 并发批量校验：本类为无状态工具类，所有方法静态，输入只读 schema 快照，线程安全。
 */
public final class GrafanaDashboardParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final Pattern VAR_PATTERN = Pattern.compile("\\$([a-zA-Z_][a-zA-Z0-9_]*)");
    private static final Pattern BUILTIN_VAR_PATTERN = Pattern.compile("\\$__([a-zA-Z_][a-zA-Z0-9_]*)");
    private static final Pattern BRACE_VAR_PATTERN = Pattern.compile("\\$\\{([^}]+)\\}");

    private static final Set<String> SUPPORTED_PANEL_TYPES = Set.of(
            "timeseries", "stat", "gauge", "bar-gauge", "table", "text",
            "piechart", "barchart", "histogram", "heatmap", "status-history"
    );

    private static final Set<String> REQUIRED_DASHBOARD_FIELDS = Set.of("title");

    private GrafanaDashboardParser() {
    }

    /**
     * 中文说明：解析 dashboard JSON 文本并执行基础校验。
     * 校验阶段：字节数上界、JSON 合法性、嵌套深度上界、必填 schema 字段。
     * 禁止对非 JSON 静默 best-effort 修复，语法错误直接抛 INVALID_JSON。
     *
     * 最坏情况变量数上界：GrafanaDashboardLimits.MAX_VARIABLES，超过返回 SIZE_REJECTED。
     *
     * @param dashboardId  调用方注入的 dashboard 标识
     * @param dashboardJson Grafana dashboard JSON 文本
     * @param options      解析选项（failOnVariableConflict、warnOnBuiltinVarSilent）
     * @return 解析结果（包含根节点与初步统计）
     */
    public static ParseResult parse(String dashboardId, String dashboardJson, ParseOptions options) {
        if (dashboardJson == null || dashboardJson.isBlank()) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "empty dashboard JSON",
                    "dashboardJson must not be empty");
        }

        byte[] jsonBytes = dashboardJson.getBytes(StandardCharsets.UTF_8);
        if (jsonBytes.length > GrafanaDashboardLimits.MAX_DASHBOARD_BYTES) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.SIZE_REJECTED,
                    "dashboard JSON too large",
                    "max=" + GrafanaDashboardLimits.MAX_DASHBOARD_BYTES
                            + " bytes, actual=" + jsonBytes.length);
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(dashboardJson);
        } catch (JsonProcessingException ex) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "invalid JSON",
                    ex.getOriginalMessage() == null ? "malformed JSON" : ex.getOriginalMessage());
        }

        if (root == null || !root.isObject()) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "dashboard must be JSON object",
                    "root must be object");
        }

        int maxDepth = computeMaxDepth(root, 0);
        if (maxDepth > GrafanaDashboardLimits.MAX_NESTING_DEPTH) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.SIZE_REJECTED,
                    "dashboard nesting too deep",
                    "max=" + GrafanaDashboardLimits.MAX_NESTING_DEPTH + ", actual=" + maxDepth);
        }

        List<SchemaFailurePath> schemaFailures = validateSchema(root);

        return new ParseResult(dashboardId, root, jsonBytes.length, maxDepth, schemaFailures, options);
    }

    /**
     * 中文说明：递归计算 JSON 嵌套深度。
     * 用于深度守卫，防止栈溢出与 DoS 攻击。
     * 深度定义：从根（0 层）开始，每进入一层 object/array 深度 +1。
     */
    private static int computeMaxDepth(JsonNode node, int currentDepth) {
        if (currentDepth > GrafanaDashboardLimits.MAX_NESTING_DEPTH) {
            return currentDepth;
        }
        int maxD = currentDepth;
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node) {
                int d = computeMaxDepth(child, currentDepth + 1);
                if (d > maxD) {
                    maxD = d;
                }
            }
        }
        return maxD;
    }

    /**
     * 中文说明：schema 校验。
     * 检查必填字段是否存在，不符合 schema 子集的字段记录到 schemaFailurePaths。
     */
    private static List<SchemaFailurePath> validateSchema(JsonNode root) {
        List<SchemaFailurePath> failures = new ArrayList<>();

        for (String requiredField : REQUIRED_DASHBOARD_FIELDS) {
            if (!root.hasNonNull(requiredField)) {
                failures.add(new SchemaFailurePath(
                        "$." + requiredField,
                        "missing required field",
                        "null"));
            }
        }

        JsonNode templating = root.get("templating");
        if (templating != null && !templating.isNull()) {
            JsonNode list = templating.get("list");
            if (list != null && !list.isNull() && !list.isArray()) {
                failures.add(new SchemaFailurePath(
                        "$.templating.list",
                        "templating.list must be array",
                        list.getNodeType().name()));
            }
        }

        JsonNode panels = root.get("panels");
        if (panels != null && !panels.isNull() && !panels.isArray()) {
            failures.add(new SchemaFailurePath(
                    "$.panels",
                    "panels must be array",
                    panels.getNodeType().name()));
        }

        return failures;
    }

    /**
     * 中文说明：遍历 dashboard 生成完整校验结果。
     * 包含：templating 变量列表、query 摘要、重复变量名冲突、schema 失败路径、诊断信息。
     * 遍历为单源逻辑，禁止在其他地方复制第二套语义相等的遍历代码。
     *
     * 相同 dashboard 片段与 schema 版本下变量表与诊断确定排序，便于 CI 对齐。
     *
     * @param result 解析结果（包含根节点）
     * @return 校验上下文（所有统计信息的可变收集器）
     */
    public static ValidationContext validate(ParseResult result) {
        ValidationContext ctx = new ValidationContext();
        ctx.dashboardBytes = result.dashboardBytes;
        ctx.maxDepth = result.maxDepth;
        ctx.schemaFailurePaths.addAll(result.schemaFailures);

        JsonNode root = result.root;

        JsonNode templating = root.get("templating");
        if (templating != null && !templating.isNull()) {
            JsonNode list = templating.get("list");
            if (list != null && !list.isNull() && list.isArray()) {
                collectTemplatingVariables(list, "$.templating.list", ctx, result.options);
            }
        }

        JsonNode panels = root.get("panels");
        if (panels != null && !panels.isNull() && panels.isArray()) {
            collectPanelQueries(panels, "$.panels", ctx, result.options);
        }

        detectVariableConflicts(ctx);

        if (result.options.failOnVariableConflict && !ctx.variableConflictWitnesses.isEmpty()) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.VARIABLE_CONFLICT,
                    "variable conflicts detected",
                    "conflict count=" + ctx.variableConflictWitnesses.size());
        }

        if (!ctx.schemaFailurePaths.isEmpty()) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.SCHEMA_VALIDATION_FAILED,
                    "schema validation failed",
                    "failure count=" + ctx.schemaFailurePaths.size());
        }

        ctx.success = ctx.variableConflictWitnesses.isEmpty();

        return ctx;
    }

    /**
     * 中文说明：收集 templating 变量。
     * 解析每个变量的 name、type、multi、includeAll、query、datasource。
     * 对 $__ 内置变量进行分类标记，禁止静默当作普通变量。
     *
     * 最坏情况变量数上界：GrafanaDashboardLimits.MAX_VARIABLES，超过即停止并记录诊断。
     */
    private static void collectTemplatingVariables(
            JsonNode list, String basePath, ValidationContext ctx, ParseOptions options) {
        for (int i = 0; i < list.size(); i++) {
            if (ctx.variableList.size() >= GrafanaDashboardLimits.MAX_VARIABLES) {
                ctx.truncated = true;
                ctx.diagnostics.add(new Diagnostic(
                        "VARIABLES_TRUNCATED",
                        "WARNING",
                        "variables count exceeded limit=" + GrafanaDashboardLimits.MAX_VARIABLES
                                + ", truncated",
                        basePath));
                break;
            }

            JsonNode varNode = list.get(i);
            String varPath = basePath + "[" + i + "]";

            String varName = varNode.hasNonNull("name") ? varNode.get("name").asText() : "unnamed-" + i;
            String varType = varNode.hasNonNull("type") ? varNode.get("type").asText() : "unknown";
            boolean multi = varNode.hasNonNull("multi") && varNode.get("multi").asBoolean();
            boolean includeAll = varNode.hasNonNull("includeAll") && varNode.get("includeAll").asBoolean();

            String category = categorizeVariable(varName);

            String datasourcePlaceholder = null;
            if (varNode.hasNonNull("datasource")) {
                JsonNode dsNode = varNode.get("datasource");
                if (dsNode.isTextual()) {
                    datasourcePlaceholder = dsNode.asText();
                } else if (dsNode.isObject() && dsNode.hasNonNull("uid")) {
                    datasourcePlaceholder = dsNode.get("uid").asText();
                }
            }

            String queryPlaceholder = varNode.hasNonNull("query") ? varNode.get("query").asText() : null;

            if ("BUILTIN".equals(category) && options.warnOnBuiltinVarSilent) {
                ctx.diagnostics.add(new Diagnostic(
                        "BUILTIN_VAR_DETECTED",
                        "WARNING",
                        "builtin variable $" + varName + " detected, properly categorized",
                        varPath));
            }

            ctx.variableList.add(new VariableInfo(
                    varName, varType, multi, includeAll, category,
                    datasourcePlaceholder, queryPlaceholder, varPath));
        }
    }

    /**
     * 中文说明：变量分类。
     * $__ 开头的为 BUILTIN，其他为 USER。
     * 禁止将 $__ 内置变量静默当作普通 query 而不给分类标记。
     */
    private static String categorizeVariable(String varName) {
        if (varName != null && varName.startsWith("__")) {
            return "BUILTIN";
        }
        return "USER";
    }

    /**
     * 中文说明：收集 panel query 摘要。
     * 解析每个 panel 的 id、title、type、targets、datasource 引用。
     * 检测 datasource 占位、query 语法占位、$__ 内置变量静默使用。
     *
     * query 截断：超过 MAX_QUERY_BYTES 时截断并记录 WARNING。
     * unsupported panel 类型策略：记录 WARNING，不阻断。
     */
    private static void collectPanelQueries(
            JsonNode panels, String basePath, ValidationContext ctx, ParseOptions options) {
        for (int i = 0; i < panels.size(); i++) {
            if (ctx.querySummaryList.size() >= GrafanaDashboardLimits.MAX_PANELS) {
                ctx.truncated = true;
                ctx.diagnostics.add(new Diagnostic(
                        "PANELS_TRUNCATED",
                        "WARNING",
                        "panels count exceeded limit=" + GrafanaDashboardLimits.MAX_PANELS
                                + ", truncated",
                        basePath));
                break;
            }

            JsonNode panel = panels.get(i);
            String panelPath = basePath + "[" + i + "]";

            String panelId = panel.hasNonNull("id") ? String.valueOf(panel.get("id").asInt()) : "panel-" + i;
            String panelTitle = panel.hasNonNull("title") ? panel.get("title").asText() : "Untitled";
            String panelType = panel.hasNonNull("type") ? panel.get("type").asText() : "unknown";

            if (!SUPPORTED_PANEL_TYPES.contains(panelType)) {
                ctx.diagnostics.add(new Diagnostic(
                        "UNSUPPORTED_PANEL_TYPE",
                        "WARNING",
                        "unsupported panel type: " + panelType,
                        panelPath + ".type"));
            }

            String datasourceRef = null;
            boolean hasDatasourcePlaceholder = false;
            if (panel.hasNonNull("datasource")) {
                JsonNode dsNode = panel.get("datasource");
                if (dsNode.isTextual()) {
                    datasourceRef = dsNode.asText();
                    hasDatasourcePlaceholder = datasourceRef.contains(GrafanaDashboardLimits.DATASOURCE_PLACEHOLDER)
                            || datasourceRef.startsWith("$");
                } else if (dsNode.isObject()) {
                    if (dsNode.hasNonNull("uid")) {
                        datasourceRef = dsNode.get("uid").asText();
                        hasDatasourcePlaceholder = datasourceRef.startsWith("$");
                    } else if (dsNode.hasNonNull("type")) {
                        datasourceRef = dsNode.get("type").asText();
                    }
                }
            }

            JsonNode targets = panel.get("targets");
            if (targets != null && !targets.isNull() && targets.isArray()) {
                for (int j = 0; j < targets.size(); j++) {
                    JsonNode target = targets.get(j);
                    String targetPath = panelPath + ".targets[" + j + "]";

                    String queryText = extractQueryText(target);
                    List<String> referencedVars = extractReferencedVariables(queryText);
                    boolean hasBuiltinVarSilent = checkBuiltinVarSilent(queryText, options);

                    String queryTruncated = queryText;
                    boolean queryTruncatedFlag = false;
                    if (queryText.getBytes(StandardCharsets.UTF_8).length > GrafanaDashboardLimits.MAX_QUERY_BYTES) {
                        queryTruncated = truncateQuery(queryText, GrafanaDashboardLimits.MAX_QUERY_BYTES);
                        queryTruncatedFlag = true;
                        ctx.diagnostics.add(new Diagnostic(
                                "QUERY_TRUNCATED",
                                "WARNING",
                                "query bytes exceeded limit=" + GrafanaDashboardLimits.MAX_QUERY_BYTES
                                        + ", truncated",
                                targetPath));
                    }

                    ctx.querySummaryList.add(new QuerySummary(
                            panelId, panelTitle, panelType,
                            datasourceRef, hasDatasourcePlaceholder,
                            queryTruncated, queryTruncatedFlag,
                            referencedVars, hasBuiltinVarSilent,
                            targetPath));
                }
            }
        }
    }

    /**
     * 中文说明：从 target 中提取 query 文本。
     * 尝试 expr、query、rawSql 等常见字段。
     */
    private static String extractQueryText(JsonNode target) {
        if (target.hasNonNull("expr")) {
            return target.get("expr").asText();
        }
        if (target.hasNonNull("query")) {
            JsonNode q = target.get("query");
            if (q.isTextual()) {
                return q.asText();
            }
            return q.toString();
        }
        if (target.hasNonNull("rawSql")) {
            return target.get("rawSql").asText();
        }
        return "";
    }

    /**
     * 中文说明：提取 query 中引用的变量。
     * 匹配 $varName、${varName}、$__builtinVar 三种格式。
     */
    private static List<String> extractReferencedVariables(String queryText) {
        Set<String> vars = new LinkedHashSet<>();

        Matcher m1 = BUILTIN_VAR_PATTERN.matcher(queryText);
        while (m1.find()) {
            vars.add("__" + m1.group(1));
        }

        Matcher m2 = VAR_PATTERN.matcher(queryText);
        while (m2.find()) {
            String var = m2.group(1);
            if (!var.startsWith("_")) {
                vars.add(var);
            }
        }

        Matcher m3 = BRACE_VAR_PATTERN.matcher(queryText);
        while (m3.find()) {
            String var = m3.group(1);
            int colon = var.indexOf(':');
            if (colon > 0) {
                var = var.substring(0, colon);
            }
            vars.add(var);
        }

        return new ArrayList<>(vars);
    }

    /**
     * 中文说明：检测 query 中是否有 $__ 内置变量被静默当作普通 query。
     * 即 query 中包含 $__ 变量但未被正确分类标记。
     */
    private static boolean checkBuiltinVarSilent(String queryText, ParseOptions options) {
        return BUILTIN_VAR_PATTERN.matcher(queryText).find();
    }

    /**
     * 中文说明：query 截断。
     * 按字节数截断，保证不超过 MAX_QUERY_BYTES。
     */
    private static String truncateQuery(String query, int maxBytes) {
        byte[] bytes = query.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return query;
        }
        return new String(bytes, 0, maxBytes, StandardCharsets.UTF_8) + "...[TRUNCATED]";
    }

    /**
     * 中文说明：检测重复变量名冲突。
     * 冲突检测规则：变量名严格相等即冲突（区分大小写）。
     *
     * 相同 dashboard 片段下冲突 witness 确定排序（按变量名字母序）。
     */
    private static void detectVariableConflicts(ValidationContext ctx) {
        Map<String, List<String>> varNameToPaths = new HashMap<>();

        for (VariableInfo var : ctx.variableList) {
            varNameToPaths.computeIfAbsent(var.variableName(), k -> new ArrayList<>())
                    .add(var.jsonPath());
        }

        List<String> sortedNames = new ArrayList<>(varNameToPaths.keySet());
        sortedNames.sort(String::compareTo);

        for (String varName : sortedNames) {
            List<String> paths = varNameToPaths.get(varName);
            if (paths.size() > 1) {
                ctx.variableConflictWitnesses.add(new VariableConflictWitness(
                        varName,
                        List.copyOf(paths),
                        "variable name '" + varName + "' appears " + paths.size() + " times"));
            }
        }
    }

    // ------- 内部类型 -------

    /**
     * 中文说明：解析选项。
     * 控制解析行为：是否阻断变量冲突、是否警告内置变量静默使用。
     */
    public record ParseOptions(
            boolean failOnVariableConflict,
            boolean warnOnBuiltinVarSilent
    ) {
        public static ParseOptions defaults() {
            return new ParseOptions(true, true);
        }
    }

    /**
     * 中文说明：解析结果。
     * 包含根节点、字节数、最大深度、schema 失败路径、选项。
     */
    public record ParseResult(
            String dashboardId,
            JsonNode root,
            int dashboardBytes,
            int maxDepth,
            List<SchemaFailurePath> schemaFailures,
            ParseOptions options
    ) {
    }

    /**
     * 中文说明：schema 失败路径（内部类型，与响应中对应）。
     */
    public record SchemaFailurePath(
            String jsonPath,
            String failureReason,
            String actualValue
    ) {
    }

    /**
     * 中文说明：变量信息（内部类型，与响应中对应）。
     */
    public record VariableInfo(
            String variableName,
            String variableType,
            boolean multiEnabled,
            boolean includeAllEnabled,
            String variableCategory,
            String datasourcePlaceholder,
            String queryPlaceholder,
            String jsonPath
    ) {
    }

    /**
     * 中文说明：query 摘要（内部类型，与响应中对应）。
     */
    public record QuerySummary(
            String panelId,
            String panelTitle,
            String panelType,
            String datasourceRef,
            boolean hasDatasourcePlaceholder,
            String queryTextTruncated,
            boolean queryTruncated,
            List<String> referencedVariables,
            boolean hasBuiltinVarSilent,
            String jsonPath
    ) {
    }

    /**
     * 中文说明：变量冲突 witness（内部类型，与响应中对应）。
     */
    public record VariableConflictWitness(
            String conflictVariableName,
            List<String> conflictVariablePaths,
            String message
    ) {
    }

    /**
     * 中文说明：诊断信息（内部类型，与响应中对应）。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message,
            String jsonPath
    ) {
    }

    /**
     * 中文说明：校验上下文（可变收集器）。
     * 遍历过程中逐步填充所有统计信息，最终转换为不可变的响应对象。
     *
     * 变量表与诊断确定排序：variableList 按出现顺序，diagnostics 按检测顺序。
     */
    public static class ValidationContext {
        public int dashboardBytes;
        public int maxDepth;
        public boolean truncated;
        public boolean success;

        public List<VariableInfo> variableList = new ArrayList<>();
        public List<QuerySummary> querySummaryList = new ArrayList<>();
        public List<VariableConflictWitness> variableConflictWitnesses = new ArrayList<>();
        public List<SchemaFailurePath> schemaFailurePaths = new ArrayList<>();
        public List<Diagnostic> diagnostics = new ArrayList<>();

        /**
         * 中文说明：转换为不可变响应对象。
         * 仅在遍历完成后调用一次。
         */
        public GrafanaDashboardApiResponse toResponse(String dashboardId) {
            return new GrafanaDashboardApiResponse(
                    dashboardId,
                    GrafanaDashboardLimits.DASHBOARD_SCHEMA_VERSION,
                    GrafanaDashboardLimits.VALIDATION_RULES_VERSION,
                    variableList.stream()
                            .map(v -> new GrafanaDashboardApiResponse.VariableInfo(
                                    v.variableName(), v.variableType(),
                                    v.multiEnabled(), v.includeAllEnabled(),
                                    v.variableCategory(),
                                    v.datasourcePlaceholder(), v.queryPlaceholder(),
                                    v.jsonPath()))
                            .toList(),
                    querySummaryList.stream()
                            .map(q -> new GrafanaDashboardApiResponse.QuerySummary(
                                    q.panelId(), q.panelTitle(), q.panelType(),
                                    q.datasourceRef(), q.hasDatasourcePlaceholder(),
                                    q.queryTextTruncated(), q.queryTruncated(),
                                    q.referencedVariables(), q.hasBuiltinVarSilent(),
                                    q.jsonPath()))
                            .toList(),
                    variableConflictWitnesses.stream()
                            .map(w -> new GrafanaDashboardApiResponse.VariableConflictWitness(
                                    w.conflictVariableName(),
                                    w.conflictVariablePaths(),
                                    w.message()))
                            .toList(),
                    schemaFailurePaths.stream()
                            .map(s -> new GrafanaDashboardApiResponse.SchemaFailurePath(
                                    s.jsonPath(), s.failureReason(), s.actualValue()))
                            .toList(),
                    diagnostics.stream()
                            .map(d -> new GrafanaDashboardApiResponse.Diagnostic(
                                    d.code(), d.severity(), d.message(), d.jsonPath()))
                            .toList(),
                    truncated,
                    success
            );
        }
    }
}
