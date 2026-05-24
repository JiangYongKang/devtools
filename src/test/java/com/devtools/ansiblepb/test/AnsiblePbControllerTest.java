package com.devtools.ansiblepb.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.ansiblepb.AnsiblePbController;
import com.devtools.ansiblepb.AnsiblePbService;

/**
 * Ansible Playbook Controller HTTP 契约单测。
 * 覆盖：典型单 play 摘要、parse 失败分支、错误体格式。
 * 禁止使用 @DisplayName。
 */
@WebMvcTest(AnsiblePbController.class)
@Import(AnsiblePbService.class)
class AnsiblePbControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** 中文说明：HTTP 契约测试——典型单 play 摘要成功返回。 */
    @Test
    void testHttpSummarizeSuccess() throws Exception {
        String requestBody = """
                {
                  "playbookId": "http-test-1",
                  "playbookYaml": "- name: Web server setup\\n  hosts: webservers\\n  become: true\\n  tasks:\\n    - name: Install nginx\\n      yum:\\n        name: nginx\\n        state: present\\n    - name: Start nginx\\n      service:\\n        name: nginx\\n        state: started\\n  handlers:\\n    - name: restart nginx\\n      service:\\n        name: nginx\\n        state: restarted",
                  "failOnError": false,
                  "includedFiles": []
                }
                """;

        mockMvc.perform(post("/api/ansible-pb/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.playbookId").value("http-test-1"))
                .andExpect(jsonPath("$.playCount").value(1))
                .andExpect(jsonPath("$.totalTaskCount").value(2))
                .andExpect(jsonPath("$.handlerCount").value(1))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.flatTasks[0].taskName").value("Install nginx"))
                .andExpect(jsonPath("$.flatTasks[0].module").value("yum"))
                .andExpect(jsonPath("$.flatTasks[1].taskName").value("Start nginx"))
                .andExpect(jsonPath("$.flatTasks[1].module").value("service"));
    }

    /** 中文说明：HTTP 契约测试——parse 失败返回 400 错误体。 */
    @Test
    void testHttpParseFailure() throws Exception {
        String requestBody = """
                {
                  "playbookId": "http-test-bad",
                  "playbookYaml": "not: valid: yaml: [broken: structure",
                  "failOnError": false,
                  "includedFiles": []
                }
                """;

        mockMvc.perform(post("/api/ansible-pb/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARSE_FAILED"))
                .andExpect(jsonPath("$.message").value("YAML parse failed"))
                .andExpect(jsonPath("$.detail").exists());
    }

    /** 中文说明：HTTP 契约测试——include 循环返回 400 错误体（failOnError=true）。 */
    @Test
    void testHttpIncludeLoopFailure() throws Exception {
        String requestBody = """
                {
                  "playbookId": "http-test-loop",
                  "playbookYaml": "- name: Test loop\\n  hosts: all\\n  tasks:\\n    - name: Include a\\n      include_tasks: a.yml",
                  "failOnError": true,
                  "includedFiles": [
                    {"fileRef": "a.yml", "fileContent": "- name: Include b\\n  include_tasks: b.yml"},
                    {"fileRef": "b.yml", "fileContent": "- name: Include a\\n  include_tasks: a.yml"}
                  ]
                }
                """;

        mockMvc.perform(post("/api/ansible-pb/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUIRED_FIELD"));
    }

    /** 中文说明：HTTP 契约测试——批量部分失败。 */
    @Test
    void testHttpBatchPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "playbookId": "ok",
                      "playbookYaml": "- name: Ok play\\n  hosts: all\\n  tasks:\\n    - name: Ok task\\n      debug: msg=ok",
                      "failOnError": false,
                      "includedFiles": []
                    },
                    {
                      "playbookId": "bad",
                      "playbookYaml": "broken: yaml: [",
                      "failOnError": false,
                      "includedFiles": []
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/ansible-pb/summarize/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[0].playbookId").value("ok"))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].code").value("PARSE_FAILED"));
    }

    /** 中文说明：HTTP 契约测试——空请求体抛异常。 */
    @Test
    void testHttpEmptyBody() throws Exception {
        mockMvc.perform(post("/api/ansible-pb/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    /** 中文说明：HTTP 契约测试——module 统计字段存在。 */
    @Test
    void testHttpModuleStats() throws Exception {
        String requestBody = """
                {
                  "playbookId": "stats-test",
                  "playbookYaml": "- name: Stats play\\n  hosts: all\\n  tasks:\\n    - name: T1\\n      yum: name=pkg\\n    - name: T2\\n      service: name=srv\\n    - name: T3\\n      yum: name=pkg2",
                  "failOnError": false,
                  "includedFiles": []
                }
                """;

        mockMvc.perform(post("/api/ansible-pb/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moduleStats.yum").value(2))
                .andExpect(jsonPath("$.moduleStats.service").value(1));
    }
}
