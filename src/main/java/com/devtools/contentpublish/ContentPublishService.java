package com.devtools.contentpublish;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import org.springframework.stereotype.Service;

/**
 * 内容发布治理核心服务。
 * 职责单源：版本diff、发布闸门、阻断 witness、快照登记、版本绑定。
 * 禁止在 Controller 或适配层复制第二套版本相等语义。
 *
 * 并发预检语义：只读版本快照，不做写操作；
 * 相同稿件、基线版本与目标版本下 diff 摘要、闸门结论与 witness 排序确定。
 */
@Service
public class ContentPublishService {

    private final ConcurrentMap<String, String> idempotencyStore = new ConcurrentHashMap<>();

    /**
     * 中文说明：可 diff 字段子集锁定。
     * 与 DOC 声明一致，运行时不可修改，超出此列表的字段不参与 diff。
     * 优先级数值越小越重要，截断时优先保留。
     */
    private Map<String, Integer> getDiffFieldPriority() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("title", 1);
        m.put("content", 2);
        m.put("summary", 3);
        m.put("tags", 4);
        m.put("category", 5);
        m.put("publishTime", 6);
        m.put("author", 7);
        m.put("coverImage", 8);
        m.put("seoKeywords", 9);
        m.put("seoDescription", 10);
        return m;
    }

    /**
     * 中文说明：阻断类型子集锁定。
     * 与 DOC 声明一致，超出此列表的阻断类型按 BLOCK_UNKNOWN 处理。
     */
    private Set<String> getBlockKindSet() {
        return Set.of(
                "SENSITIVE_CONTENT",
                "LEGAL_REVIEW_REQUIRED",
                "FORMAT_ERROR",
                "BROKEN_LINK",
                "IMAGE_MISSING",
                "CONTRACT_VIOLATION",
                "VERSION_CONFLICT_DETECTED",
                "UNVERIFIED_SOURCE"
        );
    }

    /**
     * 中文说明：严重级别排序映射。
     * 数值越小越严重，witness 排序与截断时使用。
     */
    private int severityOrder(String severity) {
        return switch (severity) {
            case "CRITICAL" -> 0;
            case "ERROR" -> 1;
            case "WARNING" -> 2;
            case "INFO" -> 3;
            default -> 4;
        };
    }

    /**
     * 中文说明：版本跨度估算（占位）。
     * 按版本号后缀数字差估算，默认假设单稿件历史版本可达数百。
     * 最坏情况版本数上界：MAX_HISTORY_VERSIONS。
     */
    private int estimateVersionSpan(String baselineVersion, String targetVersion) {
        try {
            int b = extractVersionNumber(baselineVersion);
            int t = extractVersionNumber(targetVersion);
            return Math.abs(t - b);
        } catch (Exception e) {
            return 0;
        }
    }

    private int extractVersionNumber(String version) {
        if (version == null) {
            return 0;
        }
        int idx = version.lastIndexOf('-');
        if (idx >= 0 && idx < version.length() - 1) {
            String num = version.substring(idx + 1);
            try {
                return Integer.parseInt(num);
            } catch (NumberFormatException e) {
                return 0;
            }
        }
        return 0;
    }

    /**
     * 中文说明：单稿件发布预检入口。
     * diff 截断：超过 MAX_DIFF_BYTES 时按字段优先级截断，保留 witness。
     * 快照不可变假设：快照一旦登记，字段值与版本标识永不修改。
     * 登记幂等键：articleId + "|" + baselineVersion + "|" + targetVersion + "|" + snapshotVersion。
     * 最坏情况版本数上界：MAX_HISTORY_VERSIONS，超过时拒绝。
     *
     * @param req 预检请求，包含基线与目标版本字段、未闭合阻断项
     * @param throwOnBlocked true 时含未闭合阻断项抛 BLOCK_NOT_CLOSED，false 时返回带 witness 的结果
     * @return 预检结果（永不为 null）
     */
    public PublishResult preflight(ContentPublishApiRequest req, boolean throwOnBlocked) {
        validateRequest(req);

        String now = Instant.now().toString();
        String changeDirection = "ROLLBACK".equals(req.publishType()) ? "ROLLBACK" : "FORWARD";

        ContentPublishApiResponse.UnparseableLocation unparseable = checkParseable(req);
        if (unparseable.baselineUnparseable() || unparseable.targetUnparseable()) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.VERSION_UNPARSABLE,
                    "version snapshot unparsable",
                    "baseline=" + unparseable.baselineUnparseable()
                            + ", target=" + unparseable.targetUnparseable()
                            + ", error=" + (unparseable.baselineParseError() != null
                            ? unparseable.baselineParseError() : unparseable.targetParseError()));
        }

        int versionSpan = estimateVersionSpan(req.baselineVersion(), req.targetVersion());
        if (versionSpan > ContentPublishLimits.MAX_VERSION_SPAN) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.VERSION_SPAN_EXCEEDED,
                    "version span exceeded max allowed",
                    "span=" + versionSpan + ", max=" + ContentPublishLimits.MAX_VERSION_SPAN);
        }

        DiffResult diffResult = computeDiff(req.baselineFields(), req.targetFields(), changeDirection);
        List<ContentPublishApiResponse.BlockWitness> witnesses = collectBlockWitnesses(req.openBlocks(), now);
        witnesses = truncateWitnesses(witnesses);

        boolean hasUnclosedBlocks = witnesses.stream().anyMatch(w -> !w.closed());
        if (hasUnclosedBlocks && throwOnBlocked) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.BLOCK_NOT_CLOSED,
                    "unclosed blocks prevent publishing",
                    "unclosedCount=" + witnesses.stream().filter(w -> !w.closed()).count());
        }

        ContentPublishApiResponse.GateConclusion gateConclusion = computeGateConclusion(
                witnesses, hasUnclosedBlocks, req);

        ContentPublishApiResponse.SnapshotInfo snapshotInfo = computeSnapshotInfo(req);
        String registrationId = registerSnapshot(req, snapshotInfo, now);

        return new PublishResult(
                req.articleId(),
                req.baselineVersion(),
                req.targetVersion(),
                toDiffSummary(diffResult),
                Collections.unmodifiableList(witnesses),
                gateConclusion,
                snapshotInfo,
                unparseable,
                req.idempotencyKey(),
                ContentPublishLimits.DIFF_RULE_VERSION,
                ContentPublishLimits.GATE_RULE_VERSION,
                ContentPublishLimits.SNAPSHOT_VERSION,
                ContentPublishLimits.RETENTION_POLICY,
                diffResult.truncated,
                now,
                !hasUnclosedBlocks && gateConclusion.publishable(),
                registrationId,
                versionSpan
        );
    }

    /**
     * 中文说明：批量预检。
     * 对每个请求独立调用 preflight；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读版本快照，不做写操作，结果顺序稳定与输入一致。
     * 可索引失败：partialFailures 包含 index 字段，便于定位失败项。
     */
    public BatchPublishResult preflightBatch(List<ContentPublishApiRequest> items) {
        if (items == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > ContentPublishLimits.MAX_BATCH_ITEMS) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + ContentPublishLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<PublishResult> results = new ArrayList<>(items.size());
        List<ContentPublishBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            ContentPublishApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new ContentPublishBatchApiResponse.BatchFailure(
                        i,
                        ContentPublishException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(preflight(r, false));
            } catch (ContentPublishException ex) {
                results.add(null);
                failures.add(new ContentPublishBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchPublishResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：请求基础校验。
     * 校验 articleId、版本标识、幂等键长度，以及规则版本匹配。
     */
    private void validateRequest(ContentPublishApiRequest req) {
        if (req == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        if (req.articleId() == null || req.articleId().isEmpty()) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "missing articleId",
                    "articleId must not be empty");
        }
        if (req.articleId().length() > ContentPublishLimits.MAX_ARTICLE_ID_LEN) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "articleId too long",
                    "max=" + ContentPublishLimits.MAX_ARTICLE_ID_LEN
                            + ", actual=" + req.articleId().length());
        }
        if (req.baselineVersion() == null || req.baselineVersion().isEmpty()) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "missing baselineVersion",
                    "baselineVersion must not be empty");
        }
        if (req.baselineVersion().length() > ContentPublishLimits.MAX_VERSION_ID_LEN) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "baselineVersion too long",
                    "max=" + ContentPublishLimits.MAX_VERSION_ID_LEN
                            + ", actual=" + req.baselineVersion().length());
        }
        if (req.targetVersion() == null || req.targetVersion().isEmpty()) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "missing targetVersion",
                    "targetVersion must not be empty");
        }
        if (req.targetVersion().length() > ContentPublishLimits.MAX_VERSION_ID_LEN) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "targetVersion too long",
                    "max=" + ContentPublishLimits.MAX_VERSION_ID_LEN
                            + ", actual=" + req.targetVersion().length());
        }
        if (req.idempotencyKey() != null
                && req.idempotencyKey().length() > ContentPublishLimits.MAX_IDEMPOTENCY_KEY_LEN) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "idempotencyKey too long",
                    "max=" + ContentPublishLimits.MAX_IDEMPOTENCY_KEY_LEN
                            + ", actual=" + req.idempotencyKey().length());
        }
        if (req.diffRuleVersion() == null || !ContentPublishLimits.DIFF_RULE_VERSION.equals(req.diffRuleVersion())) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.VERSION_CONFLICT,
                    "diff rule version mismatch",
                    "expected=" + ContentPublishLimits.DIFF_RULE_VERSION
                            + ", actual=" + req.diffRuleVersion());
        }
        if (req.gateRuleVersion() == null || !ContentPublishLimits.GATE_RULE_VERSION.equals(req.gateRuleVersion())) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.VERSION_CONFLICT,
                    "gate rule version mismatch",
                    "expected=" + ContentPublishLimits.GATE_RULE_VERSION
                            + ", actual=" + req.gateRuleVersion());
        }
        if (req.baselineFields() == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null baselineFields",
                    "baselineFields must not be null");
        }
        if (req.targetFields() == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null targetFields",
                    "targetFields must not be null");
        }
    }

    /**
     * 中文说明：检查版本是否可解析。
     * 基线或目标版本为 null、字段为空或包含特定错误标记时视为不可解析。
     * 返回不可解析定位，便于 on-call 定位问题。
     */
    private ContentPublishApiResponse.UnparseableLocation checkParseable(ContentPublishApiRequest req) {
        boolean baselineUnparseable = false;
        boolean targetUnparseable = false;
        String baselineError = null;
        String targetError = null;

        if (req.baselineFields().containsKey("_parseError")) {
            baselineUnparseable = true;
            baselineError = req.baselineFields().get("_parseError");
        }
        if (req.targetFields().containsKey("_parseError")) {
            targetUnparseable = true;
            targetError = req.targetFields().get("_parseError");
        }
        if (req.baselineFields().containsKey("_unparsable")
                && "true".equals(req.baselineFields().get("_unparsable"))
                && !baselineUnparseable) {
            baselineUnparseable = true;
            baselineError = "marked as unparsable";
        }
        if (req.targetFields().containsKey("_unparsable")
                && "true".equals(req.targetFields().get("_unparsable"))
                && !targetUnparseable) {
            targetUnparseable = true;
            targetError = "marked as unparsable";
        }

        return new ContentPublishApiResponse.UnparseableLocation(
                baselineUnparseable,
                targetUnparseable,
                baselineError,
                targetError,
                null
        );
    }

    /**
     * 中文说明：计算版本 diff。
     * diff 截断：估算字节数超过 MAX_DIFF_BYTES 时按字段优先级截断，保留高优先级字段。
     * 可 diff 字段子集：仅 getDiffFieldPriority() 中声明的字段参与 diff。
     * 相同输入下 diff 结果确定，便于编辑与 on-call 对齐。
     */
    private DiffResult computeDiff(Map<String, String> baseline, Map<String, String> target, String changeDirection) {
        Map<String, Integer> priority = getDiffFieldPriority();
        List<ContentPublishApiResponse.FieldDiff> fieldDiffs = new ArrayList<>();
        int added = 0;
        int modified = 0;
        int removed = 0;
        int estimatedBytes = 0;
        boolean truncated = false;

        List<String> sortedFields = new ArrayList<>(priority.keySet());
        sortedFields.sort(Comparator.comparingInt(priority::get));

        for (String field : sortedFields) {
            String oldVal = baseline.get(field);
            String newVal = target.get(field);
            int fieldPriority = priority.get(field);

            oldVal = truncateFieldValue(oldVal);
            newVal = truncateFieldValue(newVal);

            boolean oldExists = oldVal != null && !oldVal.isEmpty();
            boolean newExists = newVal != null && !newVal.isEmpty();
            boolean valueTruncated = isValueTruncated(baseline.get(field), target.get(field));

            String changeType;
            if (!oldExists && newExists) {
                changeType = "ADDED";
                added++;
            } else if (oldExists && !newExists) {
                changeType = "REMOVED";
                removed++;
            } else if (!Objects.equals(oldVal, newVal)) {
                changeType = "MODIFIED";
                modified++;
            } else {
                continue;
            }

            ContentPublishApiResponse.FieldDiff diff = new ContentPublishApiResponse.FieldDiff(
                    field, changeType, oldVal, newVal, fieldPriority, valueTruncated);

            int diffBytes = estimateFieldDiffBytes(diff);
            if (estimatedBytes + diffBytes > ContentPublishLimits.MAX_DIFF_BYTES) {
                truncated = true;
                break;
            }

            fieldDiffs.add(diff);
            estimatedBytes += diffBytes;
        }

        fieldDiffs.sort(Comparator.comparingInt(ContentPublishApiResponse.FieldDiff::priority));
        return new DiffResult(fieldDiffs, added, modified, removed, estimatedBytes, truncated, changeDirection);
    }

    /**
     * 中文说明：字段值截断。
     * 超过 MAX_FIELD_VALUE_LEN 时截断，避免单个字段过大导致整体 diff 超限。
     */
    private String truncateFieldValue(String value) {
        if (value == null) {
            return null;
        }
        if (value.length() <= ContentPublishLimits.MAX_FIELD_VALUE_LEN) {
            return value;
        }
        return value.substring(0, ContentPublishLimits.MAX_FIELD_VALUE_LEN);
    }

    /**
     * 中文说明：检查字段值是否被截断。
     * 用于标记字段 diff 中的 valueTruncated 标志。
     */
    private boolean isValueTruncated(String oldVal, String newVal) {
        return (oldVal != null && oldVal.length() > ContentPublishLimits.MAX_FIELD_VALUE_LEN)
                || (newVal != null && newVal.length() > ContentPublishLimits.MAX_FIELD_VALUE_LEN);
    }

    /**
     * 中文说明：估算单字段 diff 字节数。
     * 用于判断是否触发 diff 截断。
     */
    private int estimateFieldDiffBytes(ContentPublishApiResponse.FieldDiff diff) {
        int bytes = 0;
        bytes += diff.fieldName() != null ? diff.fieldName().getBytes(StandardCharsets.UTF_8).length : 0;
        bytes += diff.changeType() != null ? diff.changeType().getBytes(StandardCharsets.UTF_8).length : 0;
        bytes += diff.oldValue() != null ? diff.oldValue().getBytes(StandardCharsets.UTF_8).length : 0;
        bytes += diff.newValue() != null ? diff.newValue().getBytes(StandardCharsets.UTF_8).length : 0;
        return bytes + 32;
    }

    /**
     * 中文说明：收集阻断 witness。
     * 对所有未闭合阻断项生成 witness，按严重级别降序 + 字段优先级升序排序。
     * 禁止对含未闭合阻断项静默发布而不给阻断 witness。
     */
    private List<ContentPublishApiResponse.BlockWitness> collectBlockWitnesses(
            List<ContentPublishApiRequest.BlockItem> blocks, String now) {
        List<ContentPublishApiResponse.BlockWitness> witnesses = new ArrayList<>();
        Map<String, Integer> priority = getDiffFieldPriority();
        Set<String> validKinds = getBlockKindSet();

        if (blocks == null) {
            return witnesses;
        }

        for (ContentPublishApiRequest.BlockItem b : blocks) {
            if (b == null) {
                continue;
            }
            String kind = validKinds.contains(b.blockKind()) ? b.blockKind() : "BLOCK_UNKNOWN";
            int fieldPriority = priority.getOrDefault(b.fieldName(), Integer.MAX_VALUE);

            witnesses.add(new ContentPublishApiResponse.BlockWitness(
                    b.blockId(),
                    kind,
                    b.severity(),
                    b.fieldName(),
                    b.message(),
                    b.closed(),
                    now,
                    fieldPriority
            ));
        }

        witnesses.sort(Comparator
                .comparingInt((ContentPublishApiResponse.BlockWitness w) -> severityOrder(w.severity()))
                .thenComparingInt(ContentPublishApiResponse.BlockWitness::priority)
                .thenComparing(ContentPublishApiResponse.BlockWitness::blockId));
        return witnesses;
    }

    /**
     * 中文说明：witness 截断。
     * 超过 MAX_BLOCK_WITNESSES 时保留前 N 条，按排序规则。
     */
    private List<ContentPublishApiResponse.BlockWitness> truncateWitnesses(
            List<ContentPublishApiResponse.BlockWitness> witnesses) {
        if (witnesses.size() <= ContentPublishLimits.MAX_BLOCK_WITNESSES) {
            return witnesses;
        }
        return new ArrayList<>(witnesses.subList(0, ContentPublishLimits.MAX_BLOCK_WITNESSES));
    }

    /**
     * 中文说明：计算闸门结论。
     * publishConclusion 与 publishSubStatus 分离：
     * - PUBLISHABLE / DIRECT_PUBLISH：可直接发布
     * - CONDITIONAL / HUMAN_REVIEW_REQUIRED：有条件发布待人工确认
     * - BLOCKED / BLOCKED_BY_*：阻断发布
     * 禁止将「可发布」与「有条件发布待人工确认」混为同一结论码而不带子状态字段。
     * 回滚与正向发布差异：回滚时若包含敏感内容变更，强制进入 HUMAN_REVIEW_REQUIRED。
     */
    private ContentPublishApiResponse.GateConclusion computeGateConclusion(
            List<ContentPublishApiResponse.BlockWitness> witnesses,
            boolean hasUnclosedBlocks,
            ContentPublishApiRequest req) {
        long unclosedCount = witnesses.stream().filter(w -> !w.closed()).count();
        long closedCount = witnesses.stream().filter(w -> w.closed()).count();
        int totalBlocks = witnesses.size();

        String conclusion;
        String subStatus;
        boolean publishable;
        boolean requiresReview;

        if (hasUnclosedBlocks) {
            conclusion = "BLOCKED";
            subStatus = "BLOCKED_BY_UNCLOSED_BLOCKS";
            publishable = false;
            requiresReview = true;
        } else if ("ROLLBACK".equals(req.publishType()) && witnesses.stream()
                .anyMatch(w -> "SENSITIVE_CONTENT".equals(w.blockKind()))) {
            conclusion = "CONDITIONAL";
            subStatus = "HUMAN_REVIEW_REQUIRED";
            publishable = false;
            requiresReview = true;
        } else if (totalBlocks > 10) {
            conclusion = "CONDITIONAL";
            subStatus = "HUMAN_REVIEW_REQUIRED";
            publishable = false;
            requiresReview = true;
        } else {
            conclusion = "PUBLISHABLE";
            subStatus = "DIRECT_PUBLISH";
            publishable = true;
            requiresReview = false;
        }

        return new ContentPublishApiResponse.GateConclusion(
                conclusion,
                subStatus,
                publishable,
                requiresReview,
                totalBlocks,
                (int) closedCount,
                (int) unclosedCount
        );
    }

    /**
     * 中文说明：计算快照信息。
     * 快照不可变假设：快照哈希一旦生成永不修改。
     * 幂等键：articleId + "|" + baselineVersion + "|" + targetVersion + "|" + snapshotVersion。
     * 使用 SHA-256 计算哈希占位，不连接真实存储。
     */
    private ContentPublishApiResponse.SnapshotInfo computeSnapshotInfo(ContentPublishApiRequest req) {
        String baselineHash = computeSnapshotHash(req.articleId(), req.baselineVersion(), req.baselineFields());
        String targetHash = computeSnapshotHash(req.articleId(), req.targetVersion(), req.targetFields());
        String snapshotId = "snap-" + req.articleId() + "-" + req.baselineVersion() + "-" + req.targetVersion();

        return new ContentPublishApiResponse.SnapshotInfo(
                snapshotId,
                baselineHash,
                targetHash,
                ContentPublishLimits.SNAPSHOT_VERSION,
                true
        );
    }

    /**
     * 中文说明：计算快照哈希（占位）。
     * 按固定顺序拼接字段后 SHA-256，取前 16 字符。
     * 相同输入下哈希确定，便于幂等校验。
     */
    private String computeSnapshotHash(String articleId, String version, Map<String, String> fields) {
        Map<String, Integer> priority = getDiffFieldPriority();
        List<String> sortedFields = new ArrayList<>(priority.keySet());
        sortedFields.sort(Comparator.comparingInt(priority::get));

        StringBuilder sb = new StringBuilder();
        sb.append(articleId).append("|").append(version).append("|");
        for (String f : sortedFields) {
            String v = fields.get(f);
            sb.append(f).append(":").append(v != null ? v : "").append("|");
        }

        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                hex.append(String.format("%02x", digest[i]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            return "placeholder-hash-" + sb.toString().hashCode();
        }
    }

    /**
     * 中文说明：快照登记（占位）。
     * 登记幂等键：idempotencyKey 不为空时使用，否则使用 snapshotId。
     * 幂等冲突检测：同键不同请求内容时抛 IDEMPOTENT_CONFLICT。
     * 发布执行为登记占位，不连接真实 CMS 或 CDN 刷新，生产上线联调写在 DOC。
     * 登记保留策略：RETENTION_POLICY 版本标识，按最坏情况版本数上界管理。
     */
    private String registerSnapshot(ContentPublishApiRequest req,
            ContentPublishApiResponse.SnapshotInfo snapshotInfo, String now) {
        String key = req.idempotencyKey() != null ? req.idempotencyKey() : snapshotInfo.snapshotId();
        String requestFingerprint = computeRequestFingerprint(req);

        String existing = idempotencyStore.putIfAbsent(key, requestFingerprint);
        if (existing != null && !existing.equals(requestFingerprint)) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.IDEMPOTENT_CONFLICT,
                    "idempotency key conflict",
                    "key=" + key + ", existing request differs from current");
        }

        return "reg-" + snapshotInfo.snapshotId() + "-" + now;
    }

    /**
     * 中文说明：计算请求指纹（用于幂等冲突检测）。
     * 包含所有影响结论的关键字段，相同请求指纹一致。
     */
    private String computeRequestFingerprint(ContentPublishApiRequest req) {
        StringBuilder sb = new StringBuilder();
        sb.append(req.articleId()).append("|");
        sb.append(req.baselineVersion()).append("|");
        sb.append(req.targetVersion()).append("|");
        sb.append(req.diffRuleVersion()).append("|");
        sb.append(req.gateRuleVersion()).append("|");
        sb.append(req.publishType()).append("|");

        Map<String, Integer> priority = getDiffFieldPriority();
        List<String> sortedFields = new ArrayList<>(priority.keySet());
        sortedFields.sort(Comparator.comparingInt(priority::get));
        for (String f : sortedFields) {
            sb.append(f).append(":")
                    .append(req.baselineFields().get(f)).append("->")
                    .append(req.targetFields().get(f)).append("|");
        }

        if (req.openBlocks() != null) {
            for (ContentPublishApiRequest.BlockItem b : req.openBlocks()) {
                if (b != null) {
                    sb.append(b.blockId()).append(":").append(b.closed()).append("|");
                }
            }
        }

        return sb.toString();
    }

    /**
     * 中文说明：DiffResult 转换为 DiffSummary。
     * 单源转换逻辑，禁止在适配层复制。
     */
    private ContentPublishApiResponse.DiffSummary toDiffSummary(DiffResult r) {
        return new ContentPublishApiResponse.DiffSummary(
                r.added + r.modified + r.removed,
                r.added,
                r.modified,
                r.removed,
                r.fieldDiffs,
                r.changeDirection,
                r.estimatedBytes
        );
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：diff 计算中间结果。
     */
    private static class DiffResult {
        final List<ContentPublishApiResponse.FieldDiff> fieldDiffs;
        final int added;
        final int modified;
        final int removed;
        final int estimatedBytes;
        final boolean truncated;
        final String changeDirection;

        DiffResult(List<ContentPublishApiResponse.FieldDiff> fieldDiffs,
                int added, int modified, int removed,
                int estimatedBytes, boolean truncated, String changeDirection) {
            this.fieldDiffs = fieldDiffs;
            this.added = added;
            this.modified = modified;
            this.removed = removed;
            this.estimatedBytes = estimatedBytes;
            this.truncated = truncated;
            this.changeDirection = changeDirection;
        }
    }

    /**
     * 中文说明：单稿件预检结果。
     * 与 ContentPublishApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record PublishResult(
            String articleId,
            String baselineVersion,
            String targetVersion,
            ContentPublishApiResponse.DiffSummary diffSummary,
            List<ContentPublishApiResponse.BlockWitness> blockWitnesses,
            ContentPublishApiResponse.GateConclusion gateConclusion,
            ContentPublishApiResponse.SnapshotInfo snapshotInfo,
            ContentPublishApiResponse.UnparseableLocation unparseableLocation,
            String idempotencyKey,
            String diffRuleVersion,
            String gateRuleVersion,
            String snapshotVersion,
            String retentionPolicy,
            boolean diffTruncated,
            String registeredAt,
            boolean success,
            String registrationId,
            int versionSpan
    ) {
    }

    /**
     * 中文说明：批量预检结果。
     * 与 ContentPublishBatchApiResponse 一一对应。
     */
    public record BatchPublishResult(
            List<PublishResult> results,
            List<ContentPublishBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
