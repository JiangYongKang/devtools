package com.devtools.composetopo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;

import org.yaml.snakeyaml.Yaml;

/**
 * Docker Compose YAML 解析器。
 * 职责单源：YAML 解析、依赖图构建、环检测、分层序计算，
 * 禁止在 Controller 或适配层复制第二套 service 名相等语义。
 *
 * 并发语义：解析为无状态纯函数，输入只读，不做写操作，线程安全。
 * 最坏情况 service 数上界：ComposeTopoLimits.MAX_SERVICES，解析阶段已拒绝超限。
 */
public final class ComposeTopoParser {

    private ComposeTopoParser() {
    }

    /**
     * 中文说明：解析选项。
     * includeProfiles: 是否将 profiles 纳入依赖边计算（默认 false，仅占位）
     * failOnCycle: 检测到循环是否直接抛异常（默认 true，禁止静默输出）
     */
    public record ParseOptions(
            boolean includeProfiles,
            boolean failOnCycle
    ) {
    }

    /**
     * 中文说明：解析结果。
     * 包含邻接表、分层序、环 witness、未知引用、各类占位信息。
     * 相同 Compose 与选项下图与环 witness 确定，便于文档对齐。
     */
    public record ParseResult(
            Map<String, List<String>> adjacencyList,
            List<List<String>> layeredStartupOrder,
            boolean hasCycle,
            List<String> cycleWitness,
            List<ComposeTopoApiResponse.UnknownServiceRef> unknownServiceRefs,
            Map<String, List<String>> profilesPlaceholders,
            List<String> externalNetworks,
            List<String> linksExtendsPlaceholders,
            List<String> healthcheckPlaceholders,
            Set<String> allServices,
            boolean isEmptyServices,
            boolean isTruncated,
            String truncationReason,
            int composeBytes
    ) {
    }

    /**
     * 中文说明：解析 Compose YAML 并生成拓扑图。
     * depends_on 条件占位：仅记录服务名，不解析 condition 子字段；
     * extends 展开边界：检测到 extends/links 字段仅记录占位，不做文件级展开；
     * 并列稳定键：服务名按 YAML 出现顺序稳定排序，字典序为并列次键。
     *
     * @param composeId  Compose 文件标识
     * @param yamlText   Compose YAML 文本
     * @param options    解析选项
     * @return 解析结果（永不为 null）
     */
    public static ParseResult parse(String composeId, String yamlText, ParseOptions options) {
        if (yamlText == null || yamlText.trim().isEmpty()) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "empty compose yaml",
                    "yamlText must not be empty");
        }

        int composeBytes = yamlText.getBytes().length;
        if (composeBytes > ComposeTopoLimits.MAX_COMPOSE_BYTES) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.SIZE_REJECTED,
                    "compose file too large",
                    "max=" + ComposeTopoLimits.MAX_COMPOSE_BYTES + ", actual=" + composeBytes);
        }

        Map<String, Object> compose;
        try {
            Yaml yaml = new Yaml();
            Object parsed = yaml.load(yamlText);
            if (!(parsed instanceof Map)) {
                throw new ComposeTopoException(
                        ComposeTopoException.ErrorCode.INVALID_YAML,
                        "invalid compose structure",
                        "root must be a mapping");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> casted = (Map<String, Object>) parsed;
            compose = casted;
        } catch (ComposeTopoException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "yaml parse failed",
                    ex.getMessage());
        }

        Object servicesObj = compose.get("services");
        if (servicesObj == null) {
            return new ParseResult(
                    Collections.emptyMap(),
                    Collections.emptyList(),
                    false,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyMap(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptySet(),
                    true,
                    false,
                    null,
                    composeBytes
            );
        }

        if (!(servicesObj instanceof Map)) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "invalid services structure",
                    "services must be a mapping");
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> servicesMap = (Map<String, Object>) servicesObj;

        if (servicesMap.size() > ComposeTopoLimits.MAX_SERVICES) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.SIZE_REJECTED,
                    "too many services",
                    "max=" + ComposeTopoLimits.MAX_SERVICES + ", actual=" + servicesMap.size());
        }

        Set<String> allServices = new LinkedHashSet<>(servicesMap.keySet());

        Map<String, List<String>> adjacencyList = new LinkedHashMap<>();
        List<ComposeTopoApiResponse.UnknownServiceRef> unknownRefs = new ArrayList<>();
        Map<String, List<String>> profilesPlaceholders = new LinkedHashMap<>();
        List<String> linksExtendsPlaceholders = new ArrayList<>();
        List<String> healthcheckPlaceholders = new ArrayList<>();
        List<String> externalNetworks = new ArrayList<>();

        for (Map.Entry<String, Object> entry : servicesMap.entrySet()) {
            String serviceName = entry.getKey();
            adjacencyList.put(serviceName, new ArrayList<>());

            Object serviceConfig = entry.getValue();
            if (!(serviceConfig instanceof Map)) {
                continue;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> serviceConfigMap = (Map<String, Object>) serviceConfig;

            Object dependsOn = serviceConfigMap.get("depends_on");
            if (dependsOn != null) {
                List<String> deps = parseDependsOn(dependsOn);
                for (String dep : deps) {
                    if (allServices.contains(dep)) {
                        adjacencyList.get(serviceName).add(dep);
                    } else {
                        unknownRefs.add(new ComposeTopoApiResponse.UnknownServiceRef(
                                serviceName, dep, "depends_on"));
                    }
                }
            }

            Object profiles = serviceConfigMap.get("profiles");
            if (profiles != null) {
                List<String> profList = parseStringList(profiles);
                if (!profList.isEmpty()) {
                    profilesPlaceholders.put(serviceName, profList);
                }
            }

            if (serviceConfigMap.containsKey("links") || serviceConfigMap.containsKey("extends")) {
                linksExtendsPlaceholders.add(serviceName);
            }

            if (serviceConfigMap.containsKey("healthcheck")) {
                healthcheckPlaceholders.add(serviceName);
            }
        }

        Object networksObj = compose.get("networks");
        if (networksObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> networksMap = (Map<String, Object>) networksObj;
            for (Map.Entry<String, Object> entry : networksMap.entrySet()) {
                Object netConfig = entry.getValue();
                if (netConfig instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> netConfigMap = (Map<String, Object>) netConfig;
                    if (Boolean.TRUE.equals(netConfigMap.get("external"))
                            || "true".equals(String.valueOf(netConfigMap.get("external")))) {
                        externalNetworks.add(entry.getKey());
                    }
                }
            }
        }

        CycleDetectionResult cycleResult = detectCycle(adjacencyList, allServices);

        if (cycleResult.hasCycle && options.failOnCycle) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.CYCLE_DETECTED,
                    "cycle detected in depends_on",
                    "cycle=" + String.join(" -> ", cycleResult.cyclePath));
        }

        List<List<String>> layeredOrder = Collections.emptyList();
        if (!cycleResult.hasCycle) {
            layeredOrder = topologicalSortLayered(adjacencyList, allServices);
        }

        return new ParseResult(
                Collections.unmodifiableMap(adjacencyList),
                Collections.unmodifiableList(layeredOrder),
                cycleResult.hasCycle,
                Collections.unmodifiableList(cycleResult.cyclePath),
                Collections.unmodifiableList(unknownRefs),
                Collections.unmodifiableMap(profilesPlaceholders),
                Collections.unmodifiableList(externalNetworks),
                Collections.unmodifiableList(linksExtendsPlaceholders),
                Collections.unmodifiableList(healthcheckPlaceholders),
                Collections.unmodifiableSet(allServices),
                false,
                false,
                null,
                composeBytes
        );
    }

    /**
     * 中文说明：解析 depends_on 字段。
     * 支持两种格式：字符串列表或对象映射（对象映射仅取键作为依赖）。
     * depends_on 条件占位：忽略 condition 等子字段，仅记录服务名。
     */
    @SuppressWarnings("unchecked")
    private static List<String> parseDependsOn(Object dependsOn) {
        List<String> result = new ArrayList<>();
        if (dependsOn instanceof List) {
            for (Object item : (List<Object>) dependsOn) {
                if (item instanceof String) {
                    result.add((String) item);
                } else if (item instanceof Map) {
                    result.addAll(((Map<String, Object>) item).keySet());
                }
            }
        } else if (dependsOn instanceof Map) {
            result.addAll(((Map<String, Object>) dependsOn).keySet());
        }
        return result;
    }

    /**
     * 中文说明：解析字符串列表字段。
     * 支持字符串或字符串列表两种格式。
     */
    @SuppressWarnings("unchecked")
    private static List<String> parseStringList(Object obj) {
        List<String> result = new ArrayList<>();
        if (obj instanceof String) {
            result.add((String) obj);
        } else if (obj instanceof List) {
            for (Object item : (List<Object>) obj) {
                if (item instanceof String) {
                    result.add((String) item);
                }
            }
        }
        return result;
    }

    /**
     * 中文说明：有向图环检测。
     * 使用 DFS 三色标记法，时间复杂度 O(V+E)。
     * 检测到环时返回环路径（witness），便于故障隔离定位。
     * 最坏情况 service 数上界：MAX_GRAPH_DEPTH 守卫避免栈溢出。
     */
    private static CycleDetectionResult detectCycle(
            Map<String, List<String>> adjacencyList, Set<String> allServices) {
        Map<String, Integer> state = new HashMap<>();
        Stack<String> path = new Stack<>();
        List<String> cyclePath = new ArrayList<>();
        boolean[] hasCycle = {false};

        for (String service : allServices) {
            if (!state.containsKey(service)) {
                dfsCycle(service, adjacencyList, state, path, hasCycle, cyclePath, 0);
                if (hasCycle[0]) {
                    break;
                }
            }
        }

        return new CycleDetectionResult(hasCycle[0], cyclePath);
    }

    private static void dfsCycle(
            String current,
            Map<String, List<String>> adjacencyList,
            Map<String, Integer> state,
            Stack<String> path,
            boolean[] hasCycle,
            List<String> cyclePath,
            int depth) {
        if (depth > ComposeTopoLimits.MAX_GRAPH_DEPTH) {
            hasCycle[0] = true;
            cyclePath.add("[MAX_DEPTH_REACHED]");
            return;
        }

        if (hasCycle[0]) {
            return;
        }

        state.put(current, 1);
        path.push(current);

        List<String> deps = adjacencyList.getOrDefault(current, Collections.emptyList());
        for (String dep : deps) {
            Integer depState = state.get(dep);
            if (depState == null) {
                dfsCycle(dep, adjacencyList, state, path, hasCycle, cyclePath, depth + 1);
                if (hasCycle[0]) {
                    return;
                }
            } else if (depState == 1) {
                hasCycle[0] = true;
                int idx = path.indexOf(dep);
                for (int i = idx; i < path.size(); i++) {
                    cyclePath.add(path.get(i));
                }
                cyclePath.add(dep);
                return;
            }
        }

        state.put(current, 2);
        path.pop();
    }

    /**
     * 中文说明：分层拓扑排序（Kahn 算法）。
     * 输出分层启动序占位：同层服务可并行启动，层间有序。
     * 启动序为启发式建议，非运行时保证（与 DOC 声明一致）。
     * 并列稳定键：同层内按服务名字典序稳定排列。
     */
    private static List<List<String>> topologicalSortLayered(
            Map<String, List<String>> adjacencyList, Set<String> allServices) {
        Map<String, Integer> inDegree = new HashMap<>();
        for (String service : allServices) {
            inDegree.put(service, 0);
        }

        Map<String, List<String>> reverseAdj = new HashMap<>();
        for (String service : allServices) {
            reverseAdj.put(service, new ArrayList<>());
        }

        for (String service : allServices) {
            List<String> deps = adjacencyList.getOrDefault(service, Collections.emptyList());
            for (String dep : deps) {
                reverseAdj.get(dep).add(service);
                inDegree.put(service, inDegree.get(service) + 1);
            }
        }

        List<List<String>> result = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        while (visited.size() < allServices.size()) {
            List<String> currentLayer = new ArrayList<>();
            for (String service : allServices) {
                if (!visited.contains(service) && inDegree.get(service) == 0) {
                    currentLayer.add(service);
                }
            }

            if (currentLayer.isEmpty()) {
                break;
            }

            Collections.sort(currentLayer);
            result.add(Collections.unmodifiableList(currentLayer));

            for (String service : currentLayer) {
                visited.add(service);
                for (String dependent : reverseAdj.get(service)) {
                    inDegree.put(dependent, inDegree.get(dependent) - 1);
                }
            }
        }

        return Collections.unmodifiableList(result);
    }

    private record CycleDetectionResult(
            boolean hasCycle,
            List<String> cyclePath
    ) {
    }
}
