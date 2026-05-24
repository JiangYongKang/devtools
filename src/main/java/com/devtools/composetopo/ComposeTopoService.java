package com.devtools.composetopo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Docker Compose YAML 服务依赖拓扑服务。
 * 职责单源：委托 ComposeTopoParser 执行 YAML 解析、图构建、环检测、分层序计算，
 * 禁止在 Controller 或适配层复制第二套 service 名相等语义。
 *
 * 拓扑为建议序而非运行时保证：在 DOC 声明本服务输出为静态分析结果，
 * 不执行 docker compose up，启动顺序受运行时健康检查影响。
 *
 * 并发批量解析：本服务为无状态 Spring Bean，输入只读，不做持久化，不做写操作，线程安全。
 */
@Service
public class ComposeTopoService {

    /**
     * 中文说明：单条 Compose 拓扑分析入口。
     * 委托 ComposeTopoParser 完成解析与分析；failOnCycle=true 时检测到环直接抛异常。
     * 相同 Compose 与选项下图与环 witness 确定（便于发布闸门对齐）。
     *
     * 最坏情况 service 数上界：已由 Parser 服务数守卫与图深度限制。
     *
     * @param composeId       调用方注入的 Compose 标识
     * @param yamlText        Docker Compose YAML 文本
     * @param includeProfiles 是否将 profiles 纳入依赖边计算
     * @param failOnCycle     true 时检测到循环依赖即阻断
     * @return 拓扑结果（永不为 null）
     */
    public ComposeTopoApiResponse analyze(
            String composeId, String yamlText, boolean includeProfiles, boolean failOnCycle) {
        ComposeTopoParser.ParseOptions options =
                new ComposeTopoParser.ParseOptions(includeProfiles, failOnCycle);
        ComposeTopoParser.ParseResult parseResult = ComposeTopoParser.parse(composeId, yamlText, options);
        return toResponse(composeId, parseResult);
    }

    /**
     * 中文说明：基于已解析的 ParseResult 生成响应。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public ComposeTopoApiResponse fromParsedResult(String composeId, ComposeTopoParser.ParseResult parseResult) {
        return toResponse(composeId, parseResult);
    }

    /**
     * 中文说明：批量拓扑分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：ComposeTopoLimits.MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult analyzeBatch(List<ComposeTopoApiRequest> items) {
        if (items == null) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > ComposeTopoLimits.MAX_BATCH_ITEMS) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + ComposeTopoLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<ComposeTopoApiResponse> results = new ArrayList<>(items.size());
        List<ComposeTopoBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            ComposeTopoApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new ComposeTopoBatchApiResponse.BatchFailure(
                        i,
                        ComposeTopoException.ErrorCode.INVALID_YAML.name(),
                        "null item"));
                continue;
            }
            try {
                String composeId = r.composeId() != null ? r.composeId() : "compose-" + i;
                results.add(analyze(
                        composeId,
                        r.composeYaml(),
                        r.includeProfilesOrDefault(),
                        r.failOnCycleOrDefault()));
            } catch (ComposeTopoException ex) {
                results.add(null);
                failures.add(new ComposeTopoBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    private ComposeTopoApiResponse toResponse(String composeId, ComposeTopoParser.ParseResult parseResult) {
        return new ComposeTopoApiResponse(
                composeId,
                ComposeTopoLimits.COMPOSE_SUBSET_VERSION,
                ComposeTopoLimits.TOPO_RULES_VERSION,
                parseResult.isEmptyServices(),
                parseResult.allServices().size(),
                parseResult.adjacencyList(),
                parseResult.layeredStartupOrder(),
                parseResult.hasCycle(),
                parseResult.cycleWitness(),
                parseResult.unknownServiceRefs(),
                parseResult.profilesPlaceholders(),
                parseResult.externalNetworks(),
                parseResult.linksExtendsPlaceholders(),
                parseResult.healthcheckPlaceholders(),
                parseResult.isTruncated(),
                parseResult.truncationReason(),
                parseResult.composeBytes(),
                !parseResult.hasCycle() || parseResult.isEmptyServices()
        );
    }

    /**
     * 中文说明：批量分析结果。
     * 与 ComposeTopoBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<ComposeTopoApiResponse> results,
            List<ComposeTopoBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
