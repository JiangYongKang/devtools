package com.devtools.optlock;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 乐观锁核心服务。
 * 线程安全：服务无状态，通过注入的 VersionTable 保证并发安全；
 *   默认使用 InMemoryVersionTable（基于 ConcurrentHashMap + AtomicReference）。
 * 数值与字符串版本比较契约：所有版本比较统一使用 VersionComparer.compareEquals/compare，
 *   避免在适配层手写第二套类型归一化。
 * 最坏情况批量比较次数：N 个实体，每个实体读取 1 次 + CAS 1 次，共 2N 次版本访问。
 */
@Service
public class OptLockService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_KEY_DUPLICATE = "KEY_DUPLICATE";

    private final VersionTable versionTable;
    private final VersionPathConfig pathConfig;
    private final ObjectMapper objectMapper;

    /**
     * 默认构造方法（生产用）。
     * 线程安全：InMemoryVersionTable 线程安全，VersionPathConfig 只读。
     * 固定路径切片：使用默认路径 ["version"]。
     * 最坏情况批量比较次数：同核心服务方法。
     */
    public OptLockService() {
        this(new InMemoryVersionTable(), new VersionPathConfig(), new ObjectMapper());
    }

    /**
     * 带依赖注入的构造方法（测试用）。
     * 线程安全：传入的 VersionTable 需保证线程安全；VersionPathConfig 只读。
     * 固定路径切片：由传入的 VersionPathConfig 决定。
     * 最坏情况批量比较次数：同核心服务方法。
     */
    public OptLockService(VersionTable versionTable, VersionPathConfig pathConfig, ObjectMapper objectMapper) {
        this.versionTable = versionTable;
        this.pathConfig = pathConfig != null ? pathConfig : new VersionPathConfig();
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
    }

    /**
     * 批量执行乐观锁提交。
     * 数值与字符串版本比较契约：
     *   1. 期望版本与当前版本相等才提交成功；
     *   2. Integer(1) 与 Long(1L) 视为相等；
     *   3. String 类型按字典序比较匹配；
     *   4. 缺失版本（当前为 null，期望非 null）视为冲突。
     * 并发下可见性：依赖 VersionTable.compareAndSet 的原子性保证。
     * 最坏情况批量比较次数：N 个实体，各 1 次读取 + 1 次 CAS，共 2N 次。
     *
     * @param request 批量请求
     * @return 批量结果
     */
    public OptLockBatchResult batchSubmit(OptLockBatchRequest request) {
        if (request == null) {
            throw new OptLockException(ERROR_CODE_NULL_INPUT, "request cannot be null");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new OptLockException(ERROR_CODE_NULL_INPUT, "items cannot be null or empty");
        }
        if (request.items().size() > VersionPathConfig.getDefaultMaxBatchSize()) {
            throw new OptLockException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + VersionPathConfig.getDefaultMaxBatchSize());
        }

        validateKeyUniqueness(request.items());

        List<OptLockResult> results = new ArrayList<>(request.items().size());
        
        for (OptLockRequest item : request.items()) {
            results.add(submitSingle(item));
        }
        
        return OptLockBatchResult.aggregate(results);
    }

    /**
     * 提交单个实体。
     * 数值与字符串版本比较契约：
     *   先从 entityPayload（若有）提取版本，再与请求版本对比后统一处理。
     * 并发下可见性：使用 VersionTable.compareAndSet 原子提交。
     * 最坏情况比较次数：1 次读取 + 1 次 CAS。
     *
     * @param request 单个请求
     * @return 结果
     */
    private OptLockResult submitSingle(OptLockRequest request) {
        if (request.entityKey() == null || request.entityKey().isBlank()) {
            return OptLockResult.illegalVersionType(null, null, "entityKey");
        }

        Object expectVersion = request.expectVersion();
        Object newVersion = request.newVersion();

        if (request.entityPayload() != null && !request.entityPayload().isEmpty()) {
            int payloadSize = estimatePayloadSize(request.entityPayload());
            if (payloadSize > VersionPathConfig.getMaxEntityPayloadSize()) {
                return OptLockResult.payloadTooLarge(request.entityKey(), 
                        payloadSize, VersionPathConfig.getMaxEntityPayloadSize());
            }
            
            if (expectVersion == null) {
                Optional<Object> extracted = extractVersionFromPayload(request.entityPayload());
                if (extracted.isPresent()) {
                    expectVersion = extracted.get();
                }
            }
        }

        if (!VersionComparer.isValidType(expectVersion)) {
            return OptLockResult.illegalVersionType(request.entityKey(), expectVersion, "expectVersion");
        }
        
        if (newVersion != null && !VersionComparer.isValidType(newVersion)) {
            return OptLockResult.illegalVersionType(request.entityKey(), newVersion, "newVersion");
        }

        Optional<Object> currentOpt = versionTable.getCurrentVersion(request.entityKey());
        Object currentVersion = currentOpt.orElse(null);

        if (currentOpt.isEmpty() && expectVersion != null) {
            return OptLockResult.missingVersion(request.entityKey(), expectVersion);
        }

        Object actualNewVersion = newVersion != null ? newVersion : computeNextVersion(expectVersion);

        boolean success = versionTable.compareAndSet(
                request.entityKey(),
                expectVersion,
                actualNewVersion
        );

        if (success) {
            return OptLockResult.success(request.entityKey(), currentVersion, 
                    expectVersion, actualNewVersion);
        } else {
            Object actualCurrent = versionTable.getCurrentVersion(request.entityKey()).orElse(null);
            return OptLockResult.conflict(request.entityKey(), actualCurrent, expectVersion);
        }
    }

    /**
     * 从实体载荷中提取版本字段。
     * 与宽表嵌套路径解析失败相关的契约：
     *   路径不存在时返回 Optional.empty()，不抛异常；由调用方决定如何处理。
     * 数值与字符串版本比较契约：不修改版本值，直接返回原始类型。
     * 并发下可见性：纯函数，只读解析，线程安全。
     * 最坏情况访问次数：路径深度 D，最多 D 次 Map 查找。
     *
     * @param payload 实体载荷
     * @return 版本值（可选）
     */
    public Optional<Object> extractVersionFromPayload(Map<String, Object> payload) {
        if (payload == null) {
            return Optional.empty();
        }
        
        List<String> path = pathConfig.getVersionPath();
        Object current = payload;
        
        for (int i = 0; i < path.size(); i++) {
            if (!(current instanceof Map)) {
                return Optional.empty();
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) current;
            String key = path.get(i);
            if (!map.containsKey(key)) {
                return Optional.empty();
            }
            current = map.get(key);
            if (i == path.size() - 1) {
                if (VersionComparer.isValidType(current)) {
                    return Optional.of(current);
                }
                return Optional.empty();
            }
        }
        
        return Optional.empty();
    }

    /**
     * 计算下一个版本。
     * 版本单调递增期望：数值版本 +1，字符串版本追加 "-next"（仅当未提供 newVersion 时使用）。
     * 数值与字符串版本比较契约：保持原始类型。
     *
     * @param current 当前版本
     * @return 下一个版本
     */
    private Object computeNextVersion(Object current) {
        if (current == null) {
            return 1;
        }
        Class<?> clazz = current.getClass();
        if (clazz == Integer.class) {
            return ((Integer) current) + 1;
        }
        if (clazz == Long.class) {
            return ((Long) current) + 1L;
        }
        if (clazz == String.class) {
            return current + "-next";
        }
        return current;
    }

    /**
     * 校验 key 唯一性。
     *
     * @param items 请求项
     */
    private void validateKeyUniqueness(List<OptLockRequest> items) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (OptLockRequest item : items) {
            if (item.entityKey() != null) {
                if (!seen.add(item.entityKey())) {
                    throw new OptLockException(ERROR_CODE_KEY_DUPLICATE,
                            "Duplicate entityKey: " + item.entityKey());
                }
            }
        }
    }

    /**
     * 估算载荷大小。
     *
     * @param payload 载荷
     * @return 估算的字节大小
     */
    private int estimatePayloadSize(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload).length();
        } catch (JsonProcessingException e) {
            return payload.toString().length();
        }
    }

    /**
     * 获取版本表（测试用）。
     */
    public VersionTable getVersionTable() {
        return versionTable;
    }

    /**
     * 获取路径配置（测试用）。
     */
    public VersionPathConfig getPathConfig() {
        return pathConfig;
    }
}
