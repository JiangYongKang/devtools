package com.devtools.ansiblepb.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.ansiblepb.AnsiblePbApiRequest;
import com.devtools.ansiblepb.AnsiblePbException;
import com.devtools.ansiblepb.AnsiblePbLimits;
import com.devtools.ansiblepb.AnsiblePbService;

/**
 * Ansible Playbook 边界单测。
 * 覆盖：体量截断、include 深度、批量部分失败、failOnError 开关。
 * 禁止使用 @DisplayName。
 */
class AnsiblePbBoundaryTest {

    private final AnsiblePbService service = new AnsiblePbService();

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<AnsiblePbApiRequest> items = List.of(
                new AnsiblePbApiRequest("ok",
                        "- name: ok play\n  hosts: all\n  tasks:\n    - name: t1\n      debug: msg=ok",
                        false,
                        null),
                new AnsiblePbApiRequest("bad", "garbage: yaml: [broken", false, null));

        AnsiblePbService.BatchResult br = service.summarizeBatch(items);
        assertNotNull(br.results().getFirst());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
    }

    /** 中文说明：批量条数超限 BATCH_TOO_LARGE。 */
    @Test
    void testBatchTooLarge() {
        List<AnsiblePbApiRequest> items = new ArrayList<>();
        for (int i = 0; i < AnsiblePbLimits.MAX_BATCH_ITEMS + 1; i++) {
            items.add(new AnsiblePbApiRequest("p" + i,
                    "- name: play\n  hosts: all\n  tasks:\n    - name: t\n      debug: msg=1",
                    false,
                    null));
        }
        AnsiblePbException ex = assertThrows(AnsiblePbException.class,
                () -> service.summarizeBatch(items));
        assertEquals(AnsiblePbException.ErrorCode.BATCH_TOO_LARGE, ex.getErrorCode());
    }

    /** 中文说明：play 数超 MAX_PLAYS_PER_BOOK 抛 TOO_MANY_PLAYS。 */
    @Test
    void testTooManyPlaysRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < AnsiblePbLimits.MAX_PLAYS_PER_BOOK + 1; i++) {
            sb.append("- name: play").append(i).append("\n");
            sb.append("  hosts: all\n");
            sb.append("  tasks:\n");
            sb.append("    - name: t\n");
            sb.append("      debug: msg=1\n");
        }
        AnsiblePbException ex = assertThrows(AnsiblePbException.class,
                () -> service.summarize("big", sb.toString(), null, false));
        assertEquals(AnsiblePbException.ErrorCode.TOO_MANY_PLAYS, ex.getErrorCode());
    }

    /** 中文说明：include 深度超 MAX_INCLUDE_DEPTH 记录 INCLUDE_DEPTH_EXCEEDED。 */
    @Test
    void testIncludeDepthExceeded() {
        String playbook = """
                - name: Test depth
                  hosts: all
                  tasks:
                    - name: Include level 1
                      include_tasks: level1.yml
                """;

        List<AnsiblePbApiRequest.IncludedFile> included = new ArrayList<>();
        for (int i = 1; i <= AnsiblePbLimits.MAX_INCLUDE_DEPTH + 1; i++) {
            int next = i + 1;
            String levelContent = String.format("""
                    - name: Include level %d
                      include_tasks: level%d.yml
                    """, next, next);
            included.add(new AnsiblePbApiRequest.IncludedFile(
                    "level" + i + ".yml", levelContent));
        }

        AnsiblePbService.SummaryResult r = service.summarize("depth", playbook, included, false);

        assertFalse(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "INCLUDE_DEPTH_EXCEEDED".equals(d.code()) && "ERROR".equals(d.severity())));
    }

    /** 中文说明：failOnError=true 时若存在 ERROR 级别诊断则抛异常。 */
    @Test
    void testFailOnErrorBlocks() {
        String playbook = """
                - name: Test failOnError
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

        assertThrows(AnsiblePbException.class,
                () -> service.summarize("fail", playbook, included, true));
    }

    /** 中文说明：failOnError=false 时即使有 ERROR 诊断也不抛异常，success=false。 */
    @Test
    void testFailOnErrorFalseContinues() {
        String playbook = """
                - name: Test failOnError false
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

        AnsiblePbService.SummaryResult r = service.summarize("continue", playbook, included, false);
        assertFalse(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "INCLUDE_LOOP".equals(d.code())));
    }

    /** 中文说明：空 playbook 抛 INVALID_YAML。 */
    @Test
    void testEmptyPlaybookRejected() {
        AnsiblePbException ex = assertThrows(AnsiblePbException.class,
                () -> service.summarize("empty", "", null, false));
        assertEquals(AnsiblePbException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    /** 中文说明：null playbook 抛 INVALID_YAML。 */
    @Test
    void testNullPlaybookRejected() {
        AnsiblePbException ex = assertThrows(AnsiblePbException.class,
                () -> service.summarize("null", null, null, false));
        assertEquals(AnsiblePbException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    /** 中文说明：include 缺失文件记录 INCLUDE_MISSING WARNING。 */
    @Test
    void testIncludeMissingWarning() {
        String playbook = """
                - name: Test missing
                  hosts: all
                  tasks:
                    - name: Include missing
                      include_tasks: missing.yml
                """;

        AnsiblePbService.SummaryResult r = service.summarize("missing", playbook, null, false);

        assertTrue(r.success());
        assertTrue(r.diagnostics().stream().anyMatch(d ->
                "INCLUDE_MISSING".equals(d.code()) && "WARNING".equals(d.severity())));
    }

    /** 中文说明：批量 null item 记录为失败。 */
    @Test
    void testBatchNullItem() {
        List<AnsiblePbApiRequest> items = new ArrayList<>();
        items.add(null);
        items.add(new AnsiblePbApiRequest("ok",
                "- name: ok\n  hosts: all\n  tasks:\n    - name: t\n      debug: msg=1",
                false, null));

        AnsiblePbService.BatchResult br = service.summarizeBatch(items);
        assertNull(br.results().getFirst());
        assertNotNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(0, br.partialFailures().getFirst().index());
    }
}
