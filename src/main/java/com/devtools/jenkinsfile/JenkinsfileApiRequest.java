package com.devtools.jenkinsfile;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Jenkinsfile 解析 HTTP 请求体。
 * 字段命名空间与其他任务无复写：
 * - 使用 fileId/jenkinsfile/maskCredentials 字段
 *
 * 草稿 disclaimer：本解析器不连接 Jenkins 控制器，仅做静态语法分析，
 * 不含凭据与 secret 真值输出，credentials 字符串将被掩码处理。
 */
public record JenkinsfileApiRequest(
        @JsonProperty("fileId") String fileId,
        @JsonProperty("jenkinsfile") String jenkinsfile,
        @JsonProperty("maskCredentials") Boolean maskCredentials
) {
    /**
     * 中文说明：maskCredentials 默认值：true（自动掩码 credentials 相关字符串）。
     * 掩码规则：匹配 CREDENTIALS_KEYWORDS 关键字的行内容将被替换为 [MASKED]。
     */
    public boolean maskCredentialsOrDefault() {
        return maskCredentials == null || maskCredentials;
    }
}
