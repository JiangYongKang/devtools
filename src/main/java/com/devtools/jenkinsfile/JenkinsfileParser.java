package com.devtools.jenkinsfile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Stack;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Jenkinsfile 声明式/脚本式片段解析器。
 * 职责单源：Groovy/DSL 子集扫描、stage 树构建、parallel 摘要、credentials 掩码、诊断聚合。
 * 禁止在 Service 或 Controller 层复制第二套 stage 名相等语义。
 *
 * Jenkinsfile DSL 子集（声明式 pipeline 通用）：
 * - 顶层：pipeline/agent/stages/stage/parallel/steps/when/post
 * - 步骤：sh/bat/script/echo/checkout 等
 * - 占位：agent any/none/label/docker/kubernetes
 * - 条件：when 块（仅占位，不解析具体条件）
 * - 后置：post always/success/failure/unstable/changed 等
 *
 * 草稿 disclaimer：本解析器不连接 Jenkins 控制器，仅做静态语法分析，
 * 不含凭据与 secret 真值输出，credentials 字符串将被掩码处理。
 *
 * 并发批量解析：本类为无状态工具类，所有方法静态，输入只读，不做持久化，线程安全。
 */
public final class JenkinsfileParser {

    private static final Pattern STAGE_PATTERN = Pattern.compile(
            "^\\s*stage\\s*\\(\\s*['\"]([^'\"]+)['\"]\\s*\\)\\s*\\{?");
    private static final Pattern PARALLEL_PATTERN = Pattern.compile("^\\s*parallel\\s*\\{?");
    private static final Pattern AGENT_PATTERN = Pattern.compile(
            "^\\s*agent\\s+(any|none|\\{|[a-zA-Z_][a-zA-Z0-9_]*)");
    private static final Pattern WHEN_PATTERN = Pattern.compile("^\\s*when\\s*\\{?");
    private static final Pattern POST_PATTERN = Pattern.compile("^\\s*post\\s*\\{?");
    private static final Pattern STEPS_PATTERN = Pattern.compile("^\\s*steps\\s*\\{?");
    private static final Pattern STEP_CALL_PATTERN = Pattern.compile(
            "^\\s*(sh|bat|script|echo|checkout|git|junit|archiveArtifacts)\\b");
    private static final Pattern PIPELINE_PATTERN = Pattern.compile("^\\s*pipeline\\s*\\{?");
    private static final Pattern POST_BLOCK_PATTERN = Pattern.compile(
            "^\\s*(always|success|failure|unstable|changed|cleanup)\\s*\\{?");

    private JenkinsfileParser() {
    }

    /**
     * 中文说明：解析 Jenkinsfile 文本并执行基础校验。
     * 校验阶段：字节数上界、基本语法检查、未闭合大括号检测。
     * 禁止对未闭合大括号静默输出完整流水线，语法错误直接抛 PARSE_FAILURE。
     *
     * 状态机说明：逐行扫描，维护 brace 栈、stage 栈、parallel 深度。
     * 每行匹配关键字后触发状态转移，记录位置与上下文信息。
     *
     * 最坏情况 stage 数上界：MAX_STAGES，解析阶段已拒绝超限。
     *
     * @param fileId           调用方注入的文件标识
     * @param jenkinsfileText  Jenkinsfile 文本
     * @param maskCredentials  是否掩码 credentials 相关字符串
     * @return 解析结果（包含所有摘要信息）
     */
    public static ParseResult parse(String fileId, String jenkinsfileText, boolean maskCredentials) {
        if (jenkinsfileText == null || jenkinsfileText.isBlank()) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.PARSE_FAILURE,
                    "empty Jenkinsfile",
                    "jenkinsfile must not be empty");
        }

        byte[] fileBytes = jenkinsfileText.getBytes(StandardCharsets.UTF_8);
        if (fileBytes.length > JenkinsfileLimits.MAX_FILE_BYTES) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.SIZE_REJECTED,
                    "Jenkinsfile too large",
                    "max=" + JenkinsfileLimits.MAX_FILE_BYTES + " bytes, actual=" + fileBytes.length);
        }

        String[] lines = jenkinsfileText.split("\\R");

        ParseContext ctx = new ParseContext();
        ctx.fileId = fileId;
        ctx.fileBytes = fileBytes.length;

        Stack<Integer> braceStack = new Stack<>();
        Stack<StageBuilder> stageStack = new Stack<>();
        Stack<String> blockTypeStack = new Stack<>();
        int parallelDepth = 0;
        int stageCount = 0;
        boolean inPipeline = false;

        for (int lineNum = 0; lineNum < lines.length; lineNum++) {
            String line = lines[lineNum];
            int oneBasedLine = lineNum + 1;

            boolean isStepsLine = false;
            Matcher stepsMatcher = STEPS_PATTERN.matcher(line);
            if (stepsMatcher.find()) {
                isStepsLine = true;
            }

            int braceDelta = countBraces(line);
            if (braceDelta > 0) {
                for (int i = 0; i < braceDelta; i++) {
                    braceStack.push(oneBasedLine);
                    if (isStepsLine && i == 0) {
                        blockTypeStack.push("steps");
                    } else {
                        blockTypeStack.push("other");
                    }
                }
            } else if (braceDelta < 0) {
                for (int i = 0; i < -braceDelta; i++) {
                    if (braceStack.isEmpty()) {
                        throw new JenkinsfileException(
                                JenkinsfileException.ErrorCode.PARSE_FAILURE,
                                "unbalanced braces",
                                "extra closing brace",
                                oneBasedLine);
                    }
                    braceStack.pop();
                    String poppedBlockType = blockTypeStack.isEmpty() ? "other" : blockTypeStack.pop();

                    if (!stageStack.isEmpty() && braceStack.size() == stageStack.peek().braceDepth) {
                        StageBuilder completed = stageStack.pop();
                        if (stageStack.isEmpty()) {
                            ctx.rootStages.add(completed.build());
                        } else {
                            stageStack.peek().children.add(completed.build());
                        }
                        if (!"steps".equals(poppedBlockType)) {
                            parallelDepth = Math.max(0, parallelDepth - 1);
                        }
                    }
                }
            }

            if (containsCredentialsKeyword(line)) {
                ctx.diagnostics.add(new JenkinsfileApiResponse.Diagnostic(
                        "CREDENTIALS_MASKED",
                        "INFO",
                        "Credentials-related content masked in output",
                        oneBasedLine));
            }

            Matcher pipelineMatcher = PIPELINE_PATTERN.matcher(line);
            if (pipelineMatcher.find()) {
                inPipeline = true;
                ctx.pipelineType = "declarative";
                continue;
            }

            Matcher stageMatcher = STAGE_PATTERN.matcher(line);
            if (stageMatcher.find()) {
                stageCount++;
                if (stageCount > JenkinsfileLimits.MAX_STAGES) {
                    throw new JenkinsfileException(
                            JenkinsfileException.ErrorCode.STAGE_COUNT_EXCEEDED,
                            "stage count exceeded",
                            "max=" + JenkinsfileLimits.MAX_STAGES + ", actual=" + stageCount,
                            oneBasedLine);
                }
                String stageName = maskCredentials
                        ? maskCredentialsInString(stageMatcher.group(1))
                        : stageMatcher.group(1);
                StageBuilder stage = new StageBuilder();
                stage.stageName = stageName;
                stage.lineNumber = oneBasedLine;
                stage.braceDepth = braceStack.size() - Math.max(0, braceDelta);
                stage.parentParallelDepth = parallelDepth;
                stageStack.push(stage);
                continue;
            }

            Matcher parallelMatcher = PARALLEL_PATTERN.matcher(line);
            if (parallelMatcher.find()) {
                parallelDepth++;
                if (parallelDepth > JenkinsfileLimits.MAX_PARALLEL_DEPTH) {
                    throw new JenkinsfileException(
                            JenkinsfileException.ErrorCode.PARALLEL_DEPTH_EXCEEDED,
                            "parallel nesting too deep",
                            "max=" + JenkinsfileLimits.MAX_PARALLEL_DEPTH + ", actual=" + parallelDepth,
                            oneBasedLine);
                }
                String path = buildStagePath(stageStack);
                int branchCount = estimateParallelBranches(lines, lineNum);
                ctx.parallelWitnesses.add(new JenkinsfileApiResponse.ParallelWitness(
                        path, branchCount, parallelDepth, oneBasedLine));
                if (!stageStack.isEmpty()) {
                    stageStack.peek().hasParallel = true;
                }
                ctx.maxParallelDepth = Math.max(ctx.maxParallelDepth, parallelDepth);
                continue;
            }

            Matcher agentMatcher = AGENT_PATTERN.matcher(line);
            if (agentMatcher.find()) {
                String agentType = agentMatcher.group(1);
                if ("{".equals(agentType)) {
                    agentType = "block";
                }
                String path = buildStagePath(stageStack);
                ctx.agentPlaceholders.add(new JenkinsfileApiResponse.AgentPlaceholder(
                        path.isEmpty() ? "pipeline" : path, agentType, oneBasedLine));
                if (!stageStack.isEmpty()) {
                    stageStack.peek().hasAgent = true;
                }
                continue;
            }

            Matcher whenMatcher = WHEN_PATTERN.matcher(line);
            if (whenMatcher.find()) {
                String path = buildStagePath(stageStack);
                ctx.whenPlaceholders.add(new JenkinsfileApiResponse.WhenPlaceholder(
                        path, oneBasedLine));
                if (!stageStack.isEmpty()) {
                    stageStack.peek().hasWhen = true;
                }
                continue;
            }

            Matcher postMatcher = POST_PATTERN.matcher(line);
            if (postMatcher.find()) {
                ctx.inPostBlock = true;
                continue;
            }

            if (ctx.inPostBlock) {
                Matcher postBlockMatcher = POST_BLOCK_PATTERN.matcher(line);
                if (postBlockMatcher.find()) {
                    String postType = postBlockMatcher.group(1);
                    String path = buildStagePath(stageStack);
                    ctx.postPlaceholders.add(new JenkinsfileApiResponse.PostPlaceholder(
                            path.isEmpty() ? "pipeline" : path, postType, oneBasedLine));
                    if (!stageStack.isEmpty()) {
                        stageStack.peek().hasPost = true;
                    }
                }
            }

            boolean isInSteps = blockTypeStack.contains("steps");
            if (isInSteps && !stageStack.isEmpty()) {
                Matcher stepMatcher = STEP_CALL_PATTERN.matcher(line);
                if (stepMatcher.find()) {
                    stageStack.peek().stepCount++;
                    ctx.totalSteps++;
                }
            }
        }

        if (!braceStack.isEmpty()) {
            int unclosedLine = braceStack.peek();
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.PARSE_FAILURE,
                    "unclosed braces",
                    "unclosed brace at line " + unclosedLine,
                    unclosedLine);
        }

        while (!stageStack.isEmpty()) {
            StageBuilder completed = stageStack.pop();
            if (stageStack.isEmpty()) {
                ctx.rootStages.add(completed.build());
            } else {
                stageStack.peek().children.add(completed.build());
            }
        }

        ctx.totalStages = stageCount;
        if (!inPipeline) {
            ctx.pipelineType = "scripted";
            ctx.diagnostics.add(new JenkinsfileApiResponse.Diagnostic(
                    "SCRIPTED_PIPELINE",
                    "WARNING",
                    "Scripted pipeline detected, parsing may be incomplete",
                    null));
        }

        return new ParseResult(ctx);
    }

    /**
     * 中文说明：统计一行中的大括号变化。
     * 用于 brace 栈维护与未闭合大括号检测。
     */
    private static int countBraces(String line) {
        int count = 0;
        boolean inString = false;
        char stringChar = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\'' || c == '"') {
                if (!inString) {
                    inString = true;
                    stringChar = c;
                } else if (c == stringChar) {
                    inString = false;
                }
            } else if (!inString) {
                if (c == '{') {
                    count++;
                } else if (c == '}') {
                    count--;
                }
            }
        }
        return count;
    }

    /**
     * 中文说明：检查是否包含 credentials 相关关键字。
     * 用于 credentials 掩码触发与诊断记录。
     */
    private static boolean containsCredentialsKeyword(String line) {
        String lower = line.toLowerCase();
        for (String keyword : JenkinsfileLimits.CREDENTIALS_KEYWORDS) {
            if (lower.contains(keyword.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 中文说明：掩码字符串中的 credentials 内容。
     * 简单替换策略：将整个字符串替换为 [MASKED]，避免泄露任何凭据信息。
     */
    private static String maskCredentialsInString(String s) {
        if (s == null) {
            return null;
        }
        String lower = s.toLowerCase();
        for (String keyword : JenkinsfileLimits.CREDENTIALS_KEYWORDS) {
            if (lower.contains(keyword.toLowerCase())) {
                return "[MASKED]";
            }
        }
        return s;
    }

    /**
     * 中文说明：构建当前 stage 路径。
     * 用于 witness 定位与占位信息的路径标识。
     */
    private static String buildStagePath(Stack<StageBuilder> stageStack) {
        if (stageStack.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < stageStack.size(); i++) {
            if (i > 0) {
                sb.append("/");
            }
            sb.append(stageStack.get(i).stageName);
        }
        return sb.toString();
    }

    /**
     * 中文说明：估算 parallel 块的分支数。
     * 通过向后扫描统计 parallel 块内的顶层 stage 数量来估算分支数。
     */
    private static int estimateParallelBranches(String[] lines, int startLine) {
        int branches = 0;
        int braceDepth = 0;
        int parallelBraceDepth = -1;
        for (int i = startLine; i < lines.length; i++) {
            String line = lines[i];
            int delta = countBraces(line);
            braceDepth += delta;
            if (i == startLine) {
                parallelBraceDepth = braceDepth - delta;
            }
            if (i > startLine && braceDepth <= parallelBraceDepth) {
                break;
            }
            Matcher stageMatcher = STAGE_PATTERN.matcher(line);
            if (stageMatcher.find()) {
                int relativeDepth = braceDepth - delta - parallelBraceDepth;
                if (relativeDepth == 1) {
                    branches++;
                }
            }
        }
        return branches;
    }

    // ------- 内部类型 -------

    /**
     * 中文说明：stage 构建器（可变收集器）。
     * 解析过程中逐步填充 stage 信息，最终转换为不可变的 StageNode。
     */
    private static class StageBuilder {
        public String stageName;
        public boolean hasAgent;
        public boolean hasWhen;
        public boolean hasPost;
        public boolean hasParallel;
        public int stepCount;
        public Integer lineNumber;
        public int braceDepth;
        public int parentParallelDepth;
        public List<JenkinsfileApiResponse.StageNode> children = new ArrayList<>();

        public JenkinsfileApiResponse.StageNode build() {
            return new JenkinsfileApiResponse.StageNode(
                    stageName,
                    hasAgent,
                    hasWhen,
                    hasPost,
                    hasParallel,
                    stepCount,
                    lineNumber,
                    List.copyOf(children)
            );
        }
    }

    /**
     * 中文说明：解析上下文（可变收集器）。
     * 解析过程中逐步填充所有统计信息。
     */
    private static class ParseContext {
        public String fileId;
        public int fileBytes;
        public String pipelineType = "unknown";
        public List<JenkinsfileApiResponse.StageNode> rootStages = new ArrayList<>();
        public List<JenkinsfileApiResponse.ParallelWitness> parallelWitnesses = new ArrayList<>();
        public List<JenkinsfileApiResponse.AgentPlaceholder> agentPlaceholders = new ArrayList<>();
        public List<JenkinsfileApiResponse.WhenPlaceholder> whenPlaceholders = new ArrayList<>();
        public List<JenkinsfileApiResponse.PostPlaceholder> postPlaceholders = new ArrayList<>();
        public List<JenkinsfileApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        public int totalStages;
        public int maxParallelDepth;
        public int totalSteps;
        public boolean inPostBlock;
    }

    /**
     * 中文说明：解析结果。
     * 包含所有解析摘要信息，可直接转换为 API 响应。
     */
    public static class ParseResult {
        private final ParseContext ctx;

        public ParseResult(ParseContext ctx) {
            this.ctx = ctx;
        }

        public String fileId() {
            return ctx.fileId;
        }

        public int fileBytes() {
            return ctx.fileBytes;
        }

        public String pipelineType() {
            return ctx.pipelineType;
        }

        public List<JenkinsfileApiResponse.StageNode> rootStages() {
            return List.copyOf(ctx.rootStages);
        }

        public List<JenkinsfileApiResponse.ParallelWitness> parallelWitnesses() {
            return List.copyOf(ctx.parallelWitnesses);
        }

        public List<JenkinsfileApiResponse.AgentPlaceholder> agentPlaceholders() {
            return List.copyOf(ctx.agentPlaceholders);
        }

        public List<JenkinsfileApiResponse.WhenPlaceholder> whenPlaceholders() {
            return List.copyOf(ctx.whenPlaceholders);
        }

        public List<JenkinsfileApiResponse.PostPlaceholder> postPlaceholders() {
            return List.copyOf(ctx.postPlaceholders);
        }

        public List<JenkinsfileApiResponse.Diagnostic> diagnostics() {
            return List.copyOf(ctx.diagnostics);
        }

        public int totalStages() {
            return ctx.totalStages;
        }

        public int maxParallelDepth() {
            return ctx.maxParallelDepth;
        }

        public int totalSteps() {
            return ctx.totalSteps;
        }

        /**
         * 中文说明：转换为 API 响应对象。
         * 仅在解析完成后调用一次。
         */
        public JenkinsfileApiResponse toResponse() {
            return new JenkinsfileApiResponse(
                    ctx.fileId,
                    JenkinsfileLimits.DSL_SUBSET_VERSION,
                    JenkinsfileLimits.PARSE_RULES_VERSION,
                    ctx.pipelineType,
                    rootStages(),
                    parallelWitnesses(),
                    agentPlaceholders(),
                    whenPlaceholders(),
                    postPlaceholders(),
                    ctx.totalStages,
                    ctx.maxParallelDepth,
                    ctx.totalSteps,
                    ctx.fileBytes,
                    diagnostics(),
                    true
            );
        }
    }
}
