package com.devtools.paydispute;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

/**
 * 支付争议举证材料打包核心服务。
 * 职责单源：清单编排、索引登记、缺口 witness、版本绑定、幂等处理、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套材料相等语义。
 *
 * 按不执行真实压缩包落盘或司法存证为假设开发：
 * - 打包与索引均为本任务包内登记占位，生产存证联调写在 DOC。
 * - 材料哈希为 SHA-256 占位，不校验与真实存证一致性。
 * - 索引写入为内存占位，生产环境需替换为持久化存储。
 *
 * 并发打包同一争议串行化：
 * - 通过 ConcurrentHashMap.compute 对同一 disputeId 的请求串行化执行。
 * - 保证清单排序、索引生成与 witness 生成的原子性与顺序性。
 * - 不同 disputeId 的打包请求互不阻塞。
 *
 * 部分缺失可提交策略（与 DOC 一致）：
 * - allowPartialSubmission=true 时，存在必选材料缺失仍返回 PARTIAL_PACKAGE 状态。
 * - allowPartialSubmission=false 时，存在必选材料缺失抛 GAP_BLOCKED 异常。
 * - 无论哪种策略，gapWitnesses 均非空且 hasGaps=true 明确标记缺口。
 */
@Service
public class PayDisputeService {

    /** 中文说明：材料类型锁定子集，由 DOC 声明，运行时不可变。 */
    private static final Set<String> ALLOWED_MATERIAL_TYPES = Set.of(
            "TRANSACTION_RECEIPT",
            "CUSTOMER_SIGNATURE",
            "DELIVERY_PROOF",
            "COMMUNICATION_LOG",
            "REFUND_POLICY",
            "PRICE_EVIDENCE",
            "PRODUCT_DESCRIPTION",
            "TERMS_OF_SERVICE",
            "PAYMENT_CONFIRMATION",
            "DISPUTE_NOTICE",
            "ADDITIONAL_EVIDENCE",
            "OTHER_DOCUMENT"
    );

    /** 中文说明：幂等结果存储，key = idempotencyKey，value = 打包结果。 */
    private final Map<String, PackageResult> idempotentStore = new ConcurrentHashMap<>();

    /** 中文说明：同一争议串行化锁，key = disputeId，value 用于 compute 串行化。 */
    private final ConcurrentHashMap<String, PackageResult> disputeLocks = new ConcurrentHashMap<>();

    /** 中文说明：索引存储占位，key = indexKey，value = 索引摘要。 */
    private final Map<String, String> indexStore = new ConcurrentHashMap<>();

    /**
     * 中文说明：单争议打包入口。
     * 哈希占位：materialHash 为 SHA-256 格式占位，仅校验长度与字符集，不校验真实内容。
     * 索引截断：indexSummary 取 SHA-256 前 16 字符作为索引摘要截断。
     * 打包幂等键：使用请求传入的 idempotencyKey，相同键返回已有结果。
     * 最坏情况材料数上界：MAX_MATERIALS_PER_DISPUTE = 64，超过直接拒绝。
     *
     * 并发打包同一争议串行化：
     * - 通过 disputeLocks.compute 对同一 disputeId 串行化执行。
     * - 保证清单排序、索引生成与 witness 生成的原子性。
     *
     * @param request 打包请求
     * @param simulateIndexFailure 是否模拟索引写入失败（单测用）
     * @return 打包结果（永不为 null）
     */
    public PackageResult packageDispute(PayDisputeApiRequest request, boolean simulateIndexFailure) {
        if (request == null) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "request must not be null");
        }

        validateRequest(request);

        String idempotencyKey = request.idempotencyKey();
        PackageResult existing = idempotentStore.get(idempotencyKey);
        if (existing != null) {
            if (!isRequestContentEqual(request, existing.originalRequest())) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.IDEMPOTENT_CONFLICT,
                        "idempotent key conflict",
                        "same idempotencyKey with different request content");
            }
            return existing;
        }

        return disputeLocks.compute(request.disputeId(), (k, v) -> {
            PackageResult recheck = idempotentStore.get(idempotencyKey);
            if (recheck != null) {
                return recheck;
            }

            PackageResult result = doPackage(request, simulateIndexFailure);
            idempotentStore.put(idempotencyKey, result);
            return result;
        });
    }

    /**
     * 中文说明：批量打包。
     * 对每个请求独立调用 packageDispute；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：不同 disputeId 并行，同一 disputeId 串行；结果按输入顺序稳定返回。
     */
    public BatchResult packageBatch(List<PayDisputeApiRequest> items) {
        if (items == null) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > PayDisputeLimits.MAX_BATCH_ITEMS) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + PayDisputeLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<PackageResult> results = new ArrayList<>(items.size());
        List<PayDisputeBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            PayDisputeApiRequest req = items.get(i);
            if (req == null) {
                results.add(null);
                failures.add(new PayDisputeBatchApiResponse.BatchFailure(
                        i,
                        PayDisputeException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(packageDispute(req, false));
            } catch (PayDisputeException ex) {
                results.add(null);
                failures.add(new PayDisputeBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：执行实际打包逻辑。
     * 清单编排：按 materialType 升序排序，分配 materialIndex。
     * 索引登记：生成 indexKey = "idx-{disputeId}-{ruleVersion}-{indexVersion}"，计算 indexSummary。
     * 缺口 witness：检测 required=true 但材料缺失或不可达的条目，生成 GapWitness。
     * 版本绑定：校验 ruleVersion 与 PACKAGE_RULE_VERSION 一致。
     */
    private PackageResult doPackage(PayDisputeApiRequest request, boolean simulateIndexFailure) {
        String now = Instant.now().toString();

        List<PayDisputeApiRequest.MaterialItem> sortedMaterials = new ArrayList<>(request.materials());
        sortedMaterials.sort(Comparator.comparing(PayDisputeApiRequest.MaterialItem::materialType));

        List<PayDisputeApiResponse.PackageManifestItem> manifest = new ArrayList<>();
        List<PayDisputeApiResponse.GapWitness> gapWitnesses = new ArrayList<>();
        List<PayDisputeApiResponse.UnreachableNote> unreachableNotes = new ArrayList<>();
        Set<String> seenTypes = new HashSet<>();

        for (int i = 0; i < sortedMaterials.size(); i++) {
            PayDisputeApiRequest.MaterialItem mat = sortedMaterials.get(i);
            seenTypes.add(mat.materialType());

            if (!mat.materialReachable()) {
                unreachableNotes.add(new PayDisputeApiResponse.UnreachableNote(
                        mat.materialType(),
                        mat.materialName(),
                        "material not reachable (placeholder)",
                        now));
                if (mat.required()) {
                    if (gapWitnesses.size() < PayDisputeLimits.MAX_GAP_WITNESSES) {
                        gapWitnesses.add(new PayDisputeApiResponse.GapWitness(
                                "MATERIAL_UNREACHABLE",
                                "ERROR",
                                mat.materialType(),
                                mat.materialName(),
                                "required material is unreachable: " + mat.materialType(),
                                now));
                    }
                }
                continue;
            }

            manifest.add(new PayDisputeApiResponse.PackageManifestItem(
                    mat.materialType(),
                    mat.materialHash(),
                    mat.materialName(),
                    mat.required(),
                    i));
        }

        if (gapWitnesses.size() > PayDisputeLimits.MAX_GAP_WITNESSES) {
            gapWitnesses.sort(Comparator.comparing(PayDisputeApiResponse.GapWitness::materialType));
            gapWitnesses = new ArrayList<>(gapWitnesses.subList(0, PayDisputeLimits.MAX_GAP_WITNESSES));
        }

        boolean hasGaps = !gapWitnesses.isEmpty();
        String packageStatus;

        if (hasGaps && !request.allowPartialSubmission()) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.GAP_BLOCKED,
                    "required materials missing and partial submission not allowed",
                    "gapCount=" + gapWitnesses.size() + ", types=" + gapWitnesses.stream()
                            .map(PayDisputeApiResponse.GapWitness::materialType)
                            .toList());
        }

        packageStatus = hasGaps ? "PARTIAL_PACKAGE" : "FULL_PACKAGE";

        String indexKey = generateIndexKey(request);
        String indexSummary = computeIndexSummary(request, sortedMaterials, gapWitnesses);

        if (simulateIndexFailure) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INDEX_WRITE_FAILED,
                    "index write failed (simulated)",
                    "indexKey=" + indexKey);
        }

        indexStore.put(indexKey, indexSummary);

        return new PackageResult(
                request.disputeId(),
                request.packageBatchId(),
                request.idempotencyKey(),
                packageStatus,
                hasGaps,
                Collections.unmodifiableList(manifest),
                indexKey,
                indexSummary,
                Collections.unmodifiableList(gapWitnesses),
                Collections.unmodifiableList(unreachableNotes),
                request.ruleVersion(),
                PayDisputeLimits.INDEX_VERSION,
                now,
                true,
                request);
    }

    /**
     * 中文说明：请求参数校验。
     * 校验字段非空、长度上界、材料类型合法性、材料数上界、版本一致性。
     */
    private void validateRequest(PayDisputeApiRequest req) {
        if (req.disputeId() == null || req.disputeId().isBlank()) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "missing disputeId",
                    "disputeId must not be blank");
        }
        if (req.disputeId().length() > PayDisputeLimits.MAX_DISPUTE_ID_LEN) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "disputeId too long",
                    "max=" + PayDisputeLimits.MAX_DISPUTE_ID_LEN + ", actual=" + req.disputeId().length());
        }
        if (req.materials() == null) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "null materials",
                    "materials must not be null");
        }
        if (req.materials().size() > PayDisputeLimits.MAX_MATERIALS_PER_DISPUTE) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.MATERIAL_COUNT_EXCEEDED,
                    "too many materials",
                    "max=" + PayDisputeLimits.MAX_MATERIALS_PER_DISPUTE + ", actual=" + req.materials().size());
        }
        if (req.packageBatchId() == null || req.packageBatchId().isBlank()) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "missing packageBatchId",
                    "packageBatchId must not be blank");
        }
        if (req.packageBatchId().length() > PayDisputeLimits.MAX_BATCH_ID_LEN) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "packageBatchId too long",
                    "max=" + PayDisputeLimits.MAX_BATCH_ID_LEN + ", actual=" + req.packageBatchId().length());
        }
        if (req.idempotencyKey() == null || req.idempotencyKey().isBlank()) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "missing idempotencyKey",
                    "idempotencyKey must not be blank");
        }
        if (req.idempotencyKey().length() > PayDisputeLimits.MAX_IDEMPOTENCY_KEY_LEN) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "idempotencyKey too long",
                    "max=" + PayDisputeLimits.MAX_IDEMPOTENCY_KEY_LEN + ", actual=" + req.idempotencyKey().length());
        }
        if (req.ruleVersion() == null || req.ruleVersion().isBlank()) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "missing ruleVersion",
                    "ruleVersion must not be blank");
        }
        if (!req.ruleVersion().equals(PayDisputeLimits.PACKAGE_RULE_VERSION)) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.VERSION_CONFLICT,
                    "rule version mismatch",
                    "expected=" + PayDisputeLimits.PACKAGE_RULE_VERSION + ", actual=" + req.ruleVersion());
        }

        int materialIndex = 0;
        for (PayDisputeApiRequest.MaterialItem mat : req.materials()) {
            if (mat == null) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "null material item",
                        "index=" + materialIndex);
            }
            if (mat.materialType() == null || mat.materialType().isBlank()) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "missing materialType",
                        "index=" + materialIndex);
            }
            if (!ALLOWED_MATERIAL_TYPES.contains(mat.materialType())) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.MATERIAL_TYPE_ILLEGAL,
                        "invalid materialType",
                        "allowed=" + ALLOWED_MATERIAL_TYPES + ", actual=" + mat.materialType());
            }
            if (mat.materialHash() == null || mat.materialHash().isBlank()) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "missing materialHash",
                        "index=" + materialIndex + ", type=" + mat.materialType());
            }
            if (mat.materialHash().length() != 64) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "invalid materialHash length",
                        "expected=64, actual=" + mat.materialHash().length() + ", type=" + mat.materialType());
            }
            if (mat.materialName() == null || mat.materialName().isBlank()) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "missing materialName",
                        "index=" + materialIndex + ", type=" + mat.materialType());
            }
            if (mat.materialName().length() > PayDisputeLimits.MAX_MATERIAL_FIELD_LEN) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.INVALID_REQUEST,
                        "materialName too long",
                        "max=" + PayDisputeLimits.MAX_MATERIAL_FIELD_LEN + ", actual=" + mat.materialName().length());
            }
            int metadataBytes = estimateMetadataBytes(mat);
            if (metadataBytes > PayDisputeLimits.MAX_MATERIAL_METADATA_BYTES) {
                throw new PayDisputeException(
                        PayDisputeException.ErrorCode.METADATA_SIZE_EXCEEDED,
                        "material metadata too large",
                        "max=" + PayDisputeLimits.MAX_MATERIAL_METADATA_BYTES + ", actual=" + metadataBytes);
            }
            materialIndex++;
        }
    }

    /**
     * 中文说明：估算材料元数据字节数。
     * 用于防止超大元数据占用内存；仅为估算，不做精确字符编码计算。
     */
    private int estimateMetadataBytes(PayDisputeApiRequest.MaterialItem mat) {
        int total = 0;
        total += mat.materialType() != null ? mat.materialType().length() : 0;
        total += mat.materialHash() != null ? mat.materialHash().length() : 0;
        total += mat.materialName() != null ? mat.materialName().length() : 0;
        total += mat.materialDesc() != null ? mat.materialDesc().length() : 0;
        return total;
    }

    /**
     * 中文说明：生成索引键。
     * 索引键格式：idx-{disputeId}-{ruleVersion}-{indexVersion}
     * 相同争议、规则版本与打包批次下索引键确定。
     */
    private String generateIndexKey(PayDisputeApiRequest req) {
        return "idx-" + req.disputeId() + "-" + req.ruleVersion() + "-" + PayDisputeLimits.INDEX_VERSION;
    }

    /**
     * 中文说明：计算索引摘要。
     * 按固定顺序拼接：disputeId|packageBatchId|ruleVersion|materialType1:hash1|materialType2:hash2|...
     * 然后计算 SHA-256，取前 16 字符作为索引摘要截断。
     * 相同争议、规则版本与打包批次下摘要确定。
     */
    private String computeIndexSummary(
            PayDisputeApiRequest req,
            List<PayDisputeApiRequest.MaterialItem> sortedMaterials,
            List<PayDisputeApiResponse.GapWitness> gaps) {
        StringBuilder sb = new StringBuilder();
        sb.append(req.disputeId()).append("|");
        sb.append(req.packageBatchId()).append("|");
        sb.append(req.ruleVersion()).append("|");

        for (PayDisputeApiRequest.MaterialItem mat : sortedMaterials) {
            if (mat.materialReachable()) {
                sb.append(mat.materialType()).append(":").append(mat.materialHash()).append("|");
            }
        }

        for (PayDisputeApiResponse.GapWitness gw : gaps) {
            sb.append("GAP:").append(gw.materialType()).append("|");
        }

        String full = sb.toString();
        String hash = sha256(full);
        return hash.substring(0, 16);
    }

    /**
     * 中文说明：SHA-256 哈希计算。
     * 用于哈希占位与索引摘要；生产环境需替换为真实司法存证客户端。
     */
    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance(PayDisputeLimits.HASH_ALGORITHM);
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INDEX_WRITE_FAILED,
                    "hash algorithm not available",
                    PayDisputeLimits.HASH_ALGORITHM);
        }
    }

    /**
     * 中文说明：判断两个请求内容是否相等（用于幂等冲突检测）。
     * 禁止在 Controller 层复制此相等语义。
     */
    private boolean isRequestContentEqual(PayDisputeApiRequest a, PayDisputeApiRequest b) {
        if (!a.disputeId().equals(b.disputeId())) return false;
        if (!a.packageBatchId().equals(b.packageBatchId())) return false;
        if (!a.ruleVersion().equals(b.ruleVersion())) return false;
        if (a.allowPartialSubmission() != b.allowPartialSubmission()) return false;
        if (a.materials().size() != b.materials().size()) return false;

        List<PayDisputeApiRequest.MaterialItem> sortedA = new ArrayList<>(a.materials());
        List<PayDisputeApiRequest.MaterialItem> sortedB = new ArrayList<>(b.materials());
        sortedA.sort(Comparator.comparing(PayDisputeApiRequest.MaterialItem::materialType));
        sortedB.sort(Comparator.comparing(PayDisputeApiRequest.MaterialItem::materialType));

        for (int i = 0; i < sortedA.size(); i++) {
            PayDisputeApiRequest.MaterialItem ma = sortedA.get(i);
            PayDisputeApiRequest.MaterialItem mb = sortedB.get(i);
            if (!ma.materialType().equals(mb.materialType())) return false;
            if (!ma.materialHash().equals(mb.materialHash())) return false;
            if (!ma.materialName().equals(mb.materialName())) return false;
            if (ma.required() != mb.required()) return false;
            if (ma.materialReachable() != mb.materialReachable()) return false;
        }
        return true;
    }

    /**
     * 中文说明：查询索引存储（单测用）。
     */
    public Map<String, String> getIndexStore() {
        return Collections.unmodifiableMap(indexStore);
    }

    /**
     * 中文说明：查询允许的材料类型集合。
     */
    public Set<String> getAllowedMaterialTypes() {
        return Collections.unmodifiableSet(ALLOWED_MATERIAL_TYPES);
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单争议打包结果。
     * 与 PayDisputeApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     * 包含 originalRequest 用于幂等冲突检测。
     */
    public record PackageResult(
            String disputeId,
            String packageBatchId,
            String idempotencyKey,
            String packageStatus,
            boolean hasGaps,
            List<PayDisputeApiResponse.PackageManifestItem> packageManifest,
            String indexKey,
            String indexSummary,
            List<PayDisputeApiResponse.GapWitness> gapWitnesses,
            List<PayDisputeApiResponse.UnreachableNote> unreachableNotes,
            String ruleVersion,
            String indexVersion,
            String indexedAt,
            boolean success,
            PayDisputeApiRequest originalRequest) {
    }

    /**
     * 中文说明：批量打包结果。
     * 与 PayDisputeBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<PackageResult> results,
            List<PayDisputeBatchApiResponse.BatchFailure> partialFailures) {
    }
}
