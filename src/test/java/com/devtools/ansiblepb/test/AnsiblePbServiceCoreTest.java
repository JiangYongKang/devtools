package com.devtools.ansiblepb.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.ansiblepb.AnsiblePbApiRequest;
import com.devtools.ansiblepb.AnsiblePbException;
import com.devtools.ansiblepb.AnsiblePbService;

/**
 * Ansible Playbook 服务核心单测。
 * 覆盖：task 展平、handler notify、module 统计、include 展开、vault 掩码。
 * 禁止使用 @DisplayName。
 * 与 ansible-lint 差异在注释中重申，不得跨包调用。
 */
class AnsiblePbServiceCoreTest {

    private final AnsiblePbService service = new AnsiblePbService();

    /** 中文说明：典型单 play 多 task 摘要生成验证。 */
    @Test
    void testSinglePlayMultipleTasks() {
        String playbook = """
                - name: Configure web servers
                  hosts: webservers
                  become: true
                  tasks:
                    - name: Install nginx
                      yum:
                        name: nginx
                        state: present
                    - name: Start nginx service
                      service:
                        name: nginx
                        state: started
                        enabled: true
                    - name: Copy config file
                      template:
                        src: nginx.conf.j2
                        dest: /etc/nginx/nginx.conf
                      notify: restart nginx
                  handlers:
                    - name: restart nginx
                      service:
                        name: nginx
                        state: restarted
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb1", playbook, null, false);

        assertTrue(r.success());
        assertEquals(1, r.playCount());
        assertEquals(3, r.totalTaskCount());
        assertEquals(1, r.handlerCount());
        assertEquals("Configure web servers", r.playSummaries().get(0).playName());
        assertEquals("webservers", r.playSummaries().get(0).hosts());

        assertEquals("Install nginx", r.flatTasks().get(0).taskName());
        assertEquals("yum", r.flatTasks().get(0).module());
        assertEquals("包管理", r.flatTasks().get(0).moduleCategory());

        assertEquals("Start nginx service", r.flatTasks().get(1).taskName());
        assertEquals("service", r.flatTasks().get(1).module());
        assertEquals("服务管理", r.flatTasks().get(1).moduleCategory());

        assertEquals("Copy config file", r.flatTasks().get(2).taskName());
        assertEquals("template", r.flatTasks().get(2).module());
        assertEquals("文件管理", r.flatTasks().get(2).moduleCategory());
        assertTrue(r.flatTasks().get(2).hasNotify());

        assertTrue(r.moduleStats().containsKey("yum"));
        assertTrue(r.moduleStats().containsKey("service"));
        assertTrue(r.moduleStats().containsKey("template"));

        assertEquals(1, r.handlerEdges().size());
        assertEquals("restart nginx", r.handlerEdges().get(0).handlerName());
    }

    /** 中文说明：include_tasks 展开验证，task 路径包含 include 层级。 */
    @Test
    void testIncludeTasksExpansion() {
        String playbook = """
                - name: Test include
                  hosts: all
                  tasks:
                    - name: Include setup tasks
                      include_tasks: setup.yml
                    - name: Main task
                      debug:
                        msg: main
                """;

        String setupYml = """
                - name: Install packages
                  yum:
                    name: httpd
                    state: present
                - name: Configure
                  template:
                    src: config.j2
                    dest: /etc/config
                """;

        List<AnsiblePbApiRequest.IncludedFile> included = List.of(
                new AnsiblePbApiRequest.IncludedFile("setup.yml", setupYml));

        AnsiblePbService.SummaryResult r = service.summarize("pb2", playbook, included, false);

        assertTrue(r.success());
        assertEquals(4, r.totalTaskCount());

        assertEquals("play[0]/tasks[0]", r.flatTasks().get(0).taskPath());
        assertEquals("Include setup tasks", r.flatTasks().get(0).taskName());
        assertEquals("include_tasks", r.flatTasks().get(0).module());

        assertEquals("play[0]/include[1]/tasks[0]", r.flatTasks().get(1).taskPath());
        assertEquals(1, r.flatTasks().get(1).includeDepth());
        assertEquals("setup.yml", r.flatTasks().get(1).includeFileRef());

        assertEquals("play[0]/include[1]/tasks[1]", r.flatTasks().get(2).taskPath());
        assertEquals(1, r.flatTasks().get(2).includeDepth());

        assertEquals("play[0]/tasks[1]", r.flatTasks().get(3).taskPath());
        assertEquals("Main task", r.flatTasks().get(3).taskName());
    }

    /** 中文说明：include_tasks 循环检测，返回 INCLUDE_LOOP ERROR 不静默通过。 */
    @Test
    void testIncludeLoopDetection() {
        String playbook = """
                - name: Test loop
                  hosts: all
                  tasks:
                    - name: Include a
                      include_tasks: a.yml
                """;

        String aYml = """
                - name: Include b
                  include_tasks: b.yml
                """;

        String bYml = """
                - name: Include a again
                  include_tasks: a.yml
                """;

        List<AnsiblePbApiRequest.IncludedFile> included = List.of(
                new AnsiblePbApiRequest.IncludedFile("a.yml", aYml),
                new AnsiblePbApiRequest.IncludedFile("b.yml", bYml));

        AnsiblePbService.SummaryResult r = service.summarize("pb3", playbook, included, false);

        assertFalse(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "INCLUDE_LOOP".equals(d.code()) && "ERROR".equals(d.severity())));
    }

    /** 中文说明：vault 掩码验证，敏感值替换为 ********。 */
    @Test
    void testVaultMasking() {
        String playbook = """
                - name: Test vault
                  hosts: all
                  vars:
                    secret_password: !vault |
                      $ANSIBLE_VAULT;1.1;AES256
                      62313365303162356533623036313435
                  tasks:
                    - name: Use secret
                      debug:
                        msg: "password is $ANSIBLE_VAULT;1.1;AES256"
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb4", playbook, null, false);

        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "VAULT_MASKED".equals(d.code())));
    }

    /** 中文说明：become/when/tags 条件占位验证。 */
    @Test
    void testConditionPlaceholders() {
        String playbook = """
                - name: Test conditions
                  hosts: all
                  tasks:
                    - name: Task with conditions
                      command: echo hello
                      become: true
                      become_user: root
                      when: ansible_os_family == 'RedHat'
                      tags:
                        - setup
                        - config
                      loop:
                        - item1
                        - item2
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb5", playbook, null, false);

        assertTrue(r.success());
        assertEquals(1, r.totalTaskCount());
        assertTrue(r.flatTasks().get(0).hasBecome());
        assertTrue(r.flatTasks().get(0).hasWhen());
        assertTrue(r.flatTasks().get(0).hasTags());
        assertTrue(r.flatTasks().get(0).hasLoop());
    }

    /** 中文说明：非法 YAML 语法抛 PARSE_FAILED。 */
    @Test
    void testInvalidYamlRejected() {
        String playbook = "not: valid: yaml: [broken";
        assertThrows(AnsiblePbException.class,
                () -> service.summarize("pb6", playbook, null, false));
    }

    /** 中文说明：非数组 YAML 抛 INVALID_YAML。 */
    @Test
    void testNonArrayYamlRejected() {
        String playbook = "key: value";
        AnsiblePbException ex = assertThrows(AnsiblePbException.class,
                () -> service.summarize("pb7", playbook, null, false));
        assertEquals(AnsiblePbException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    /** 中文说明：多 play 摘要生成验证，play 顺序稳定。 */
    @Test
    void testMultiplePlays() {
        String playbook = """
                - name: First play
                  hosts: web
                  tasks:
                    - name: Task 1
                      debug:
                        msg: task1

                - name: Second play
                  hosts: db
                  tasks:
                    - name: Task 2
                      debug:
                        msg: task2
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb8", playbook, null, false);

        assertTrue(r.success());
        assertEquals(2, r.playCount());
        assertEquals("First play", r.playSummaries().get(0).playName());
        assertEquals("Second play", r.playSummaries().get(1).playName());
        assertEquals("web", r.playSummaries().get(0).hosts());
        assertEquals("db", r.playSummaries().get(1).hosts());
    }

    /** 中文说明：FQCN module 名识别验证。 */
    @Test
    void testFqcnModuleRecognition() {
        String playbook = """
                - name: Test FQCN
                  hosts: all
                  tasks:
                    - name: Copy file
                      ansible.builtin.copy:
                        src: file
                        dest: /dest
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb9", playbook, null, false);

        assertTrue(r.success());
        assertEquals(1, r.totalTaskCount());
        assertEquals("ansible.builtin.copy", r.flatTasks().get(0).module());
        assertEquals("文件管理", r.flatTasks().get(0).moduleCategory());
    }

    /** 中文说明：未知 module 分类为 "其他"。 */
    @Test
    void testUnknownModuleCategory() {
        String playbook = """
                - name: Test unknown
                  hosts: all
                  tasks:
                    - name: Custom module
                      custom_module:
                        param: value
                """;

        AnsiblePbService.SummaryResult r = service.summarize("pb10", playbook, null, false);

        assertTrue(r.success());
        assertEquals(1, r.totalTaskCount());
        assertEquals("custom_module", r.flatTasks().get(0).module());
        assertEquals("其他", r.flatTasks().get(0).moduleCategory());
    }
}
