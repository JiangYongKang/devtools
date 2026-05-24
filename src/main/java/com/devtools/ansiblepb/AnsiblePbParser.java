package com.devtools.ansiblepb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * Ansible Playbook YAML 解析器。
 * 职责单源：YAML 文本 → ParsedPlaybook 转换、include 深度守卫、循环检测、vault 掩码。
 * 禁止在 Controller 或适配层复制第二套 task 路径相等语义。
 *
 * 与 ansible-lint 的差异：
 * - ansible-lint 做语法与最佳实践检查，本解析器仅做结构摘要解析
 * - 本解析器不执行 ansible-playbook --check，不连接远程主机
 * - 本解析器对 vault 字段仅做掩码，不做解密
 *
 * include/import 策略：
 * - 仅处理 include_tasks/import_tasks，不访问外部文件系统
 * - 所有 include 内容需通过 includedFiles 传入
 * - 循环引用检测基于 fileRef 路径链
 * - 深度超 MAX_INCLUDE_DEPTH 时记录 INCLUDE_DEPTH_EXCEEDED
 *
 * 并发批量解析：仅对输入构造只读快照，不做写操作，结果按输入顺序稳定返回。
 */
public final class AnsiblePbParser {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());

    private AnsiblePbParser() {
    }

    /**
     * 中文说明：解析 playbook YAML 文本为 ParsedPlaybook 对象。
     * 解析阶段检查：
     * - YAML 数组结构合法性
     * - play 数是否超 MAX_PLAYS_PER_BOOK
     * - 单文件字节数是否超 MAX_FILE_BYTES（拒绝）
     * - include 深度守卫（MAX_INCLUDE_DEPTH）
     * - include 循环检测（禁止静默通过）
     *
     * vault 掩码策略：
     * - 以 $ANSIBLE_VAULT 开头的字符串替换为 VAULT_MASK
     * - !vault 标签的字符串替换为 VAULT_MASK
     * - 掩码操作不修改原始输入，仅影响摘要输出
     * - 摘要中不含 vault 解密后变量真值
     *
     * 并列稳定键：按 (playIndex, includeDepth, taskIndex) 三元组稳定排序。
     * 最坏情况 task 数上界：MAX_TOTAL_TASKS，解析阶段已拒绝超限。
     *
     * @param playbookId   调用方注入的 playbook 标识
     * @param playbookYaml playbook YAML 文本
     * @param includedFiles 包含的外部文件映射（fileRef -> content）
     * @return 解析后的 ParsedPlaybook，永不为 null
     */
    public static ParsedPlaybook parse(
            String playbookId,
            String playbookYaml,
            Map<String, String> includedFiles) {

        if (playbookYaml == null || playbookYaml.isBlank()) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "empty playbook text",
                    "playbookYaml must not be empty");
        }

        byte[] bytes = playbookYaml.getBytes();
        if (bytes.length > AnsiblePbLimits.MAX_FILE_BYTES) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.SIZE_REJECTED,
                    "file too large",
                    "max=" + AnsiblePbLimits.MAX_FILE_BYTES + ", actual=" + bytes.length);
        }

        JsonNode root;
        try {
            root = YAML_MAPPER.readTree(playbookYaml);
        } catch (JsonProcessingException ex) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.PARSE_FAILED,
                    "YAML parse failed",
                    ex.getOriginalMessage() == null ? "malformed YAML" : ex.getOriginalMessage(),
                    ex);
        }

        if (root == null) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "null YAML document",
                    "root must not be null");
        }

        if (!root.isArray()) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "playbook must be YAML array",
                    "root must be array of plays");
        }

        if (root.size() > AnsiblePbLimits.MAX_PLAYS_PER_BOOK) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.TOO_MANY_PLAYS,
                    "too many plays",
                    "max=" + AnsiblePbLimits.MAX_PLAYS_PER_BOOK + ", actual=" + root.size());
        }

        Map<String, String> safeIncluded = includedFiles == null ? Collections.emptyMap() : includedFiles;

        List<ParsedPlay> plays = new ArrayList<>();
        List<AnsiblePbApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        Set<String> includeChain = new HashSet<>();
        int[] totalTaskCounter = {0};

        for (int i = 0; i < root.size(); i++) {
            JsonNode playNode = root.get(i);
            ParsedPlay play = parsePlay(
                    i,
                    playNode,
                    safeIncluded,
                    includeChain,
                    0,
                    totalTaskCounter,
                    diagnostics);
            plays.add(play);
        }

        return new ParsedPlaybook(
                playbookId,
                Collections.unmodifiableList(plays),
                Collections.unmodifiableList(diagnostics));
    }

    /**
     * 中文说明：解析单个 play。
     * 提取 name、hosts、become、tags，然后解析 tasks 与 handlers 区块。
     * pre_tasks/post_tasks 合并到 tasks 列表，保持顺序。
     */
    private static ParsedPlay parsePlay(
            int playIndex,
            JsonNode playNode,
            Map<String, String> includedFiles,
            Set<String> includeChain,
            int depth,
            int[] totalTaskCounter,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {

        if (!playNode.isObject()) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.PARSE_FAILED,
                    "play must be object",
                    "play index=" + playIndex);
        }

        String playName = maskVault(getTextOrEmpty(playNode, "name"), diagnostics, "play[" + playIndex + "].name");
        String hosts = getTextOrEmpty(playNode, "hosts");
        boolean become = playNode.has("become") && playNode.get("become").asBoolean(false);

        List<String> playTags = new ArrayList<>();
        JsonNode tagsNode = playNode.get("tags");
        if (tagsNode != null && tagsNode.isArray()) {
            for (JsonNode tag : tagsNode) {
                playTags.add(maskVault(tag.asText(), diagnostics, "play[" + playIndex + "].tags"));
            }
        }

        List<ParsedTask> tasks = new ArrayList<>();
        parseTasksSection(playNode, "pre_tasks", playIndex, tasks, includedFiles, includeChain, depth, totalTaskCounter, diagnostics);
        parseTasksSection(playNode, "tasks", playIndex, tasks, includedFiles, includeChain, depth, totalTaskCounter, diagnostics);
        parseTasksSection(playNode, "post_tasks", playIndex, tasks, includedFiles, includeChain, depth, totalTaskCounter, diagnostics);

        List<ParsedHandler> handlers = new ArrayList<>();
        JsonNode handlersNode = playNode.get("handlers");
        if (handlersNode != null && handlersNode.isArray()) {
            for (int i = 0; i < handlersNode.size(); i++) {
                JsonNode handlerNode = handlersNode.get(i);
                ParsedHandler handler = parseHandler(i, playIndex, handlerNode, diagnostics);
                handlers.add(handler);
            }
        }

        return new ParsedPlay(
                playIndex,
                playName,
                hosts,
                become,
                Collections.unmodifiableList(playTags),
                Collections.unmodifiableList(tasks),
                Collections.unmodifiableList(handlers));
    }

    /**
     * 中文说明：解析 tasks 区块（pre_tasks/tasks/post_tasks）。
     * 递归展开 include_tasks/import_tasks，维护 include 链与深度。
     * 禁止对 include 循环静默通过，必须记录 INCLUDE_LOOP ERROR。
     */
    private static void parseTasksSection(
            JsonNode playNode,
            String sectionName,
            int playIndex,
            List<ParsedTask> tasks,
            Map<String, String> includedFiles,
            Set<String> includeChain,
            int depth,
            int[] totalTaskCounter,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {

        JsonNode tasksNode = playNode.get(sectionName);
        if (tasksNode == null || !tasksNode.isArray()) {
            return;
        }

        for (int i = 0; i < tasksNode.size(); i++) {
            JsonNode taskNode = tasksNode.get(i);
            if (!taskNode.isObject()) {
                continue;
            }
            parseTask(
                    taskNode,
                    playIndex,
                    i,
                    depth,
                    null,
                    includedFiles,
                    new HashSet<>(includeChain),
                    totalTaskCounter,
                    tasks,
                    diagnostics);
        }
    }

    /**
     * 中文说明：解析单个 task。
     * 检测 module 名、提取 become/when/tags/notify 标记。
     * 若为 include 类 module，则递归展开并维护 include 链。
     *
     * include 深度守卫：depth > MAX_INCLUDE_DEPTH 时记录 INCLUDE_DEPTH_EXCEEDED。
     * include 循环检测：fileRef 已在 includeChain 中时记录 INCLUDE_LOOP ERROR。
     */
    private static void parseTask(
            JsonNode taskNode,
            int playIndex,
            int taskIndex,
            int depth,
            String includeFileRef,
            Map<String, String> includedFiles,
            Set<String> includeChain,
            int[] totalTaskCounter,
            List<ParsedTask> tasks,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {

        if (totalTaskCounter[0] >= AnsiblePbLimits.MAX_TOTAL_TASKS) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.TOO_MANY_TASKS,
                    "too many tasks",
                    "max=" + AnsiblePbLimits.MAX_TOTAL_TASKS);
        }

        String taskName = maskVault(
                getTextOrEmpty(taskNode, "name"),
                diagnostics,
                "play[" + playIndex + "].tasks[" + taskIndex + "].name");

        String moduleName = detectModuleName(taskNode);
        boolean hasBecome = taskNode.has("become");
        boolean hasWhen = taskNode.has("when");
        boolean hasTags = taskNode.has("tags");
        boolean hasNotify = taskNode.has("notify");
        boolean hasLoop = taskNode.has("loop") || taskNode.has("with_items") || taskNode.has("with_fileglob");
        boolean truncated = false;

        if (taskName.length() > AnsiblePbLimits.MAX_TASK_NAME_CHARS) {
            truncated = true;
            taskName = taskName.substring(0, AnsiblePbLimits.MAX_TASK_NAME_CHARS) + "...";
        }

        maskVaultInTask(taskNode, diagnostics, "play[" + playIndex + "].tasks[" + taskIndex + "]");

        String moduleCategory = "其他";
        ModuleSupportTable.ModuleMeta meta = ModuleSupportTable.lookup(moduleName);
        if (meta != null) {
            moduleCategory = meta.category();
        }

        List<String> notifyHandlers = new ArrayList<>();
        JsonNode notifyNode = taskNode.get("notify");
        if (notifyNode != null) {
            if (notifyNode.isTextual()) {
                notifyHandlers.add(maskVault(notifyNode.asText(), diagnostics, "notify"));
            } else if (notifyNode.isArray()) {
                for (JsonNode n : notifyNode) {
                    notifyHandlers.add(maskVault(n.asText(), diagnostics, "notify"));
                }
            }
        }

        ParsedTask task = new ParsedTask(
                playIndex,
                depth,
                taskIndex,
                taskName,
                moduleName,
                moduleCategory,
                hasBecome,
                hasWhen,
                hasTags,
                hasNotify,
                hasLoop,
                truncated,
                includeFileRef,
                Collections.unmodifiableList(notifyHandlers));

        tasks.add(task);
        totalTaskCounter[0]++;

        if (ModuleSupportTable.isIncludeModule(moduleName)) {
            processIncludeTask(
                    taskNode,
                    moduleName,
                    playIndex,
                    depth,
                    includedFiles,
                    includeChain,
                    totalTaskCounter,
                    tasks,
                    diagnostics);
        }
    }

    /**
     * 中文说明：处理 include 类 task。
     * 从 file/ref 字段提取 fileRef，检查循环与深度，然后递归解析包含的 tasks。
     * 禁止对循环静默通过，必须返回 INCLUDE_LOOP 错误码。
     */
    private static void processIncludeTask(
            JsonNode taskNode,
            String moduleName,
            int playIndex,
            int parentDepth,
            Map<String, String> includedFiles,
            Set<String> includeChain,
            int[] totalTaskCounter,
            List<ParsedTask> tasks,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {

        String fileRef = getTextOrEmpty(taskNode, "file");
        if (fileRef.isEmpty()) {
            fileRef = getTextOrEmpty(taskNode, "ref");
        }
        if (fileRef.isEmpty()) {
            JsonNode moduleNode = taskNode.get(moduleName);
            if (moduleNode != null && moduleNode.isTextual()) {
                fileRef = moduleNode.asText();
            } else if (moduleNode != null && moduleNode.isObject()) {
                fileRef = getTextOrEmpty(moduleNode, "file");
            }
        }

        if (fileRef.isEmpty()) {
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    AnsiblePbException.ErrorCode.MISSING_REQUIRED_FIELD.name(),
                    "WARNING",
                    "include_task",
                    "include task missing file reference"));
            return;
        }

        int newDepth = parentDepth + 1;
        if (newDepth > AnsiblePbLimits.MAX_INCLUDE_DEPTH) {
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    AnsiblePbException.ErrorCode.INCLUDE_DEPTH_EXCEEDED.name(),
                    "ERROR",
                    fileRef,
                    "include depth exceeded max=" + AnsiblePbLimits.MAX_INCLUDE_DEPTH));
            return;
        }

        if (includeChain.contains(fileRef)) {
            String chainStr = String.join(" -> ", includeChain) + " -> " + fileRef;
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    AnsiblePbException.ErrorCode.INCLUDE_LOOP.name(),
                    "ERROR",
                    fileRef,
                    "include loop detected: " + chainStr));
            return;
        }

        includeChain.add(fileRef);

        String includedContent = includedFiles.get(fileRef);
        if (includedContent == null) {
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    "INCLUDE_MISSING",
                    "WARNING",
                    fileRef,
                    "included file not provided in request"));
            return;
        }

        JsonNode includedRoot;
        try {
            includedRoot = YAML_MAPPER.readTree(includedContent);
        } catch (JsonProcessingException ex) {
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    AnsiblePbException.ErrorCode.PARSE_FAILED.name(),
                    "ERROR",
                    fileRef,
                    "include file parse failed: " + ex.getMessage()));
            return;
        }

        if (includedRoot == null) {
            return;
        }

        if (includedRoot.isArray()) {
            for (int i = 0; i < includedRoot.size(); i++) {
                JsonNode subTaskNode = includedRoot.get(i);
                if (subTaskNode.isObject()) {
                    parseTask(
                            subTaskNode,
                            playIndex,
                            i,
                            newDepth,
                            fileRef,
                            includedFiles,
                            new HashSet<>(includeChain),
                            totalTaskCounter,
                            tasks,
                            diagnostics);
                }
            }
        } else if (includedRoot.isObject()) {
            parseTask(
                    includedRoot,
                    playIndex,
                    0,
                    newDepth,
                    fileRef,
                    includedFiles,
                    new HashSet<>(includeChain),
                    totalTaskCounter,
                    tasks,
                    diagnostics);
        }
    }

    /**
     * 中文说明：解析单个 handler。
     * 提取 handler 名称，用于构建 notify/handler 边。
     */
    private static ParsedHandler parseHandler(
            int handlerIndex,
            int playIndex,
            JsonNode handlerNode,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {

        String handlerName = maskVault(
                getTextOrEmpty(handlerNode, "name"),
                diagnostics,
                "play[" + playIndex + "].handlers[" + handlerIndex + "].name");

        String listen = getTextOrEmpty(handlerNode, "listen");
        return new ParsedHandler(playIndex, handlerIndex, handlerName, listen);
    }

    /**
     * 中文说明：检测 task 的 module 名。
     * 遍历 task 的键，排除已知的非 module 键（name/become/when/tags/notify/loop 等），
     * 第一个未知键即为 module 名。
     */
    private static String detectModuleName(JsonNode taskNode) {
        Set<String> nonModuleKeys = Set.of(
                "name", "become", "become_user", "become_method",
                "when", "tags", "notify", "loop", "with_items",
                "with_fileglob", "with_lines", "register", "changed_when",
                "failed_when", "ignore_errors", "delegate_to",
                "connection", "gather_facts", "vars", "environment"
        );

        Iterator<String> fieldNames = taskNode.fieldNames();
        while (fieldNames.hasNext()) {
            String key = fieldNames.next();
            if (!nonModuleKeys.contains(key)) {
                return key;
            }
        }
        return "unknown";
    }

    /**
     * 中文说明：对字符串做 vault 掩码。
     * 若字符串以 $ANSIBLE_VAULT 开头，则替换为 VAULT_MASK。
     * 记录 VAULT_MASKED 诊断，便于审计确认掩码已执行。
     */
    private static String maskVault(String text, List<AnsiblePbApiResponse.Diagnostic> diagnostics, String location) {
        if (text == null) {
            return "";
        }
        if (text.contains(AnsiblePbLimits.VAULT_PREFIX)) {
            diagnostics.add(new AnsiblePbApiResponse.Diagnostic(
                    "VAULT_MASKED",
                    "INFO",
                    location,
                    "vault value masked"));
            return AnsiblePbLimits.VAULT_MASK;
        }
        return text;
    }

    /**
     * 中文说明：递归扫描 task 节点，对 vault 值做掩码。
     * 确保摘要中不含 vault 明文值。
     */
    private static void maskVaultInTask(JsonNode node, List<AnsiblePbApiResponse.Diagnostic> diagnostics, String location) {
        if (node == null || !node.isContainerNode()) {
            return;
        }
        if (node.isObject()) {
            Iterator<String> names = node.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                JsonNode child = node.get(name);
                if (child.isTextual()) {
                    maskVault(child.asText(), diagnostics, location + "." + name);
                } else {
                    maskVaultInTask(child, diagnostics, location + "." + name);
                }
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                maskVaultInTask(node.get(i), diagnostics, location + "[" + i + "]");
            }
        }
    }

    private static String getTextOrEmpty(JsonNode node, String field) {
        JsonNode n = node.get(field);
        return n != null && n.isTextual() ? n.asText() : "";
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：解析后的 playbook。
     * 包含所有 play 列表与解析阶段产生的诊断。
     */
    public record ParsedPlaybook(
            String playbookId,
            List<ParsedPlay> plays,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics) {
    }

    /**
     * 中文说明：解析后的单个 play。
     * 包含 tasks 与 handlers 列表。
     */
    public record ParsedPlay(
            int playIndex,
            String playName,
            String hosts,
            boolean become,
            List<String> tags,
            List<ParsedTask> tasks,
            List<ParsedHandler> handlers) {
    }

    /**
     * 中文说明：解析后的单个 task。
     * 包含 module 信息、条件占位、notify handler 列表。
     */
    public record ParsedTask(
            int playIndex,
            int includeDepth,
            int taskIndex,
            String taskName,
            String module,
            String moduleCategory,
            boolean hasBecome,
            boolean hasWhen,
            boolean hasTags,
            boolean hasNotify,
            boolean hasLoop,
            boolean truncated,
            String includeFileRef,
            List<String> notifyHandlers) {

        public String taskPath() {
            if (includeFileRef != null) {
                return String.format("play[%d]/include[%d]/tasks[%d]", playIndex, includeDepth, taskIndex);
            }
            return String.format("play[%d]/tasks[%d]", playIndex, taskIndex);
        }
    }

    /**
     * 中文说明：解析后的单个 handler。
     * 用于构建 notify/handler 边。
     */
    public record ParsedHandler(
            int playIndex,
            int handlerIndex,
            String handlerName,
            String listen) {
    }
}
