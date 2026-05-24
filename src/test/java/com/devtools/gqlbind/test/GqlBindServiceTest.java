package com.devtools.gqlbind.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.gqlbind.GqlBindException;
import com.devtools.gqlbind.GqlBindService;

/**
 * GraphQL 变量绑定服务核心单测。
 * 覆盖：变量绑定成功、未使用变量警告、未定义变量阻断、fragment 作用域、重复 operation、parse 失败、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与任务 030 查询排版、109 OpenAPI 差异在注释中重申，不得跨包调用。
 */
class GqlBindServiceTest {

    private final GqlBindService service = new GqlBindService();

    /** 中文说明：变量绑定成功场景——所有定义的变量均被引用，无未使用/未定义。 */
    @Test
    void testVariableBindingSuccess() {
        String doc = "query GetUser($id: ID!, $name: String) {\n"
                + "  user(id: $id, name: $name) {\n"
                + "    id\n"
                + "    name\n"
                + "  }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc1", doc, false);
        assertTrue(r.success());
        assertEquals(1, r.operationCount());
        assertTrue(r.operationBindings().containsKey("GetUser"));
        assertEquals(2, r.operationBindings().get("GetUser").variableCount());
        assertEquals(2, r.operationBindings().get("GetUser").referencedCount());
        assertTrue(r.unusedVariables().isEmpty());
        assertTrue(r.undefinedVariables().isEmpty());
    }

    /** 中文说明：未使用变量警告——定义的变量未被引用，触发 WARNING 级别诊断。 */
    @Test
    void testUnusedVariableWarning() {
        String doc = "query GetUser($id: ID!, $unused: String) {\n"
                + "  user(id: $id) {\n"
                + "    id\n"
                + "  }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc2", doc, false);
        assertTrue(r.success());
        assertEquals(1, r.unusedVariables().size());
        assertEquals("unused", r.unusedVariables().get(0).variableName());
        assertEquals("WARNING", r.unusedVariables().get(0).severity());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "UNUSED_VARIABLE".equals(d.code())));
    }

    /** 中文说明：未定义变量阻断——引用未定义的变量，触发 ERROR 级别诊断。 */
    @Test
    void testUndefinedVariableDetected() {
        String doc = "query GetUser($id: ID!) {\n"
                + "  user(id: $id, name: $undefined) {\n"
                + "    id\n"
                + "  }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc3", doc, false);
        assertFalse(r.success());
        assertEquals(1, r.undefinedVariables().size());
        assertEquals("undefined", r.undefinedVariables().get(0).variableName());
        assertEquals("ERROR", r.undefinedVariables().get(0).severity());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "UNDEFINED_VARIABLE".equals(d.code())));
    }

    /** 中文说明：failOnUndefined=true 时未定义变量抛异常。 */
    @Test
    void testFailOnUndefinedThrows() {
        String doc = "query GetUser($id: ID!) {\n"
                + "  user(id: $undefined) {\n"
                + "    id\n"
                + "  }\n"
                + "}";
        assertThrows(GqlBindException.class,
                () -> service.analyze("doc3b", doc, true));
    }

    /** 中文说明：fragment 内变量引用——须标记 FRAGMENT 作用域，不静默提升。 */
    @Test
    void testFragmentVariableScope() {
        String doc = "query GetUser($id: ID!, $name: String) {\n"
                + "  user(id: $id) {\n"
                + "    ...UserFields\n"
                + "  }\n"
                + "}\n"
                + "fragment UserFields on User {\n"
                + "  name @include(if: $name)\n"
                + "  email\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc4", doc, false);
        assertTrue(r.success());
        assertEquals(1, r.fragmentCount());
        assertTrue(r.operationBindings().get("GetUser").variableBindings().stream()
                .anyMatch(vb -> "name".equals(vb.variableName()) && vb.isReferenced()));
    }

    /** 中文说明：fragment 内引用未定义变量——触发未定义变量诊断。 */
    @Test
    void testFragmentUndefinedVariable() {
        String doc = "query GetUser($id: ID!) {\n"
                + "  user(id: $id) {\n"
                + "    ...UserFields\n"
                + "  }\n"
                + "}\n"
                + "fragment UserFields on User {\n"
                + "  name @include(if: $undefinedInFragment)\n"
                + "  email\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc5", doc, false);
        assertFalse(r.success());
        assertEquals(1, r.undefinedVariables().size());
        assertEquals("undefinedInFragment", r.undefinedVariables().get(0).variableName());
        assertEquals("FRAGMENT", r.undefinedVariables().get(0).scopeKind());
    }

    /** 中文说明：重复 operation 名——触发重复名冲突 ERROR。 */
    @Test
    void testDuplicateOperationDetected() {
        String doc = "query GetUser($id: ID!) {\n"
                + "  user(id: $id) { id }\n"
                + "}\n"
                + "query GetUser($name: String) {\n"
                + "  user(name: $name) { name }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc6", doc, false);
        assertFalse(r.success());
        assertEquals(1, r.duplicateOperations().size());
        assertEquals("GetUser", r.duplicateOperations().get(0).operationName());
        assertEquals("ERROR", r.duplicateOperations().get(0).severity());
        assertTrue(r.diagnostics().stream().anyMatch(d -> "DUPLICATE_OPERATION".equals(d.code())));
    }

    /** 中文说明：空文档抛 INVALID_FORMAT。 */
    @Test
    void testEmptyDocument() {
        assertThrows(GqlBindException.class,
                () -> service.analyze("doc7", "", false));
    }

    /** 中文说明：null 文档抛 INVALID_FORMAT。 */
    @Test
    void testNullDocument() {
        assertThrows(GqlBindException.class,
                () -> service.analyze("doc8", null, false));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<com.devtools.gqlbind.GqlBindApiRequest> items = List.of(
                new com.devtools.gqlbind.GqlBindApiRequest("ok",
                        "query GetUser($id: ID!) { user(id: $id) { id } }",
                        false),
                new com.devtools.gqlbind.GqlBindApiRequest("bad", "", false));
        GqlBindService.BatchResult br = service.analyzeBatch(items);
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
    }

    /** 中文说明：批量条数超限 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<com.devtools.gqlbind.GqlBindApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new com.devtools.gqlbind.GqlBindApiRequest("p" + i,
                    "{ __typename }",
                    false));
        }
        assertThrows(GqlBindException.class, () -> service.analyzeBatch(items));
    }

    /** 中文说明：有默认值的变量未使用——仅出 WARNING，不阻断。 */
    @Test
    void testDefaultValueUnusedWarning() {
        String doc = "query GetUser($id: ID!, $optional: String = \"default\") {\n"
                + "  user(id: $id) {\n"
                + "    id\n"
                + "  }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc9", doc, false);
        assertTrue(r.success());
        assertEquals(1, r.unusedVariables().size());
        assertEquals("optional", r.unusedVariables().get(0).variableName());
        assertEquals("WARNING", r.unusedVariables().get(0).severity());
        assertTrue(r.unusedVariables().get(0).message().contains("has default value"));
    }

    /** 中文说明：多 operation 并行校验——每个 operation 独立判定变量作用域。 */
    @Test
    void testMultiOperationParallelCheck() {
        String doc = "query GetUser($id: ID!) {\n"
                + "  user(id: $id) { id }\n"
                + "}\n"
                + "mutation UpdateUser($input: UserInput!) {\n"
                + "  updateUser(input: $input) { id }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc10", doc, false);
        assertTrue(r.success());
        assertEquals(2, r.operationCount());
        assertTrue(r.operationBindings().containsKey("GetUser"));
        assertTrue(r.operationBindings().containsKey("UpdateUser"));
    }

    /** 中文说明：匿名 operation——自动命名为 Anonymous，变量绑定正常工作。 */
    @Test
    void testAnonymousOperation() {
        String doc = "query ($id: ID!) {\n"
                + "  user(id: $id) { id }\n"
                + "}";
        GqlBindService.AnalysisResult r = service.analyze("doc11", doc, false);
        assertTrue(r.success());
        assertEquals(1, r.operationCount());
        assertTrue(r.operationBindings().containsKey("Anonymous"));
    }
}
