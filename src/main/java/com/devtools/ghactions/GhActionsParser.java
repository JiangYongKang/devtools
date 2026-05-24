package com.devtools.ghactions;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * GitHub Actions Workflow 解析器与 needs 图分析器。
 * 职责单源：YAML 解析、job 提取、needs 邻接图构建、环检测、matrix 占位计算、
 * reusable workflow 标记、secrets 掩码、拓扑分层排序。
 * 禁止在 Service 或 Controller 层复制第二套 job id 相等语义。
 *
 * Actions schema 子集（GitHub Actions 核心）：
 * - jobs.<job_id>.needs
 * - jobs.<job_id>.strategy.matrix
 * - jobs.<job_id>.uses（reusable workflow）
 * - jobs.<job_id>.steps
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 *
 * 最坏情况 job 数上界：MAX_JOBS，解析阶段已拒绝超限。
 * reusable workflow 引用占位：检测到 uses: 时标记为 REUSABLE_CALL，不递归解析被调用 workflow。
 * matrix 展开启发式：维度乘积 <= MAX_MATRIX_EXPANSION 时计算真实展开数，否则标记为占位。
 * secrets 掩码：启用时将 ${{ secrets.* }} 替换为 [SECURE]，禁止明文回显。
 * 并发批量解析：本类为无状态工具类，所有方法静态，输入只读，线程安全。
 */
public final class GhActionsParser {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());
    private static final Pattern SECRETS_PATTERN = Pattern.compile(
            "\\$\\{\\{\\s*secrets\\.[^}]+\\}\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern REUSABLE_USES_PATTERN = Pattern.compile(
            "^(.*/|\\./)\\.github/workflows/.*$");

    private static final String STATIC_DISCLAIMER =
            "Static needs analysis only, not runtime queue truth; no GitHub API connection";

    private GhActionsParser() {
    }

    /**
     * 中文说明：解析 workflow YAML 为 JsonNode 并执行基础校验。
     * 校验阶段：字节数上界、YAML 合法性、job 数上界。
     * 禁止对非 YAML 静默 best-effort 修复，语法错误直接抛 INVALID_YAML。
     *
     * 最坏情况 job 数上界：MAX_JOBS，超过直接拒绝。
     *
     * @param workflowId 调用方注入的 workflow 标识
     * @param yamlText   GitHub Actions Workflow YAML 文本
     * @param options    解析选项（maskSecrets、failOnCycle）
     * @return 解析结果（包含根节点与初步统计）
     */
    public static ParseResult parse(String workflowId, String yamlText, ParseOptions options) {
        if (yamlText == null || yamlText.isBlank()) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "empty workflow text",
                    "workflow must not be empty");
        }

        byte[] yamlBytes = yamlText.getBytes(StandardCharsets.UTF_8);
        if (yamlBytes.length > GhActionsLimits.MAX_WORKFLOW_BYTES) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.SIZE_REJECTED,
                    "workflow too large",
                    "max=" + GhActionsLimits.MAX_WORKFLOW_BYTES + " bytes, actual=" + yamlBytes.length);
        }

        String processedYaml = yamlText;
        if (options.maskSecrets) {
            processedYaml = maskSecrets(yamlText);
        }

        JsonNode root;
        try {
            root = YAML_MAPPER.readTree(processedYaml);
        } catch (JsonProcessingException ex) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "invalid YAML",
                    ex.getOriginalMessage() == null ? "malformed YAML" : ex.getOriginalMessage());
        }

        if (root == null || !root.isObject()) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "workflow must be YAML object",
                    "root must be object");
        }

        JsonNode jobsNode = root.get("jobs");
        if (jobsNode == null || !jobsNode.isObject()) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "no jobs found",
                    "jobs section missing or invalid");
        }

        int jobCount = jobsNode.size();
        if (jobCount > GhActionsLimits.MAX_JOBS) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.JOBS_EXCEEDED,
                    "too many jobs",
                    "max=" + GhActionsLimits.MAX_JOBS + ", actual=" + jobCount);
        }

        return new ParseResult(workflowId, root, yamlBytes.length, options);
    }

    /**
     * 中文说明：secrets 掩码。
     * 将 ${{ secrets.* }} 替换为 [SECURE]，禁止明文回显。
     * 掩码策略与 DOC 声明一致，可审计。
     */
    private static String maskSecrets(String yamlText) {
        return SECRETS_PATTERN.matcher(yamlText).replaceAll(GhActionsLimits.SECRET_MASK);
    }

    /**
     * 中文说明：分析 needs 图生成完整摘要。
     * 包含：job 邻接表、拓扑分层、matrix 占位、环 witness、unknown job 引用、reusable call 标记。
     * 分析为单源逻辑，禁止在其他地方复制第二套语义相等的分析代码。
     *
     * @param result 解析结果（包含根节点）
     * @return 摘要上下文（所有统计信息的可变收集器）
     */
    public static SummaryContext analyze(ParseResult result) {
        SummaryContext ctx = new SummaryContext();
        ctx.workflowId = result.workflowId;
        ctx.workflowBytes = result.workflowBytes;
        ctx.secretsMasked = result.options.maskSecrets;

        JsonNode jobsNode = result.root.get("jobs");
        if (jobsNode == null || !jobsNode.isObject()) {
            return ctx;
        }

        var jobIt = jobsNode.fields();
        while (jobIt.hasNext()) {
            var jobField = jobIt.next();
            String jobId = jobField.getKey();
            JsonNode jobNode = jobField.getValue();
            ctx.jobIds.add(jobId);
            ctx.totalJobs++;
            parseJobDetail(jobId, jobNode, ctx);
        }

        buildAdjacencyAndCheckRefs(ctx);
        detectCycles(ctx);
        computeTopologicalLevels(ctx);

        if (result.options.failOnCycle && !ctx.cycleWitnesses.isEmpty()) {
            var firstCycle = ctx.cycleWitnesses.get(0);
            throw new GhActionsException(
                    GhActionsException.ErrorCode.NEEDS_CYCLE,
                    "needs cycle detected",
                    "cycle path: " + String.join(" -> ", firstCycle.cyclePath()));
        }

        return ctx;
    }

    /**
     * 中文说明：解析单个 job 的详情。
     * 提取 needs 列表、matrix 维度信息、reusable workflow 调用标记。
     *
     * matrix 展开启发式：计算各维度大小的乘积，超过 MAX_MATRIX_EXPANSION 时标记为占位。
     * reusable workflow 引用占位：检测到 uses: 时记录，不递归解析被调用 workflow。
     */
    private static void parseJobDetail(String jobId, JsonNode jobNode, SummaryContext ctx) {
        JobDetailContext jobCtx = new JobDetailContext();
        jobCtx.jobId = jobId;

        JsonNode needsNode = jobNode.get("needs");
        if (needsNode != null) {
            if (needsNode.isTextual()) {
                jobCtx.needs.add(needsNode.asText());
            } else if (needsNode.isArray()) {
                for (JsonNode n : needsNode) {
                    if (n.isTextual()) {
                        jobCtx.needs.add(n.asText());
                    }
                }
            }
        }

        JsonNode usesNode = jobNode.get("uses");
        if (usesNode != null && usesNode.isTextual()) {
            String uses = usesNode.asText();
            if (REUSABLE_USES_PATTERN.matcher(uses).matches() || uses.contains(".github/workflows/")) {
                jobCtx.isReusableCall = true;
                ctx.hasReusableWorkflow = true;
                ctx.reusableCalls.add(new GhActionsApiResponse.ReusableCall(
                        jobId,
                        uses,
                        ctx.secretsMasked
                ));
            }
        }

        JsonNode strategyNode = jobNode.get("strategy");
        if (strategyNode != null && strategyNode.has("matrix")) {
            JsonNode matrixNode = strategyNode.get("matrix");
            if (matrixNode != null && matrixNode.isObject()) {
                jobCtx.hasMatrix = true;
                ctx.hasMatrix = true;
                jobCtx.matrixExpansionCount = 1;

                var matrixIt = matrixNode.fields();
                while (matrixIt.hasNext()) {
                    var dimField = matrixIt.next();
                    String dimName = dimField.getKey();
                    JsonNode dimValue = dimField.getValue();

                    if (dimName.equals("include") || dimName.equals("exclude")) {
                        continue;
                    }

                    int dimSize = 1;
                    if (dimValue.isArray()) {
                        dimSize = dimValue.size();
                    }
                    jobCtx.matrixDimensions.put(dimName, dimSize);
                    jobCtx.matrixExpansionCount *= dimSize;
                }

                if (jobCtx.matrixExpansionCount > GhActionsLimits.MAX_MATRIX_EXPANSION) {
                    jobCtx.isMatrixPlaceholder = true;
                }
            }
        }

        jobCtx.jobType = jobCtx.isReusableCall ? "REUSABLE_CALL" : "NORMAL";
        ctx.jobDetailMap.put(jobId, jobCtx);
    }

    /**
     * 中文说明：构建邻接表并检测 unknown job 引用。
     * 遍历所有 job 的 needs 列表，检查引用的 job 是否存在。
     * 禁止对 unknown job 引用静默通过，必须记录到 unknownJobRefs。
     */
    private static void buildAdjacencyAndCheckRefs(SummaryContext ctx) {
        for (String jobId : ctx.jobIds) {
            JobDetailContext jobCtx = ctx.jobDetailMap.get(jobId);
            if (jobCtx == null) {
                continue;
            }

            ctx.jobAdjacency.put(jobId, new ArrayList<>(jobCtx.needs));

            for (String needed : jobCtx.needs) {
                if (!ctx.jobIds.contains(needed)) {
                    ctx.hasUnknownJobRef = true;
                    ctx.unknownJobRefs.add(new GhActionsApiResponse.UnknownJobRef(
                            jobId,
                            needed,
                            "Job '" + jobId + "' needs unknown job '" + needed + "'"
                    ));
                }
            }
        }
    }

    /**
     * 中文说明：环检测（DFS 三色算法）。
     * 检测 needs 图中的循环依赖，记录环 witness。
     * 禁止对 YAML anchor 循环 needs 静默通过而不给环检测码。
     *
     * 检测方法：DFS 三色标记 + 路径回溯
     * 环 witness 包含：环 ID、环路径、入口 job、检测方法
     */
    private static void detectCycles(SummaryContext ctx) {
        Set<String> white = new HashSet<>(ctx.jobIds);
        Set<String> gray = new HashSet<>();
        Set<String> black = new HashSet<>();
        Map<String, String> parentMap = new HashMap<>();

        for (String startJob : ctx.jobIds) {
            if (white.contains(startJob)) {
                List<String> path = new ArrayList<>();
                dfsCycleDetect(startJob, white, gray, black, parentMap, path, ctx);
            }
        }
    }

    private static void dfsCycleDetect(
            String job, Set<String> white, Set<String> gray, Set<String> black,
            Map<String, String> parentMap, List<String> path, SummaryContext ctx) {

        white.remove(job);
        gray.add(job);
        path.add(job);

        List<String> needsList = ctx.jobAdjacency.getOrDefault(job, Collections.emptyList());
        for (String needed : needsList) {
            if (!ctx.jobIds.contains(needed)) {
                continue;
            }

            if (gray.contains(needed)) {
                ctx.hasCycle = true;
                List<String> cyclePath = new ArrayList<>();
                int startIdx = path.indexOf(needed);
                if (startIdx >= 0) {
                    for (int i = startIdx; i < path.size(); i++) {
                        cyclePath.add(path.get(i));
                    }
                }
                cyclePath.add(needed);

                String cycleId = "CYCLE_" + (ctx.cycleWitnesses.size() + 1);
                ctx.cycleWitnesses.add(new GhActionsApiResponse.CycleWitness(
                        cycleId,
                        cyclePath,
                        needed,
                        "DFS_THREE_COLOR"
                ));
                return;
            }

            if (white.contains(needed)) {
                parentMap.put(needed, job);
                dfsCycleDetect(needed, white, gray, black, parentMap, path, ctx);
            }
        }

        gray.remove(job);
        black.add(job);
        path.remove(path.size() - 1);
    }

    /**
     * 中文说明：计算拓扑分层（Kahn 算法）。
     * 将 job 按依赖层级分组，便于可视化与 review。
     * 存在环时尽力生成可达部分的分层，环节点单独标记。
     */
    private static void computeTopologicalLevels(SummaryContext ctx) {
        Map<String, Integer> inDegree = new HashMap<>();
        for (String jobId : ctx.jobIds) {
            inDegree.put(jobId, 0);
        }

        for (String jobId : ctx.jobIds) {
            List<String> needsList = ctx.jobAdjacency.getOrDefault(jobId, Collections.emptyList());
            for (String needed : needsList) {
                if (ctx.jobIds.contains(needed)) {
                    inDegree.put(jobId, inDegree.getOrDefault(jobId, 0) + 1);
                }
            }
        }

        Map<String, Integer> jobLevel = new HashMap<>();
        List<List<String>> levels = new ArrayList<>();
        Set<String> processed = new HashSet<>();

        while (true) {
            List<String> currentLevel = new ArrayList<>();
            for (String jobId : ctx.jobIds) {
                if (!processed.contains(jobId) && inDegree.getOrDefault(jobId, 0) == 0) {
                    currentLevel.add(jobId);
                }
            }

            if (currentLevel.isEmpty()) {
                break;
            }

            int level = levels.size();
            for (String jobId : currentLevel) {
                jobLevel.put(jobId, level);
                processed.add(jobId);

                for (String job : ctx.jobIds) {
                    List<String> needsList = ctx.jobAdjacency.getOrDefault(job, Collections.emptyList());
                    if (needsList.contains(jobId)) {
                        inDegree.put(job, inDegree.get(job) - 1);
                    }
                }
            }

            levels.add(currentLevel);
        }

        ctx.topologicalLevels = levels;
        for (Map.Entry<String, JobDetailContext> entry : ctx.jobDetailMap.entrySet()) {
            entry.getValue().level = jobLevel.getOrDefault(entry.getKey(), -1);
        }
    }

    // ------- 内部类型 -------

    /**
     * 中文说明：解析选项。
     * 控制解析行为：是否掩码 secrets、是否阻断环检测。
     */
    public record ParseOptions(
            boolean maskSecrets,
            boolean failOnCycle
    ) {
        public static ParseOptions defaults() {
            return new ParseOptions(true, false);
        }
    }

    /**
     * 中文说明：解析结果。
     * 包含根节点、字节数、选项。
     */
    public record ParseResult(
            String workflowId,
            JsonNode root,
            int workflowBytes,
            ParseOptions options
    ) {
    }

    /**
     * 中文说明：job 详情上下文（可变收集器）。
     */
    public static class JobDetailContext {
        public String jobId;
        public List<String> needs = new ArrayList<>();
        public String jobType = "NORMAL";
        public boolean hasMatrix;
        public Map<String, Integer> matrixDimensions = new HashMap<>();
        public int matrixExpansionCount = 1;
        public boolean isMatrixPlaceholder;
        public boolean isReusableCall;
        public int level = -1;
    }

    /**
     * 中文说明：摘要上下文（可变收集器）。
     * 分析过程中逐步填充所有统计信息，最终转换为不可变的响应对象。
     */
    public static class SummaryContext {
        public String workflowId;
        public int workflowBytes;
        public boolean secretsMasked;

        public int totalJobs;
        public Set<String> jobIds = new LinkedHashSet<>();
        public Map<String, JobDetailContext> jobDetailMap = new LinkedHashMap<>();

        public boolean hasCycle;
        public boolean hasUnknownJobRef;
        public boolean hasReusableWorkflow;
        public boolean hasMatrix;

        public Map<String, List<String>> jobAdjacency = new LinkedHashMap<>();
        public List<List<String>> topologicalLevels = new ArrayList<>();

        public List<GhActionsApiResponse.CycleWitness> cycleWitnesses = new ArrayList<>();
        public List<GhActionsApiResponse.UnknownJobRef> unknownJobRefs = new ArrayList<>();
        public List<GhActionsApiResponse.ReusableCall> reusableCalls = new ArrayList<>();

        /**
         * 中文说明：转换为不可变响应对象。
         * 仅在分析完成后调用一次。
         */
        public GhActionsApiResponse toResponse() {
            Map<String, GhActionsApiResponse.JobDetail> jobDetails = new LinkedHashMap<>();
            for (Map.Entry<String, JobDetailContext> entry : jobDetailMap.entrySet()) {
                JobDetailContext jdc = entry.getValue();
                jobDetails.put(entry.getKey(), new GhActionsApiResponse.JobDetail(
                        jdc.jobId,
                        List.copyOf(jdc.needs),
                        jdc.jobType,
                        jdc.hasMatrix,
                        Map.copyOf(jdc.matrixDimensions),
                        jdc.matrixExpansionCount,
                        jdc.isMatrixPlaceholder,
                        jdc.isReusableCall,
                        jdc.level
                ));
            }

            Map<String, List<String>> adjacencyCopy = new LinkedHashMap<>();
            for (Map.Entry<String, List<String>> entry : jobAdjacency.entrySet()) {
                adjacencyCopy.put(entry.getKey(), List.copyOf(entry.getValue()));
            }

            List<List<String>> levelsCopy = new ArrayList<>();
            for (List<String> level : topologicalLevels) {
                levelsCopy.add(List.copyOf(level));
            }

            return new GhActionsApiResponse(
                    workflowId,
                    GhActionsLimits.ACTIONS_SUBSET_VERSION,
                    GhActionsLimits.SUMMARY_RULES_VERSION,
                    STATIC_DISCLAIMER,
                    totalJobs,
                    hasCycle,
                    hasUnknownJobRef,
                    hasReusableWorkflow,
                    hasMatrix,
                    Map.copyOf(adjacencyCopy),
                    List.copyOf(levelsCopy),
                    Map.copyOf(jobDetails),
                    List.copyOf(cycleWitnesses),
                    List.copyOf(unknownJobRefs),
                    List.copyOf(reusableCalls),
                    secretsMasked,
                    workflowBytes,
                    true
            );
        }
    }
}
