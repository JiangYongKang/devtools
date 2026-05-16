package com.devtools.nestedpath;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class NestedPathService {

    public static final int MAX_BATCH_SIZE = 100;

    private final PathParser pathParser;
    private final Set<String> sensitivePrefixes;

    /**
     * 字段覆盖顺序：使用默认敏感前缀配置。
     * 拷贝深度：无对象拷贝，敏感前缀集为固定集合。
     * 共享引用风险：sensitivePrefixes 为不可变 Set，无写入风险。
     * 最坏情况时间上界：O(1) 初始化。
     */
    public NestedPathService() {
        this(Collections.emptySet());
    }

    /**
     * 字段覆盖顺序：调用方提供的敏感前缀优先。
     * 拷贝深度：敏感前缀集拷贝为不可变快照。
     * 共享引用风险：传入集合被复制，不受后续外部修改影响。
     * 最坏情况时间上界：O(k) 复制前缀，k=前缀数量。
     * 敏感前缀表版本：此构造函数为 v1，只支持完整路径段前缀匹配，不含通配符。
     */
    public NestedPathService(Set<String> sensitivePrefixes) {
        this.pathParser = new PathParser();
        Set<String> prefixes = new HashSet<>();
        prefixes.add("user.");
        prefixes.add("profile.");
        prefixes.add("auth.");
        prefixes.add("card.");
        prefixes.add("address.");
        if (sensitivePrefixes != null) {
            prefixes.addAll(sensitivePrefixes);
        }
        this.sensitivePrefixes = Collections.unmodifiableSet(prefixes);
    }

    /**
     * 字段覆盖顺序：按路径段顺序遍历，使用 equals 做精确值比较。
     * 拷贝深度：IMMUTABLE_VIEW 模式零拷贝直接返回引用；MUTABLE_COPY 模式不修改原始对象。
     * 共享引用风险：VIEW 模式返回的对象与原始对象共享引用，外部修改可能影响返回值。
     * 最坏情况路径解析时间上界：O(n) 解析 + O(d) 遍历，n=路径字符数，d=路径深度（<=32）。
     * 路径语法版本：与 PathParser.VERSION=1.0.0 对齐。
     * 类型强制规则：不做隐式类型转换，类型不匹配抛 TYPE_MISMATCH。
     * 数组越界语义：越界抛 ARRAY_INDEX_OUT_OF_BOUNDS，不允许追加。
     */
    public Object read(Object root, String path, AccessMode mode, Object defaultValue) {
        if (root == null) {
            throw new NestedPathException(
                    NestedPathErrorCodes.NULL_ROOT,
                    "Root object is null",
                    path
            );
        }
        validateSensitivePath(path);
        List<PathSegment> segments = pathParser.parse(path);

        Object current = root;
        for (int i = 0; i < segments.size(); i++) {
            PathSegment seg = segments.get(i);
            String partialPath = pathParser.reconstruct(segments.subList(0, i + 1));

            if (seg instanceof PathSegment.Key keySeg) {
                if (!(current instanceof Map)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected Map at " + partialPath,
                            partialPath,
                            "Map",
                            current == null ? "null" : current.getClass().getSimpleName()
                    );
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) current;
                if (!map.containsKey(keySeg.name())) {
                    if (defaultValue != null) {
                        return defaultValue;
                    }
                    throw new NestedPathException(
                            NestedPathErrorCodes.PATH_MISSING,
                            "Key not found: " + keySeg.name() + " at " + partialPath,
                            partialPath
                    );
                }
                current = map.get(keySeg.name());
            } else if (seg instanceof PathSegment.Index indexSeg) {
                if (!(current instanceof List)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected List at " + partialPath,
                            partialPath,
                            "List",
                            current == null ? "null" : current.getClass().getSimpleName()
                    );
                }
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) current;
                int idx = indexSeg.value();
                if (idx < 0 || idx >= list.size()) {
                    if (defaultValue != null) {
                        return defaultValue;
                    }
                    throw new NestedPathException(
                            NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS,
                            "Index " + idx + " out of bounds for list of size " + list.size() + " at " + partialPath,
                            partialPath,
                            list.size(),
                            idx
                    );
                }
                current = list.get(idx);
            }
        }

        if (mode == AccessMode.IMMUTABLE_VIEW) {
            return current;
        } else {
            return deepClone(current);
        }
    }

    /**
     * 字段覆盖顺序：只有当目标路径当前值 equals expectedValue 时才执行写入。
     * 拷贝深度：写入路径上的每个 Map/List 都会被复制，未修改的子树共享引用。
     * 共享引用风险：未被修改的子树与原始对象共享引用，修改这些子树会影响原始对象。
     * 最坏情况路径解析时间上界：O(n) 解析 + O(d) 遍历 + O(d) 复制，n=路径字符数，d<=32。
     * compare-and-set 语义：仅单操作 compare-and-set，不提供原子性保证，竞争条件下须由调用方同步或重试。
     * 禁止根 null 静默成功：根为 null 时抛 NULL_ROOT 错误码。
     */
    public Object casWrite(Object root, String path, Object expectedValue, Object newValue) {
        if (root == null) {
            throw new NestedPathException(
                    NestedPathErrorCodes.NULL_ROOT,
                    "Root object is null; cannot perform CAS write on null root",
                    path
            );
        }
        validateSensitivePath(path);
        List<PathSegment> segments = pathParser.parse(path);

        Object current = root;
        for (PathSegment seg : segments) {
            if (seg instanceof PathSegment.Key keySeg) {
                if (!(current instanceof Map)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected Map while traversing to target",
                            path
                    );
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) current;
                if (!map.containsKey(keySeg.name())) {
                    current = null;
                    break;
                }
                current = map.get(keySeg.name());
            } else if (seg instanceof PathSegment.Index indexSeg) {
                if (!(current instanceof List)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected List while traversing to target",
                            path
                    );
                }
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) current;
                int idx = indexSeg.value();
                if (idx < 0 || idx >= list.size()) {
                    current = null;
                    break;
                }
                current = list.get(idx);
            }
        }

        if (!Objects.equals(current, expectedValue)) {
            throw new NestedPathException(
                    NestedPathErrorCodes.CAS_EXPECTATION_MISMATCH,
                    "CAS expectation mismatch at " + path,
                    path,
                    expectedValue,
                    current
            );
        }

        return writeInternal(root, segments, newValue);
    }

    /**
     * 字段覆盖顺序：无条件写入，覆盖现有值。
     * 拷贝深度：同 casWrite，路径上的每个 Map/List 都会被复制。
     * 共享引用风险：同 casWrite，未修改的子树共享引用。
     * 最坏情况路径解析时间上界：同 casWrite，O(n) + O(d) + O(d)。
     */
    public Object write(Object root, String path, Object newValue) {
        if (root == null) {
            throw new NestedPathException(
                    NestedPathErrorCodes.NULL_ROOT,
                    "Root object is null; cannot perform write on null root",
                    path
            );
        }
        validateSensitivePath(path);
        List<PathSegment> segments = pathParser.parse(path);
        return writeInternal(root, segments, newValue);
    }

    private Object writeInternal(Object root, List<PathSegment> segments, Object newValue) {
        Object result = copyRootIfNeeded(root);
        Object current = result;

        for (int i = 0; i < segments.size() - 1; i++) {
            PathSegment seg = segments.get(i);
            if (seg instanceof PathSegment.Key keySeg) {
                if (!(current instanceof Map)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected Map at segment " + i,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) current;
                Object child = map.get(keySeg.name());
                if (child == null) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.PATH_MISSING,
                            "Intermediate path missing: " + keySeg.name(),
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                Object childCopy = copyIfNeeded(child);
                map.put(keySeg.name(), childCopy);
                current = childCopy;
            } else if (seg instanceof PathSegment.Index indexSeg) {
                if (!(current instanceof List)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected List at segment " + i,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) current;
                int idx = indexSeg.value();
                if (idx < 0 || idx >= list.size()) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS,
                            "Intermediate index out of bounds: " + idx,
                            pathParser.reconstruct(segments.subList(0, i + 1)),
                            list.size(),
                            idx
                    );
                }
                Object child = list.get(idx);
                if (child == null) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.PATH_MISSING,
                            "Intermediate path missing at index " + idx,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                Object childCopy = copyIfNeeded(child);
                list.set(idx, childCopy);
                current = childCopy;
            }
        }

        PathSegment lastSeg = segments.get(segments.size() - 1);
        if (lastSeg instanceof PathSegment.Key keySeg) {
            if (!(current instanceof Map)) {
                throw new NestedPathException(
                        NestedPathErrorCodes.TYPE_MISMATCH,
                        "Expected Map at final segment",
                        pathParser.reconstruct(segments)
                );
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) current;
            map.put(keySeg.name(), newValue);
        } else if (lastSeg instanceof PathSegment.Index indexSeg) {
            if (!(current instanceof List)) {
                throw new NestedPathException(
                        NestedPathErrorCodes.TYPE_MISMATCH,
                        "Expected List at final segment",
                        pathParser.reconstruct(segments)
                );
            }
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) current;
            int idx = indexSeg.value();
            if (idx < 0 || idx >= list.size()) {
                throw new NestedPathException(
                        NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS,
                        "Final index out of bounds: " + idx,
                        pathParser.reconstruct(segments),
                        list.size(),
                        idx
                );
            }
            list.set(idx, newValue);
        }

        return result;
    }

    /**
     * 字段覆盖顺序：删除路径上的键或列表元素，不影响其他路径。
     * 拷贝深度：删除路径上的每个 Map/List 都会被复制。
     * 共享引用风险：未修改的子树共享引用。
     * 最坏情况路径解析时间上界：O(n) + O(d) + O(d)。
     */
    public Object delete(Object root, String path) {
        if (root == null) {
            throw new NestedPathException(
                    NestedPathErrorCodes.NULL_ROOT,
                    "Root object is null; cannot perform delete on null root",
                    path
            );
        }
        validateSensitivePath(path);
        List<PathSegment> segments = pathParser.parse(path);

        Object result = copyRootIfNeeded(root);
        Object current = result;

        for (int i = 0; i < segments.size() - 1; i++) {
            PathSegment seg = segments.get(i);
            if (seg instanceof PathSegment.Key keySeg) {
                if (!(current instanceof Map)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected Map at segment " + i,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) current;
                Object child = map.get(keySeg.name());
                if (child == null) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.PATH_MISSING,
                            "Intermediate path missing: " + keySeg.name(),
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                Object childCopy = copyIfNeeded(child);
                map.put(keySeg.name(), childCopy);
                current = childCopy;
            } else if (seg instanceof PathSegment.Index indexSeg) {
                if (!(current instanceof List)) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.TYPE_MISMATCH,
                            "Expected List at segment " + i,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                @SuppressWarnings("unchecked")
                List<Object> list = (List<Object>) current;
                int idx = indexSeg.value();
                if (idx < 0 || idx >= list.size()) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS,
                            "Intermediate index out of bounds: " + idx,
                            pathParser.reconstruct(segments.subList(0, i + 1)),
                            list.size(),
                            idx
                    );
                }
                Object child = list.get(idx);
                if (child == null) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.PATH_MISSING,
                            "Intermediate path missing at index " + idx,
                            pathParser.reconstruct(segments.subList(0, i + 1))
                    );
                }
                Object childCopy = copyIfNeeded(child);
                list.set(idx, childCopy);
                current = childCopy;
            }
        }

        PathSegment lastSeg = segments.get(segments.size() - 1);
        if (lastSeg instanceof PathSegment.Key keySeg) {
            if (!(current instanceof Map)) {
                throw new NestedPathException(
                        NestedPathErrorCodes.TYPE_MISMATCH,
                        "Expected Map at final segment for delete",
                        pathParser.reconstruct(segments)
                );
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) current;
            if (!map.containsKey(keySeg.name())) {
                throw new NestedPathException(
                        NestedPathErrorCodes.PATH_MISSING,
                        "Key not found for delete: " + keySeg.name(),
                        pathParser.reconstruct(segments)
                );
            }
            map.remove(keySeg.name());
        } else if (lastSeg instanceof PathSegment.Index indexSeg) {
            if (!(current instanceof List)) {
                throw new NestedPathException(
                        NestedPathErrorCodes.TYPE_MISMATCH,
                        "Expected List at final segment for delete",
                        pathParser.reconstruct(segments)
                );
            }
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) current;
            int idx = indexSeg.value();
            if (idx < 0 || idx >= list.size()) {
                throw new NestedPathException(
                        NestedPathErrorCodes.ARRAY_INDEX_OUT_OF_BOUNDS,
                        "Index out of bounds for delete: " + idx,
                        pathParser.reconstruct(segments),
                        list.size(),
                        idx
                );
            }
            list.remove(idx);
        }

        return result;
    }

    /**
     * 字段覆盖顺序：按列表顺序执行，failFast 为 true 时遇错即停。
     * 拷贝深度：每个操作基于原始输入，操作间独立。
     * 共享引用风险：批量操作结果独立，互不影响。
     * 最坏情况时间上界：O(b * (n + d))，b=批量大小（<=100）。
     * 批量操作条数上界：MAX_BATCH_SIZE=100。
     */
    public List<BatchOperationResult> batchExecute(
            Object root,
            List<BatchOperation> operations,
            boolean failFast
    ) {
        if (operations == null || operations.isEmpty()) {
            return Collections.emptyList();
        }
        if (operations.size() > MAX_BATCH_SIZE) {
            throw new NestedPathException(
                    NestedPathErrorCodes.BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds limit: " + operations.size() + " > " + MAX_BATCH_SIZE
            );
        }

        List<BatchOperationResult> results = new ArrayList<>();
        for (int i = 0; i < operations.size(); i++) {
            BatchOperation op = operations.get(i);
            try {
                Object result;
                switch (op.type()) {
                    case READ -> {
                        result = read(root, op.path(), AccessMode.MUTABLE_COPY, op.defaultValue());
                        results.add(BatchOperationResult.success(i, op.path(), result));
                    }
                    case WRITE -> {
                        result = write(root, op.path(), op.newValue());
                        results.add(BatchOperationResult.success(i, op.path(), result));
                    }
                    case CAS_WRITE -> {
                        result = casWrite(root, op.path(), op.expectedValue(), op.newValue());
                        results.add(BatchOperationResult.success(i, op.path(), result));
                    }
                    case DELETE -> {
                        result = delete(root, op.path());
                        results.add(BatchOperationResult.success(i, op.path(), result));
                    }
                    default -> throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_OPERATION,
                            "Unknown operation type: " + op.type()
                    );
                }
            } catch (NestedPathException e) {
                results.add(BatchOperationResult.failure(i, op.path(), e.getErrorCode(), e.getMessage()));
                if (failFast) {
                    break;
                }
            }
        }
        return results;
    }

    private void validateSensitivePath(String path) {
        for (String prefix : sensitivePrefixes) {
            if (path.startsWith(prefix)) {
                throw new NestedPathException(
                        NestedPathErrorCodes.SENSITIVE_PATH_DENIED,
                        "Access denied for sensitive path prefix: " + prefix,
                        path
                );
            }
        }
    }

    private Object copyRootIfNeeded(Object root) {
        return copyIfNeeded(root);
    }

    private Object copyIfNeeded(Object obj) {
        if (obj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) obj;
            return new LinkedHashMap<>(map);
        } else if (obj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) obj;
            return new ArrayList<>(list);
        } else {
            return obj;
        }
    }

    private Object deepClone(Object obj) {
        if (obj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) obj;
            Map<String, Object> clone = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : map.entrySet()) {
                clone.put(entry.getKey(), deepClone(entry.getValue()));
            }
            return clone;
        } else if (obj instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) obj;
            List<Object> clone = new ArrayList<>(list.size());
            for (Object item : list) {
                clone.add(deepClone(item));
            }
            return clone;
        } else {
            return obj;
        }
    }

    public enum OperationType {
        READ,
        WRITE,
        CAS_WRITE,
        DELETE
    }

    public record BatchOperation(
            OperationType type,
            String path,
            Object expectedValue,
            Object newValue,
            Object defaultValue
    ) {
        public static BatchOperation read(String path, Object defaultValue) {
            return new BatchOperation(OperationType.READ, path, null, null, defaultValue);
        }

        public static BatchOperation write(String path, Object newValue) {
            return new BatchOperation(OperationType.WRITE, path, null, newValue, null);
        }

        public static BatchOperation casWrite(String path, Object expected, Object newValue) {
            return new BatchOperation(OperationType.CAS_WRITE, path, expected, newValue, null);
        }

        public static BatchOperation delete(String path) {
            return new BatchOperation(OperationType.DELETE, path, null, null, null);
        }
    }

    public record BatchOperationResult(
            int index,
            String path,
            boolean success,
            Object result,
            String errorCode,
            String errorMessage
    ) {
        public static BatchOperationResult success(int index, String path, Object result) {
            return new BatchOperationResult(index, path, true, result, null, null);
        }

        public static BatchOperationResult failure(int index, String path, String errorCode, String message) {
            return new BatchOperationResult(index, path, false, null, errorCode, message);
        }
    }
}
