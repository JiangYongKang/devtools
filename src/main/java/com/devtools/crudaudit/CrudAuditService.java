package com.devtools.crudaudit;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 字段覆盖顺序：按实体类型（创建/更新/软删）决定填充哪些字段，再按策略决定是否覆盖。
 * 浅拷贝与深路径写入：创建新的 LinkedHashMap 作为结果，递归深拷贝修改后的值。
 * 时钟单调与最坏情况：单次请求获取一次时间戳，遍历节点数不超过 MAX_TOTAL_NODES。
 * 线程安全：Service 为无状态，每次请求使用独立的 IdentityHashMap 检测循环。
 * 只读策略快照：请求参数在入口处快照，调用过程中不受外部修改影响。
 */
public class CrudAuditService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_IDENTITY_MISSING = "IDENTITY_MISSING";
    private static final String ERROR_CODE_STRATEGY_INVALID = "STRATEGY_INVALID";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_DEPTH_EXCEEDED = "DEPTH_EXCEEDED";
    private static final String ERROR_CODE_MAP_KEYS_EXCEEDED = "MAP_KEYS_EXCEEDED";
    private static final String ERROR_CODE_TOTAL_NODES_EXCEEDED = "TOTAL_NODES_EXCEEDED";
    private static final String ERROR_CODE_CYCLE_DETECTED = "CYCLE_DETECTED";
    private static final String ERROR_CODE_OP_TYPE_INVALID = "OP_TYPE_INVALID";

    private static final String OP_TYPE_CREATE = "CREATE";
    private static final String OP_TYPE_UPDATE = "UPDATE";
    private static final String OP_TYPE_DELETE = "DELETE";

    private final ClockSource clockSource;
    private final IdentityResolver identityResolver;

    /**
     * 字段覆盖顺序：默认构造函数使用系统时钟和匿名身份解析器。
     * 浅拷贝与深路径写入：无参数拷贝。
     * 时钟单调与最坏情况：O(1) 构造。
     * 线程安全：构造函数线程安全。
     */
    public CrudAuditService() {
        this(new ClockSource.SystemClockSource(), new IdentityResolver.FixedIdentityResolver());
    }

    /**
     * 字段覆盖顺序：使用注入的时钟源和身份解析器。
     * 浅拷贝与深路径写入：参数引用存储，外部对象可能被修改但本类不主动修改。
     * 时钟单调与最坏情况：O(1) 构造。
     * 线程安全：构造时初始化，后续读取只读字段。
     */
    public CrudAuditService(ClockSource clockSource, IdentityResolver identityResolver) {
        this.clockSource = clockSource != null ? clockSource : new ClockSource.SystemClockSource();
        this.identityResolver = identityResolver != null ? identityResolver : new IdentityResolver.FixedIdentityResolver();
    }

    /**
     * 字段覆盖顺序：批量填充审计字段，先校验批量大小，再逐个处理。
     * 浅拷贝与深路径写入：每个实体创建新的结果 Map，原实体不被修改。
     * 时钟单调与最坏情况：获取一次时间戳用于整批，总节点数不超过 batchSize * MAX_TOTAL_NODES。
     * 线程安全：每次调用使用独立的循环检测集合，无共享状态。
     * 只读策略快照：策略和操作类型在入口解析后固定。
     */
    public List<Map<String, Object>> fillBatch(List<Map<String, Object>> entities, String opType, String strategy) {
        if (entities == null) {
            throw new CrudAuditException(ERROR_CODE_NULL_INPUT, "entities cannot be null");
        }
        if (opType == null || opType.isBlank()) {
            throw new CrudAuditException(ERROR_CODE_OP_TYPE_INVALID, "opType is required");
        }
        if (!OP_TYPE_CREATE.equals(opType) && !OP_TYPE_UPDATE.equals(opType) && !OP_TYPE_DELETE.equals(opType)) {
            throw new CrudAuditException(ERROR_CODE_OP_TYPE_INVALID, "Invalid opType: " + opType);
        }

        FillStrategy fillStrategy = strategy != null ? FillStrategy.fromName(strategy) : FillStrategy.FILL_NULL;
        if (fillStrategy == null) {
            throw new CrudAuditException(ERROR_CODE_STRATEGY_INVALID, "Invalid strategy: " + strategy, null, strategy);
        }

        if ((long) entities.size() > AuditConfig.MAX_BATCH_SIZE) {
            throw new CrudAuditException(
                    ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds limit: " + entities.size() + " > " + AuditConfig.MAX_BATCH_SIZE,
                    (long) entities.size(),
                    AuditConfig.MAX_BATCH_SIZE
            );
        }

        String identity = resolveIdentity();
        Instant timestamp = clockSource.now();
        String zoneId = clockSource.zone().getId();
        ZoneOffset offset = clockSource.zone().getRules().getOffset(timestamp);
        String opMode = buildOpMode(opType, fillStrategy);

        List<Map<String, Object>> results = new ArrayList<>(entities.size());
        for (Map<String, Object> entity : entities) {
            if (entity == null) {
                results.add(null);
                continue;
            }
            Map<String, Object> result = processEntity(entity, opType, fillStrategy, identity, timestamp, zoneId, offset, opMode);
            results.add(result);
        }
        return results;
    }

    /**
     * 字段覆盖顺序：填充单个实体审计字段。
     * 浅拷贝与深路径写入：创建新的 LinkedHashMap，递归深度拷贝并填充。
     * 时钟单调与最坏情况：遍历节点数不超过 MAX_TOTAL_NODES。
     * 线程安全：使用 IdentityHashMap 检测循环引用，单次调用内独立。
     * 只读策略快照：所有参数在调用时已固定。
     */
    private Map<String, Object> processEntity(
            Map<String, Object> entity,
            String opType,
            FillStrategy strategy,
            String identity,
            Instant timestamp,
            String zoneId,
            ZoneOffset offset,
            String opMode
    ) {
        TraversalState state = new TraversalState();
        IdentityHashMap<Object, Boolean> visited = new IdentityHashMap<>();

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) traverseAndFill(
                entity,
                opType,
                strategy,
                identity,
                timestamp,
                zoneId,
                offset,
                opMode,
                visited,
                state,
                0,
                true
        );
        return result;
    }

    /**
     * 字段覆盖顺序：递归遍历并填充审计字段，深度优先。
     * 浅拷贝与深路径写入：非审计字段浅拷贝引用，审计字段写入新值。
     * 时钟单调与最坏情况：节点数受 MAX_TOTAL_NODES 限制，深度受 MAX_NESTED_DEPTH 限制。
     * 线程安全：单次调用内使用独立的 visited 和 state。
     * 只读策略快照：策略和身份在调用链中不变。
     */
    private Object traverseAndFill(
            Object node,
            String opType,
            FillStrategy strategy,
            String identity,
            Instant timestamp,
            String zoneId,
            ZoneOffset offset,
            String opMode,
            IdentityHashMap<Object, Boolean> visited,
            TraversalState state,
            int currentDepth,
            boolean isRoot
    ) {
        state.nodeCount++;
        if (state.nodeCount > AuditConfig.MAX_TOTAL_NODES) {
            throw new CrudAuditException(
                    ERROR_CODE_TOTAL_NODES_EXCEEDED,
                    "Total nodes exceed limit: " + state.nodeCount + " > " + AuditConfig.MAX_TOTAL_NODES,
                    (long) state.nodeCount,
                    (long) AuditConfig.MAX_TOTAL_NODES
            );
        }

        if (currentDepth > AuditConfig.MAX_NESTED_DEPTH) {
            throw new CrudAuditException(
                    ERROR_CODE_DEPTH_EXCEEDED,
                    "Nested depth exceeds limit: " + currentDepth + " > " + AuditConfig.MAX_NESTED_DEPTH,
                    currentDepth,
                    AuditConfig.MAX_NESTED_DEPTH
            );
        }

        if (node == null) {
            return null;
        }

        if (visited.containsKey(node)) {
            throw new CrudAuditException(
                    ERROR_CODE_CYCLE_DETECTED,
                    "Cyclic reference detected at depth: " + currentDepth
            );
        }

        if (node instanceof Map) {
            visited.put(node, true);
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) node;

            if (map.size() > AuditConfig.MAX_MAP_KEYS) {
                throw new CrudAuditException(
                        ERROR_CODE_MAP_KEYS_EXCEEDED,
                        "Map keys exceed limit: " + map.size() + " > " + AuditConfig.MAX_MAP_KEYS,
                        (long) map.size(),
                        (long) AuditConfig.MAX_MAP_KEYS
                );
            }

            Map<String, Object> result = new LinkedHashMap<>();
            Set<String> keys = map.keySet();
            for (String key : keys) {
                Object value = map.get(key);
                result.put(key, value);
            }

            if (isRoot) {
                fillAuditFields(result, opType, strategy, identity, timestamp, zoneId, opMode);
            }

            Map<String, Object> nestedResult = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : result.entrySet()) {
                String key = entry.getKey();
                Object value = entry.getValue();
                if (isAuditField(key)) {
                    nestedResult.put(key, value);
                } else {
                    nestedResult.put(key, traverseAndFill(
                            value, opType, strategy, identity, timestamp, zoneId, offset, opMode,
                            visited, state, currentDepth + 1, false
                    ));
                }
            }
            visited.remove(node);
            return nestedResult;
        }

        if (node instanceof Collection) {
            visited.put(node, true);
            @SuppressWarnings("unchecked")
            Collection<?> collection = (Collection<?>) node;
            List<Object> result = new ArrayList<>(collection.size());
            for (Object item : collection) {
                result.add(traverseAndFill(
                        item, opType, strategy, identity, timestamp, zoneId, offset, opMode,
                        visited, state, currentDepth + 1, false
                ));
            }
            visited.remove(node);
            return result;
        }

        return node;
    }

    /**
     * 字段覆盖顺序：在根实体上填充审计字段，按 opType 决定填充哪些字段。
     * 浅拷贝与深路径写入：字符串和 Instant 为不可变对象，无拷贝问题。
     * 时钟单调与最坏情况：O(1) 检查和赋值。
     * 线程安全：操作局部 Map，无共享状态。
     * 只读策略快照：策略在调用时固定。
     */
    private void fillAuditFields(
            Map<String, Object> result,
            String opType,
            FillStrategy strategy,
            String identity,
            Instant timestamp,
            String zoneId,
            String opMode
    ) {
        long epochMillis = timestamp.toEpochMilli();
        String tzOffsetStr = zoneId;
        String authSource = identityResolver.getAuthSource();

        if (OP_TYPE_CREATE.equals(opType)) {
            putIfStrategyAllows(result, AuditFieldConfig.CREATED_BY.fieldName(), identity, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.CREATED_AT.fieldName(), epochMillis, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_BY.fieldName(), identity, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_AT.fieldName(), epochMillis, strategy);
        } else if (OP_TYPE_UPDATE.equals(opType)) {
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_BY.fieldName(), identity, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_AT.fieldName(), epochMillis, strategy);
        } else if (OP_TYPE_DELETE.equals(opType)) {
            result.put(AuditFieldConfig.DELETED.fieldName(), true);
            putIfStrategyAllows(result, AuditFieldConfig.DELETED_BY.fieldName(), identity, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.DELETED_AT.fieldName(), epochMillis, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_BY.fieldName(), identity, strategy);
            putIfStrategyAllows(result, AuditFieldConfig.UPDATED_AT.fieldName(), epochMillis, strategy);
        }

        result.put(AuditFieldConfig.OP_MODE.fieldName(), opMode);
        result.put(AuditFieldConfig.TZ_OFFSET.fieldName(), tzOffsetStr);
        result.put(AuditFieldConfig.AUTH_SOURCE.fieldName(), authSource);
        result.put(AuditFieldConfig.FILL_VERSION.fieldName(), AuditConfig.VERSION);
    }

    /**
     * 字段覆盖顺序：根据策略决定是否设置字段值。
     * 浅拷贝与深路径写入：值为不可变对象（String/Long）。
     * 时钟单调与最坏情况：O(1) 判断和 put。
     * 线程安全：操作局部 Map。
     */
    private void putIfStrategyAllows(Map<String, Object> map, String key, Object value, FillStrategy strategy) {
        if (strategy == FillStrategy.FORCE_OVERWRITE) {
            map.put(key, value);
        } else {
            if (!map.containsKey(key) || isNullish(map.get(key))) {
                map.put(key, value);
            }
        }
    }

    /**
     * 字段覆盖顺序：判断值是否为 null 或空串。
     * 浅拷贝与深路径写入：无写入操作。
     * 时钟单调与最坏情况：O(1) 判断。
     * 线程安全：纯函数。
     */
    private boolean isNullish(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String) {
            return ((String) value).isEmpty();
        }
        return false;
    }

    /**
     * 字段覆盖顺序：检查是否为审计字段（元数据字段不递归遍历）。
     * 浅拷贝与深路径写入：无写入。
     * 时钟单调与最坏情况：遍历枚举值 O(n)，n=12，近似 O(1)。
     * 线程安全：纯函数。
     */
    private boolean isAuditField(String key) {
        for (AuditFieldConfig field : AuditFieldConfig.values()) {
            if (field.fieldName().equals(key)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 字段覆盖顺序：构建操作模式字符串，包含 opType 和 strategy。
     * 浅拷贝与深路径写入：字符串拼接，返回新字符串。
     * 时钟单调与最坏情况：O(1) 拼接。
     * 线程安全：纯函数。
     */
    private String buildOpMode(String opType, FillStrategy strategy) {
        return opType + ":" + strategy.strategyName();
    }

    /**
     * 字段覆盖顺序：解析当前身份，未认证时抛出异常。
     * 浅拷贝与深路径写入：返回字符串不可变。
     * 时钟单调与最坏情况：O(1) 解析。
     * 线程安全：依赖 IdentityResolver 实现的线程安全。
     */
    private String resolveIdentity() {
        if (!identityResolver.isAuthenticated()) {
            throw new CrudAuditException(
                    ERROR_CODE_IDENTITY_MISSING,
                    "No authenticated identity available; authSource=" + identityResolver.getAuthSource()
            );
        }
        String identity = identityResolver.getCurrentIdentity();
        if (identity == null || identity.isBlank()) {
            throw new CrudAuditException(
                    ERROR_CODE_IDENTITY_MISSING,
                    "Authenticated identity is blank; authSource=" + identityResolver.getAuthSource()
            );
        }
        return identity;
    }

    public ClockSource getClockSource() {
        return clockSource;
    }

    public IdentityResolver getIdentityResolver() {
        return identityResolver;
    }

    /**
     * 字段覆盖顺序：遍历状态跟踪。
     * 浅拷贝与深路径写入：仅存储基本类型计数。
     * 时钟单调与最坏情况：O(1) 递增。
     * 线程安全：单次调用内独立实例，非线程安全但不共享。
     */
    private static class TraversalState {
        int nodeCount = 0;
    }
}
