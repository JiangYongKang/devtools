package com.devtools.topicpage;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

import com.devtools.topicpage.TopicPageApiResponse.CycleWitness;
import com.devtools.topicpage.TopicPageApiResponse.Diagnostic;
import com.devtools.topicpage.TopicPageApiResponse.LayoutConflictHint;
import com.devtools.topicpage.TopicPageApiResponse.MissingRequiredHint;
import com.devtools.topicpage.TopicPageApiResponse.UnknownComponentHint;
import com.devtools.topicpage.TopicPageParser.ComponentNode;
import com.devtools.topicpage.TopicPageParser.DependencyEdge;
import com.devtools.topicpage.TopicPageParser.ParseResult;

/**
 * 专题页面编排静态分析服务。
 * 职责单源：组件类型校验、布局约束检测、环依赖检测、草稿登记、witness 聚合、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套组件相等语义。
 *
 * 与其他任务的差异已在 DOC 与包注释中重申：
 * - 本服务命名空间 com.devtools.topicpage，不读取其他任务包内字段。
 * - 环检测、布局约束、草稿登记为单源逻辑，禁止在适配层复写。
 *
 * 并发语义：同一 topicId 的草稿保存通过 ConcurrentHashMap.compute 串行化；
 * 不同 topicId 的请求互不阻塞；只读分析不做持久化，结果按组件 id 升序稳定返回。
 * 并发保存同一专题草稿串行化：是，通过 ConcurrentHashMap.compute(topicId, ...) 保证原子性。
 */
@Service
public class TopicPageService {

    private static final int CYCLE_PATH_TRUNCATE_LIMIT = 32;

    private final ConcurrentHashMap<String, DraftRecord> draftStore = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> idempotencyStore = new ConcurrentHashMap<>();

    /**
     * 中文说明：草稿登记记录。
     * draftVersion：草稿版本号；
     * layoutDigest：编排摘要（SHA-256）；
     * idempotencyKey：幂等键；
     * savedAt：保存时间戳；
     * saved：是否已保存（false 表示因错误未保存）。
     * 草稿与发布版本差异：草稿为临时登记（draft-v1 前缀），发布为生产版本（在 DOC 中另行声明），
     * 本服务不连接真实低代码渲染引擎，均为登记占位。
     */
    public record DraftRecord(
            String topicId,
            String draftVersion,
            String layoutDigest,
            String idempotencyKey,
            long savedAt,
            boolean saved,
            String cannotSaveReason) {
    }

    /**
     * 中文说明：单条编排分析与草稿登记入口。
     * 依赖边去重：解析阶段已完成，此处基于去重后的边集进行环检测；
     * 环 witness 截断：环路径超过 CYCLE_PATH_TRUNCATE_LIMIT=32 时截断并标记 truncated=true；
     * 草稿幂等键：基于 topicId + idempotencyKey 判定，相同键返回已有结果不重复登记；
     * 最坏情况组件与边数上界：MAX_COMPONENTS_PER_TOPIC=500, MAX_DEPENDENCY_EDGES=2000；
     * 并发保存同一专题草稿串行化：通过 ConcurrentHashMap.compute(topicId, ...) 保证原子性。
     *
     * @param topicId        专题标识
     * @param layoutText     JSON 编排文本
     * @param failOnCycle    true 时若存在环依赖则抛 CYCLE_BLOCKED
     * @param idempotencyKey 幂等键；相同键重复提交返回已有结果
     * @param ruleVersion    规则版本号；必须与服务端一致
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyzeAndSaveDraft(
            String topicId,
            String layoutText,
            boolean failOnCycle,
            String idempotencyKey,
            String ruleVersion) {

        if (topicId == null || topicId.isBlank()) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "null or blank topicId",
                    "topicId must not be null or blank");
        }

        if (layoutText != null && layoutText.getBytes(StandardCharsets.UTF_8).length > TopicPageLimits.MAX_DRAFT_BYTES) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.DRAFT_TOO_LARGE,
                    "draft text too large",
                    "maxBytes=" + TopicPageLimits.MAX_DRAFT_BYTES
                            + ", actual=" + layoutText.getBytes(StandardCharsets.UTF_8).length);
        }

        if (ruleVersion != null && !TopicPageLimits.ORCHESTRATION_RULE_VERSION.equals(ruleVersion)) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + TopicPageLimits.ORCHESTRATION_RULE_VERSION + ", actual=" + ruleVersion);
        }

        String idemKey = topicId + "|" + (idempotencyKey == null ? "" : idempotencyKey);
        String existingDigest = idempotencyStore.get(idemKey);
        if (existingDigest != null) {
            DraftRecord existing = draftStore.get(topicId);
            if (existing != null && existing.layoutDigest().equals(existingDigest)) {
                return buildResultFromDraft(existing, layoutText);
            }
        }

        ParseResult parsed = TopicPageParser.parse(topicId, layoutText);
        return analyzeParsedAndSave(parsed, layoutText, failOnCycle, idempotencyKey, idemKey);
    }

    /**
     * 中文说明：基于已解析的 ParseResult 执行分析与草稿登记。
     * 用于单测直接构造 ParseResult 对象时复用。
     */
    public AnalysisResult analyzeParsedAndSave(
            ParseResult parsed,
            String layoutText,
            boolean failOnCycle,
            String idempotencyKey,
            String idemKey) {

        List<ComponentNode> components = parsed.components();
        List<DependencyEdge> edges = parsed.edges();

        List<UnknownComponentHint> unknownComponents = new ArrayList<>();
        List<LayoutConflictHint> layoutConflicts = new ArrayList<>();
        List<MissingRequiredHint> missingRequired = new ArrayList<>();
        List<Diagnostic> diagnostics = new ArrayList<>();

        Map<String, ComponentNode> compMap = new HashMap<>();
        for (ComponentNode c : components) {
            compMap.put(c.id(), c);
        }

        Set<String> presentTypes = new HashSet<>();
        for (ComponentNode c : components) {
            ComponentTypeTable.ComponentTypeMeta meta = ComponentTypeTable.typeOf(c.type());
            if (meta == null) {
                unknownComponents.add(new UnknownComponentHint(
                        c.id(),
                        c.type(),
                        "ERROR",
                        "component type not in type table: " + c.type()));
                diagnostics.add(new Diagnostic(
                        "UNKNOWN_COMPONENT_TYPE",
                        "ERROR",
                        "component id=" + c.id() + ", type=" + c.type()));
                continue;
            }
            presentTypes.add(c.type());

            if (meta.maxChildren() >= 0 && c.childrenIds().size() > meta.maxChildren()) {
                layoutConflicts.add(new LayoutConflictHint(
                        c.id(),
                        c.type(),
                        "TOO_MANY_CHILDREN",
                        "ERROR",
                        "component " + c.id() + " has " + c.childrenIds().size()
                                + " children, max=" + meta.maxChildren()));
                diagnostics.add(new Diagnostic(
                        "LAYOUT_CONFLICT",
                        "ERROR",
                        "id=" + c.id() + ", too many children: " + c.childrenIds().size()
                                + " > " + meta.maxChildren()));
            }

            if (c.parentId() != null) {
                ComponentNode parent = compMap.get(c.parentId());
                if (parent != null) {
                    if (!meta.allowedParents().contains(parent.type())) {
                        layoutConflicts.add(new LayoutConflictHint(
                                c.id(),
                                c.type(),
                                "INVALID_PARENT",
                                "ERROR",
                                "component " + c.id() + " of type " + c.type()
                                        + " cannot be child of type " + parent.type()
                                        + "; allowed parents=" + meta.allowedParents()));
                        diagnostics.add(new Diagnostic(
                                "LAYOUT_CONFLICT",
                                "ERROR",
                                "id=" + c.id() + ", invalid parent type=" + parent.type()));
                    }
                }
            } else {
                if (!meta.allowedParents().isEmpty()) {
                    layoutConflicts.add(new LayoutConflictHint(
                            c.id(),
                            c.type(),
                            "REQUIRES_PARENT",
                            "ERROR",
                            "component " + c.id() + " of type " + c.type()
                                    + " requires parent of types " + meta.allowedParents()));
                    diagnostics.add(new Diagnostic(
                            "LAYOUT_CONFLICT",
                            "ERROR",
                            "id=" + c.id() + ", type " + c.type() + " requires parent"));
                }
            }
        }

        for (String reqType : ComponentTypeTable.requiredTypes()) {
            if (!presentTypes.contains(reqType)) {
                missingRequired.add(new MissingRequiredHint(
                        reqType,
                        "ERROR",
                        "missing required component type: " + reqType));
                diagnostics.add(new Diagnostic(
                        "MISSING_REQUIRED",
                        "ERROR",
                        "required type=" + reqType));
            }
        }

        List<CycleWitness> cycleWitnesses = detectCycles(components, edges);

        boolean hasError = !cycleWitnesses.isEmpty()
                || !missingRequired.isEmpty()
                || !unknownComponents.isEmpty()
                || layoutConflicts.stream().anyMatch(h -> "ERROR".equals(h.severity()));

        String digest = computeDigest(parsed);
        String draftVersion = null;
        boolean draftSaved = false;
        String cannotSaveReason = null;

        if (hasError) {
            cannotSaveReason = buildCannotSaveReason(cycleWitnesses, missingRequired, unknownComponents, layoutConflicts);
            if (!cycleWitnesses.isEmpty() && failOnCycle) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.CYCLE_BLOCKED,
                        "cycle blocked by failOnCycle",
                        "cycle count=" + cycleWitnesses.size() + ", firstPath="
                                + cycleWitnesses.getFirst().path());
            }
        } else {
            String finalIdemKey = idemKey;
            String finalDigest = digest;
            DraftRecord record = draftStore.compute(parsed.topicId(), (k, existing) -> {
                if (existing != null && existing.layoutDigest().equals(finalDigest)) {
                    return existing;
                }
                AtomicInteger seq = new AtomicInteger(1);
                if (existing != null) {
                    String[] parts = existing.draftVersion().split("-");
                    try {
                        seq.set(Integer.parseInt(parts[parts.length - 1]) + 1);
                    } catch (NumberFormatException e) {
                        seq.set(1);
                    }
                }
                String ver = TopicPageLimits.DRAFT_VERSION_PREFIX + "-"
                        + parsed.topicId() + "-" + seq.get();
                return new DraftRecord(
                        parsed.topicId(),
                        ver,
                        finalDigest,
                        idempotencyKey,
                        System.currentTimeMillis(),
                        true,
                        null);
            });
            draftVersion = record.draftVersion();
            draftSaved = record.saved();
            idempotencyStore.put(finalIdemKey, finalDigest);
        }

        List<CycleWitness> truncatedWitnesses = truncateWitnesses(cycleWitnesses);

        return new AnalysisResult(
                parsed.topicId(),
                TopicPageLimits.ORCHESTRATION_RULE_VERSION,
                digest,
                components.size(),
                edges.size(),
                !hasError,
                draftVersion,
                draftSaved,
                cannotSaveReason,
                Collections.unmodifiableList(truncatedWitnesses),
                Collections.unmodifiableList(missingRequired),
                Collections.unmodifiableList(layoutConflicts),
                Collections.unmodifiableList(unknownComponents),
                Collections.unmodifiableList(diagnostics),
                !hasError);
    }

    /**
     * 中文说明：批量预检。
     * 对每个请求独立调用 analyzeAndSaveDraft；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作（草稿保存除外，各 topic 独立串行化），结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<TopicPageApiRequest> items) {
        if (items == null) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > TopicPageLimits.MAX_BATCH_ITEMS) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + TopicPageLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<TopicPageBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            TopicPageApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new TopicPageBatchApiResponse.BatchFailure(
                        i,
                        TopicPageException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyzeAndSaveDraft(
                        r.topicId(),
                        r.layoutText(),
                        r.failOnCycle(),
                        r.idempotencyKey(),
                        r.ruleVersion()));
            } catch (TopicPageException ex) {
                results.add(null);
                failures.add(new TopicPageBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：环检测。
     * 基于 DFS 的三色算法，检测所有环并记录 witness 路径。
     * 环 witness 去重：每个环按最小节点 id 作为代表元，避免重复记录旋转等价的环。
     * 最坏情况：N 个节点的完全图有 O(N!) 个环，达到 MAX_WITNESS_COUNT 后停止检测。
     */
    private List<CycleWitness> detectCycles(
            List<ComponentNode> components,
            List<DependencyEdge> edges) {

        Map<String, List<String>> adj = new LinkedHashMap<>();
        for (ComponentNode c : components) {
            adj.put(c.id(), new ArrayList<>());
        }
        for (DependencyEdge e : edges) {
            adj.computeIfAbsent(e.from(), k -> new ArrayList<>()).add(e.to());
        }
        for (List<String> neighbors : adj.values()) {
            Collections.sort(neighbors);
        }

        List<String> nodeIds = new ArrayList<>(adj.keySet());
        Collections.sort(nodeIds);

        Set<String> seenCycles = new HashSet<>();
        List<CycleWitness> witnesses = new ArrayList<>();

        for (String start : nodeIds) {
            if (witnesses.size() >= TopicPageLimits.MAX_WITNESS_COUNT) {
                break;
            }
            List<String> path = new ArrayList<>();
            Set<String> inPath = new HashSet<>();
            dfsFindCycles(start, start, adj, path, inPath, seenCycles, witnesses);
        }

        return witnesses;
    }

    private void dfsFindCycles(
            String current,
            String start,
            Map<String, List<String>> adj,
            List<String> path,
            Set<String> inPath,
            Set<String> seenCycles,
            List<CycleWitness> witnesses) {

        if (witnesses.size() >= TopicPageLimits.MAX_WITNESS_COUNT) {
            return;
        }

        path.add(current);
        inPath.add(current);

        List<String> neighbors = adj.getOrDefault(current, Collections.emptyList());
        for (String next : neighbors) {
            if (next.equals(start) && path.size() >= 1) {
                List<String> cyclePath = new ArrayList<>(path);
                cyclePath.add(start);
                String key = canonicalCycleKey(cyclePath);
                if (seenCycles.add(key)) {
                    boolean truncated = cyclePath.size() > CYCLE_PATH_TRUNCATE_LIMIT;
                    List<String> displayPath = truncated
                            ? cyclePath.subList(0, CYCLE_PATH_TRUNCATE_LIMIT)
                            : cyclePath;
                    witnesses.add(new CycleWitness(
                            "DEPENDENCY_CYCLE",
                            "ERROR",
                            Collections.unmodifiableList(new ArrayList<>(displayPath)),
                            truncated,
                            "cycle detected: " + String.join(" -> ", cyclePath)));
                }
            } else if (!inPath.contains(next) && next.compareTo(start) > 0) {
                dfsFindCycles(next, start, adj, path, inPath, seenCycles, witnesses);
            }
        }

        path.remove(path.size() - 1);
        inPath.remove(current);
    }

    private String canonicalCycleKey(List<String> cyclePath) {
        List<String> nodes = new ArrayList<>(cyclePath.subList(0, cyclePath.size() - 1));
        int minIdx = 0;
        for (int i = 1; i < nodes.size(); i++) {
            if (nodes.get(i).compareTo(nodes.get(minIdx)) < 0) {
                minIdx = i;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(nodes.get((minIdx + i) % nodes.size()));
        }
        return sb.toString();
    }

    /**
     * 中文说明：witness 截断。
     * 超过 MAX_WITNESS_COUNT 时按 path 字典序升序截断保留前 MAX_WITNESS_COUNT 条。
     * 环 witness 截断：path 长度超过 32 时已在检测阶段标记 truncated=true。
     */
    private List<CycleWitness> truncateWitnesses(List<CycleWitness> witnesses) {
        if (witnesses.size() <= TopicPageLimits.MAX_WITNESS_COUNT) {
            return witnesses;
        }
        List<CycleWitness> sorted = new ArrayList<>(witnesses);
        sorted.sort((a, b) -> {
            String sa = String.join(",", a.path());
            String sb = String.join(",", b.path());
            return sa.compareTo(sb);
        });
        return sorted.subList(0, TopicPageLimits.MAX_WITNESS_COUNT);
    }

    /**
     * 中文说明：编排摘要计算。
     * 基于解析后的组件列表（按 id 升序）与边列表（按 from,to 升序）计算 SHA-256。
     * 保证相同专题、草稿版本与规则版本下摘要确定。
     */
    private String computeDigest(ParseResult parsed) {
        StringBuilder sb = new StringBuilder();
        sb.append(parsed.ruleVersion()).append("|");
        for (ComponentNode c : parsed.components()) {
            sb.append(c.id()).append(":").append(c.type()).append(";");
        }
        sb.append("|");
        for (DependencyEdge e : parsed.edges()) {
            sb.append(e.from()).append("->").append(e.to()).append(";");
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "SHA-256 not available",
                    e.getMessage());
        }
    }

    /**
     * 中文说明：构造不可保存原因字符串。
     * 聚合环、缺失必选、未知组件、布局冲突中的 ERROR 级别信息。
     */
    private String buildCannotSaveReason(
            List<CycleWitness> cycles,
            List<MissingRequiredHint> missing,
            List<UnknownComponentHint> unknown,
            List<LayoutConflictHint> layouts) {

        List<String> reasons = new ArrayList<>();
        if (!cycles.isEmpty()) {
            reasons.add("cycles=" + cycles.size());
        }
        if (!missing.isEmpty()) {
            reasons.add("missingRequired=" + missing.size());
        }
        if (!unknown.isEmpty()) {
            reasons.add("unknownComponents=" + unknown.size());
        }
        long layoutErrors = layouts.stream().filter(h -> "ERROR".equals(h.severity())).count();
        if (layoutErrors > 0) {
            reasons.add("layoutErrors=" + layoutErrors);
        }
        return String.join("; ", reasons);
    }

    /**
     * 中文说明：基于已有草稿记录构造结果（幂等返回）。
     */
    private AnalysisResult buildResultFromDraft(DraftRecord record, String layoutText) {
        ParseResult parsed = TopicPageParser.parse(record.topicId(), layoutText);
        return new AnalysisResult(
                record.topicId(),
                TopicPageLimits.ORCHESTRATION_RULE_VERSION,
                record.layoutDigest(),
                parsed.components().size(),
                parsed.edges().size(),
                record.saved(),
                record.draftVersion(),
                record.saved(),
                record.cannotSaveReason(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                record.saved());
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单条编排分析结果。
     * 与 TopicPageApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String topicId,
            String ruleVersion,
            String orchestrationDigest,
            int componentCount,
            int dependencyEdgeCount,
            boolean valid,
            String draftVersion,
            boolean draftSaved,
            String cannotSaveReason,
            List<CycleWitness> cycleWitnesses,
            List<MissingRequiredHint> missingRequired,
            List<LayoutConflictHint> layoutConflicts,
            List<UnknownComponentHint> unknownComponents,
            List<Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 TopicPageBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<TopicPageBatchApiResponse.BatchFailure> partialFailures) {
    }
}
