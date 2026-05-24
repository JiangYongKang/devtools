package com.devtools.jenkinsfile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Jenkinsfile 解析服务。
 * 职责单源：委托 JenkinsfileParser 执行 DSL 扫描、stage 树构建、parallel 摘要、诊断聚合，
 * 禁止在 Controller 或适配层复制第二套 stage 名相等语义。
 *
 * 草稿 disclaimer：本服务不连接 Jenkins 控制器，仅做静态语法分析，
 * 不含凭据与 secret 真值输出，credentials 字符串将被掩码处理。
 *
 * 并发批量解析：本服务为无状态 Spring Bean，输入只读，不做持久化，不做写操作，线程安全。
 */
@Service
public class JenkinsfileService {

    /**
     * 中文说明：单条 Jenkinsfile 解析入口。
     * 委托 JenkinsfileParser 完成解析与遍历；相同 Jenkinsfile 与选项下 stage 树与诊断确定（便于发布闸门对齐）。
     *
     * 最坏情况 stage 数上界：已由 JenkinsfileParser 深度守卫与 stage 数上界限制。
     *
     * @param fileId           调用方注入的文件标识
     * @param jenkinsfileText  Jenkinsfile 文本
     * @param maskCredentials  是否掩码 credentials 相关字符串
     * @return 解析结果（永不为 null）
     */
    public JenkinsfileApiResponse parse(
            String fileId, String jenkinsfileText, boolean maskCredentials) {
        JenkinsfileParser.ParseResult parseResult = JenkinsfileParser.parse(
                fileId, jenkinsfileText, maskCredentials);
        return parseResult.toResponse();
    }

    /**
     * 中文说明：基于已解析的 ParseResult 生成响应。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public JenkinsfileApiResponse parseParsed(JenkinsfileParser.ParseResult parseResult) {
        return parseResult.toResponse();
    }

    /**
     * 中文说明：批量解析。
     * 对每个请求独立调用 parse；部分失败时记录 (index, errorCode, message, lineNumber) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：JenkinsfileLimits.MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult parseBatch(List<JenkinsfileApiRequest> items) {
        if (items == null) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.SIZE_REJECTED,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > JenkinsfileLimits.MAX_BATCH_ITEMS) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + JenkinsfileLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<JenkinsfileApiResponse> results = new ArrayList<>(items.size());
        List<JenkinsfileBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            JenkinsfileApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new JenkinsfileBatchApiResponse.BatchFailure(
                        i,
                        JenkinsfileException.ErrorCode.PARSE_FAILURE.name(),
                        "null item",
                        null));
                continue;
            }
            try {
                String fileId = r.fileId() != null ? r.fileId() : "jenkinsfile-" + i;
                String jenkinsfile = r.jenkinsfile();
                if (jenkinsfile == null) {
                    results.add(null);
                    failures.add(new JenkinsfileBatchApiResponse.BatchFailure(
                            i,
                            JenkinsfileException.ErrorCode.PARSE_FAILURE.name(),
                            "null jenkinsfile",
                            null));
                    continue;
                }
                results.add(parse(fileId, jenkinsfile, r.maskCredentialsOrDefault()));
            } catch (JenkinsfileException ex) {
                results.add(null);
                failures.add(new JenkinsfileBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage(),
                        ex.getLineNumber()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：批量解析结果。
     * 与 JenkinsfileBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<JenkinsfileApiResponse> results,
            List<JenkinsfileBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
