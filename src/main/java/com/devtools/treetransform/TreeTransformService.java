package com.devtools.treetransform;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

@Service
public class TreeTransformService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_CYCLE_DETECTED = "CYCLE_DETECTED";
    private static final String ERROR_CODE_DEPTH_EXCEEDED = "DEPTH_EXCEEDED";
    private static final String ERROR_CODE_NODES_EXCEEDED = "NODES_EXCEEDED";
    private static final String ERROR_CODE_PATH_CONFLICT = "PATH_CONFLICT";
    private static final String ERROR_CODE_INVALID_PATH = "INVALID_PATH";
    private static final String ERROR_CODE_EMPTY_TREE = "EMPTY_TREE";

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 扁平化树形结构为键值对映射。
     * 遍历序稳定性：对ObjectNode按键的自然顺序遍历，对ArrayNode按下标顺序遍历，保证同一输入输出一致。
     * 最坏情况内存峰值：O(n)，其中n为节点总数，需同时存储访问栈、扁平结果和路径历史。
     * 不可变输入假设：输入树在扁平化过程中不会被修改，但通过IdentityHashMap追踪循环，不依赖equals/hashCode。
     * null值语义：null值会被显式包含在结果中，不被忽略。
     */
    public FlatTreeResult flatten(FlattenRequest request) {
        if (request == null || request.tree() == null) {
            throw new TreeTransformException(ERROR_CODE_NULL_INPUT, "输入树不能为空");
        }

        JsonNode root = request.tree();
        boolean includeMetadata = request.includeMetadata() != null && request.includeMetadata();

        if (root.isNull()) {
            throw new TreeTransformException(ERROR_CODE_EMPTY_TREE, "空树不能被扁平化");
        }

        Map<String, JsonNode> flatMap = new LinkedHashMap<>();
        Map<String, NodeMetadata> metadataMap = new LinkedHashMap<>();
        IdentityHashMap<JsonNode, List<String>> visited = new IdentityHashMap<>();
        int[] nodeCount = {0};

        flattenInternal(root, new ArrayList<>(), flatMap, metadataMap, visited, nodeCount, 0, includeMetadata);

        return new FlatTreeResult(
                flatMap.entrySet().stream()
                        .collect(Collectors.toMap(
                                Map.Entry::getKey,
                                e -> jsonNodeToString(e.getValue()),
                                (a, b) -> a,
                                LinkedHashMap::new
                        )),
                includeMetadata ? metadataMap : null,
                TreeTransformConfig.getEscapeTableVersion(),
                nodeCount[0],
                flatMap.size()
        );
    }

    /**
     * 从键值对映射还原为树形结构。
     * 遍历序稳定性：按输入flatMap的迭代顺序构建路径，保证同一输入输出一致。
     * 最坏情况内存峰值：O(n + k)，其中n为键值对数量，k为树节点总数。
     * 不可变输入假设：输入flatMap在还原过程中不会被修改。
     * 稀疏数组语义：缺失的数组下标用null填充。
     */
    public RestoreResult restore(RestoreRequest request) {
        if (request == null || request.flatMap() == null) {
            throw new TreeTransformException(ERROR_CODE_NULL_INPUT, "输入扁平映射不能为空");
        }

        Map<String, String> flatMap = request.flatMap();
        List<TreeTransformException.ConflictInfo> conflicts = new ArrayList<>();

        if (flatMap.isEmpty()) {
            return new RestoreResult(NullNode.getInstance(), 0, 0);
        }

        JsonNode resultTree;
        int pathCount = 0;

        List<String> paths = new ArrayList<>(flatMap.keySet());
        if (paths.size() == 1 && paths.get(0).isEmpty()) {
            String value = flatMap.get("");
            resultTree = stringToJsonNode(value);
            pathCount = 1;
        } else {
            boolean rootIsArray = detectRootIsArray(paths);
            JsonNode root = rootIsArray ? objectMapper.createArrayNode() : objectMapper.createObjectNode();

            for (Map.Entry<String, String> entry : flatMap.entrySet()) {
                String path = entry.getKey();
                String value = entry.getValue();
                pathCount++;

                List<String> segments = PathEncoder.decode(path);
                if (segments.isEmpty()) {
                    conflicts.add(new TreeTransformException.ConflictInfo(
                            path, null, value, "路径不能为空（多路径场景下根路径必须唯一）"
                    ));
                    continue;
                }

                JsonNode valueNode = stringToJsonNode(value);

                try {
                    setValueAtPath(root, segments, valueNode, path, conflicts);
                } catch (TreeTransformException e) {
                    if (ERROR_CODE_PATH_CONFLICT.equals(e.getErrorCode())) {
                        continue;
                    }
                    throw e;
                }
            }

            if (!conflicts.isEmpty()) {
                throw new TreeTransformException(
                        ERROR_CODE_PATH_CONFLICT,
                        "检测到 " + conflicts.size() + " 个路径冲突",
                        conflicts
                );
            }

            resultTree = root;
        }

        return new RestoreResult(
                resultTree,
                pathCount,
                countNodes(resultTree)
        );
    }

    private boolean detectRootIsArray(List<String> paths) {
        for (String path : paths) {
            List<String> segments = PathEncoder.decode(path);
            if (!segments.isEmpty() && PathEncoder.isArrayIndex(segments.get(0))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验扁平化结果的完整性。
     * 遍历序稳定性：按路径字典序校验。
     * 最坏情况内存峰值：O(n)，需复制路径列表。
     * 不可变输入假设：输入在校验过程中不被修改。
     */
    public ValidationResult validate(ValidationRequest request) {
        if (request == null) {
            throw new TreeTransformException(ERROR_CODE_NULL_INPUT, "校验请求不能为空");
        }

        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (request.flatMap() != null) {
            Map<String, String> flatMap = request.flatMap();

            for (Map.Entry<String, String> entry : flatMap.entrySet()) {
                String path = entry.getKey();
                try {
                    PathEncoder.decode(path);
                } catch (TreeTransformException e) {
                    errors.add("路径格式错误: " + path + " - " + e.getMessage());
                }
            }

            if (request.expectedNodeCount() != null) {
                if (flatMap.size() > request.expectedNodeCount()) {
                    warnings.add("键值对数量 (" + flatMap.size() + ") 超过预期节点数 (" + request.expectedNodeCount() + ")");
                }
            }
        }

        return new ValidationResult(
                errors.isEmpty(),
                errors,
                warnings
        );
    }

    private void flattenInternal(
            JsonNode node,
            List<String> currentPath,
            Map<String, JsonNode> flatMap,
            Map<String, NodeMetadata> metadataMap,
            IdentityHashMap<JsonNode, List<String>> visited,
            int[] nodeCount,
            int depth,
            boolean includeMetadata
    ) {
        if (node == null) {
            return;
        }

        if (depth > TreeTransformConfig.getMaxDepth()) {
            throw new TreeTransformException(
                    ERROR_CODE_DEPTH_EXCEEDED,
                    "深度超过限制: 当前深度 " + depth + ", 最大深度 " + TreeTransformConfig.getMaxDepth()
            );
        }

        if (!node.isNull() && visited.containsKey(node)) {
            List<String> cyclePath = new ArrayList<>(visited.get(node));
            cyclePath.add("...");
            cyclePath.addAll(currentPath);
            throw new TreeTransformException(
                    ERROR_CODE_CYCLE_DETECTED,
                    "检测到循环引用",
                    new TreeTransformException.CycleWitness(cyclePath, "在路径 " + PathEncoder.encode(currentPath) + " 处发现循环")
            );
        }

        nodeCount[0]++;
        if (nodeCount[0] > TreeTransformConfig.getMaxNodes()) {
            throw new TreeTransformException(
                    ERROR_CODE_NODES_EXCEEDED,
                    "节点数超过限制: " + nodeCount[0] + ", 最大节点数 " + TreeTransformConfig.getMaxNodes()
            );
        }

        if (!node.isContainerNode()) {
            String path = PathEncoder.encode(currentPath);
            flatMap.put(path, node);
            if (includeMetadata) {
                metadataMap.put(path, createMetadata(node));
            }
            return;
        }

        if (!node.isNull()) {
            visited.put(node, new ArrayList<>(currentPath));
        }

        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            List<String> keys = new ArrayList<>();
            Iterator<String> fieldNames = obj.fieldNames();
            while (fieldNames.hasNext()) {
                keys.add(fieldNames.next());
            }
            Collections.sort(keys);

            for (String key : keys) {
                List<String> newPath = new ArrayList<>(currentPath);
                newPath.add(key);
                JsonNode child = obj.get(key);
                flattenInternal(child, newPath, flatMap, metadataMap, visited, nodeCount, depth + 1, includeMetadata);
            }
        } else if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            for (int i = 0; i < arr.size(); i++) {
                List<String> newPath = new ArrayList<>(currentPath);
                newPath.add(PathEncoder.encodeArrayIndex(i));
                JsonNode child = arr.get(i);
                flattenInternal(child, newPath, flatMap, metadataMap, visited, nodeCount, depth + 1, includeMetadata);
            }
        }

        if (!node.isNull()) {
            visited.remove(node);
        }
    }

    private void setValueAtPath(
            JsonNode root,
            List<String> segments,
            JsonNode value,
            String originalPath,
            List<TreeTransformException.ConflictInfo> conflicts
    ) {
        JsonNode current = root;

        for (int i = 0; i < segments.size() - 1; i++) {
            String segment = segments.get(i);
            String nextSegment = segments.get(i + 1);
            boolean isCurrentArrayIndex = PathEncoder.isArrayIndex(segment);
            boolean isNextArrayIndex = PathEncoder.isArrayIndex(nextSegment);

            if (isCurrentArrayIndex) {
                int index = PathEncoder.parseArrayIndex(segment);
                if (!(current instanceof ArrayNode)) {
                    conflicts.add(new TreeTransformException.ConflictInfo(
                            originalPath,
                            getNodeType(current),
                            getNodeType(value),
                            "路径类型冲突: 期望数组但实际是对象"
                    ));
                    return;
                }
                ArrayNode arr = (ArrayNode) current;
                while (arr.size() <= index) {
                    arr.addNull();
                }
                JsonNode child = arr.get(index);
                if (!child.isNull() && !child.isContainerNode()) {
                    conflicts.add(new TreeTransformException.ConflictInfo(
                            originalPath,
                            jsonNodeToString(child),
                            jsonNodeToString(value),
                            "路径已存在非容器值"
                    ));
                    return;
                }
                if (child.isNull()) {
                    if (isNextArrayIndex) {
                        arr.set(index, objectMapper.createArrayNode());
                    } else {
                        arr.set(index, objectMapper.createObjectNode());
                    }
                }
                current = arr.get(index);
            } else {
                if (!(current instanceof ObjectNode)) {
                    conflicts.add(new TreeTransformException.ConflictInfo(
                            originalPath,
                            getNodeType(current),
                            getNodeType(value),
                            "路径类型冲突: 期望对象但实际是数组或值"
                    ));
                    return;
                }
                ObjectNode obj = (ObjectNode) current;
                if (!obj.has(segment) || obj.get(segment).isNull()) {
                    if (isNextArrayIndex) {
                        obj.set(segment, objectMapper.createArrayNode());
                    } else {
                        obj.set(segment, objectMapper.createObjectNode());
                    }
                } else if (!obj.get(segment).isContainerNode()) {
                    conflicts.add(new TreeTransformException.ConflictInfo(
                            originalPath,
                            jsonNodeToString(obj.get(segment)),
                            jsonNodeToString(value),
                            "路径已存在非容器值"
                    ));
                    return;
                }
                current = obj.get(segment);
            }
        }

        String lastSegment = segments.get(segments.size() - 1);
        boolean isLastArrayIndex = PathEncoder.isArrayIndex(lastSegment);

        if (isLastArrayIndex) {
            int index = PathEncoder.parseArrayIndex(lastSegment);
            if (!(current instanceof ArrayNode)) {
                conflicts.add(new TreeTransformException.ConflictInfo(
                        originalPath,
                        getNodeType(current),
                        getNodeType(value),
                        "路径类型冲突: 期望数组但实际是对象"
                ));
                return;
            }
            ArrayNode arr = (ArrayNode) current;
            while (arr.size() <= index) {
                arr.addNull();
            }
            if (!arr.get(index).isNull()) {
                conflicts.add(new TreeTransformException.ConflictInfo(
                        originalPath,
                        jsonNodeToString(arr.get(index)),
                        jsonNodeToString(value),
                        "路径已存在值"
                ));
                return;
            }
            arr.set(index, value);
        } else {
            if (!(current instanceof ObjectNode)) {
                conflicts.add(new TreeTransformException.ConflictInfo(
                        originalPath,
                        getNodeType(current),
                        getNodeType(value),
                        "路径类型冲突: 期望对象但实际是数组"
                ));
                return;
            }
            ObjectNode obj = (ObjectNode) current;
            if (obj.has(lastSegment) && !obj.get(lastSegment).isNull()) {
                conflicts.add(new TreeTransformException.ConflictInfo(
                        originalPath,
                        jsonNodeToString(obj.get(lastSegment)),
                        jsonNodeToString(value),
                        "路径已存在值"
                ));
                return;
            }
            obj.set(lastSegment, value);
        }
    }

    private int countNodes(JsonNode node) {
        if (node == null || node.isNull()) {
            return 0;
        }
        int count = 1;
        if (node.isContainerNode()) {
            Iterator<JsonNode> it = node.elements();
            while (it.hasNext()) {
                count += countNodes(it.next());
            }
        }
        return count;
    }

    private String jsonNodeToString(JsonNode node) {
        if (node == null || node.isNull()) {
            return "null";
        }
        if (node.isTextual()) {
            return node.asText();
        }
        return node.toString();
    }

    private JsonNode stringToJsonNode(String value) {
        if (value == null || "null".equals(value)) {
            return NullNode.getInstance();
        }
        try {
            return objectMapper.readTree(value);
        } catch (Exception e) {
            return new TextNode(value);
        }
    }

    private String getNodeType(JsonNode node) {
        if (node == null || node.isNull()) {
            return "null";
        }
        if (node.isObject()) {
            return "object";
        }
        if (node.isArray()) {
            return "array";
        }
        if (node.isTextual()) {
            return "string";
        }
        if (node.isNumber()) {
            return "number";
        }
        if (node.isBoolean()) {
            return "boolean";
        }
        return "unknown";
    }

    private NodeMetadata createMetadata(JsonNode node) {
        long timestamp = System.currentTimeMillis();
        return new NodeMetadata(
                getNodeType(node),
                timestamp,
                node.toString().length()
        );
    }

    public record FlattenRequest(
            JsonNode tree,
            Boolean includeMetadata
    ) {
    }

    public record RestoreRequest(
            Map<String, String> flatMap,
            Boolean ignoreUnknownMetadata
    ) {
    }

    public record ValidationRequest(
            Map<String, String> flatMap,
            Integer expectedNodeCount,
            Integer expectedDepth
    ) {
    }

    public record FlatTreeResult(
            Map<String, String> flatMap,
            Map<String, NodeMetadata> metadata,
            int escapeVersion,
            int totalNodes,
            int keyValuePairs
    ) {
    }

    public record RestoreResult(
            JsonNode tree,
            int pathCount,
            int restoredNodes
    ) {
    }

    public record ValidationResult(
            boolean valid,
            List<String> errors,
            List<String> warnings
    ) {
    }

    public record NodeMetadata(
            String nodeType,
            long timestamp,
            int valueSize
    ) {
    }
}
