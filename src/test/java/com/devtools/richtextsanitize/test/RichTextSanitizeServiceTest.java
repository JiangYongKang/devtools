package com.devtools.richtextsanitize.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.richtextsanitize.RichTextSanitizeException;
import com.devtools.richtextsanitize.RichTextSanitizeLimits;
import com.devtools.richtextsanitize.RichTextSanitizeService;
import com.devtools.richtextsanitize.RichTextSanitizeApiResponse;

/**
 * 富文本消毒服务核心单测。
 * 覆盖：安全通过、脚本 witness、嵌套超限、未知标签、策略冲突、批量部分失败。
 * 禁止使用 @DisplayName。
 */
class RichTextSanitizeServiceTest {

    private final RichTextSanitizeService service = new RichTextSanitizeService();

    /** 中文说明：安全通过——合法富文本完全通过，strippedCount=0。 */
    @Test
    void testSafePassThrough() {
        String html = "<p>Hello <strong>World</strong></p>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc1", html, false, false);
        assertTrue(r.success());
        assertEquals(0, r.strippedCount());
        assertEquals("Hello World", r.summary());
        assertTrue(r.sanitizedHtml().contains("<p>"));
        assertTrue(r.sanitizedHtml().contains("<strong>"));
    }

    /** 中文说明：脚本 witness——script 标签被剥离，记录 HIGH 级别 witness。 */
    @Test
    void testScriptTagStripped() {
        String html = "<p>Safe</p><script>alert('xss')</script>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc2", html, false, false);
        assertTrue(r.success());
        assertTrue(r.strippedCount() > 0);
        boolean hasScriptWitness = r.witnesses().stream()
                .anyMatch(w -> "DANGEROUS_TAG".equals(w.type())
                        && "script".equals(w.tagName())
                        && "HIGH".equals(w.severity()));
        assertTrue(hasScriptWitness);
        assertFalse(r.sanitizedHtml().contains("<script>"));
    }

    /** 中文说明：危险属性——onclick 事件处理器被剥离，记录 DANGEROUS_ATTR witness。 */
    @Test
    void testDangerousAttributeStripped() {
        String html = "<p onclick=\"alert('xss')\">Click me</p>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc3", html, false, false);
        assertTrue(r.success());
        assertTrue(r.strippedCount() > 0);
        boolean hasOnclickWitness = r.witnesses().stream()
                .anyMatch(w -> "DANGEROUS_ATTR".equals(w.type()) && "onclick".equals(w.attrName()));
        assertTrue(hasOnclickWitness);
        assertFalse(r.sanitizedHtml().contains("onclick"));
    }

    /** 中文说明：不安全 URL——javascript: 协议 href 被剥离，记录 UNSAFE_URL witness。 */
    @Test
    void testUnsafeUrlStripped() {
        String html = "<a href=\"javascript:alert('xss')\">Link</a>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc4", html, false, false);
        assertTrue(r.success());
        assertTrue(r.strippedCount() > 0);
        boolean hasUnsafeUrlWitness = r.witnesses().stream()
                .anyMatch(w -> "UNSAFE_URL".equals(w.type()));
        assertTrue(hasUnsafeUrlWitness);
        assertFalse(r.sanitizedHtml().contains("javascript:"));
    }

    /** 中文说明：安全 URL——https 协议链接保留，不触发剥离。 */
    @Test
    void testSafeUrlPreserved() {
        String html = "<a href=\"https://example.com\">Safe Link</a>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc5", html, false, false);
        assertTrue(r.success());
        assertEquals(0, r.strippedCount());
        assertTrue(r.sanitizedHtml().contains("https://example.com"));
    }

    /** 中文说明：嵌套超限——深度超过 MAX_NESTING_DEPTH，从超限节点开始剥离。 */
    @Test
    void testNestingOverflowStripped() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < RichTextSanitizeLimits.MAX_NESTING_DEPTH + 5; i++) {
            sb.append("<div>");
        }
        sb.append("Deep content");
        for (int i = 0; i < RichTextSanitizeLimits.MAX_NESTING_DEPTH + 5; i++) {
            sb.append("</div>");
        }
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc6", sb.toString(), false, false);
        assertTrue(r.success());
        assertTrue(r.strippedCount() > 0);
        boolean hasNestingWitness = r.witnesses().stream()
                .anyMatch(w -> "NESTING_OVERFLOW".equals(w.type()));
        assertTrue(hasNestingWitness);
    }

    /** 中文说明：嵌套超限整文拒绝——failOnNestedDepth=true 时抛出 NESTING_BLOCKED。 */
    @Test
    void testNestingBlocked() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < RichTextSanitizeLimits.MAX_NESTING_DEPTH + 5; i++) {
            sb.append("<div>");
        }
        sb.append("Deep content");
        for (int i = 0; i < RichTextSanitizeLimits.MAX_NESTING_DEPTH + 5; i++) {
            sb.append("</div>");
        }
        assertThrows(RichTextSanitizeException.class,
                () -> service.sanitize("doc7", sb.toString(), false, true));
    }

    /** 中文说明：未知标签剥离——custom-tag 不在白名单中，被剥离并记录。 */
    @Test
    void testUnknownTagStripped() {
        String html = "<p>Hello</p><custom-tag>Bad</custom-tag>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc8", html, false, false);
        assertTrue(r.success());
        assertTrue(r.strippedCount() > 0);
        assertTrue(r.unknownTags().contains("custom-tag"));
        assertFalse(r.sanitizedHtml().contains("custom-tag"));
    }

    /** 中文说明：未知标签整文拒绝——failOnUnknownTag=true 时抛出 UNKNOWN_TAG_BLOCKED。 */
    @Test
    void testUnknownTagBlocked() {
        String html = "<p>Hello</p><custom-tag>Bad</custom-tag>";
        assertThrows(RichTextSanitizeException.class,
                () -> service.sanitize("doc9", html, true, false));
    }

    /** 中文说明：策略版本冲突——请求版本与服务端不一致抛出 VERSION_MISMATCH。 */
    @Test
    void testPolicyVersionMismatch() {
        assertThrows(RichTextSanitizeException.class,
                () -> service.validatePolicyVersion("wrong-version-v999"));
    }

    /** 中文说明：策略版本正确——相同版本号不抛异常。 */
    @Test
    void testPolicyVersionMatch() {
        assertDoesNotThrow(() -> service.validatePolicyVersion(RichTextSanitizeLimits.POLICY_VERSION));
        assertDoesNotThrow(() -> service.validatePolicyVersion(null));
        assertDoesNotThrow(() -> service.validatePolicyVersion(""));
    }

    /** 中文说明：批量部分失败——一条成功一条失败，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<com.devtools.richtextsanitize.RichTextSanitizeApiRequest> items = List.of(
                new com.devtools.richtextsanitize.RichTextSanitizeApiRequest(
                        "ok", "<p>Safe</p>", null, false, false),
                new com.devtools.richtextsanitize.RichTextSanitizeApiRequest(
                        "bad", "<p>Hello</p><unknown></unknown>", null, true, false));
        RichTextSanitizeService.BatchResult br = service.sanitizeBatch(items);
        assertNotNull(br.results().getFirst());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
        assertEquals("UNKNOWN_TAG_BLOCKED", br.partialFailures().getFirst().errorCode());
    }

    /** 中文说明：批量条数超限——超过 MAX_BATCH_ITEMS 抛出 SIZE_REJECTED。 */
    @Test
    void testBatchTooLarge() {
        List<com.devtools.richtextsanitize.RichTextSanitizeApiRequest> items = java.util.Collections.nCopies(
                RichTextSanitizeLimits.MAX_BATCH_ITEMS + 1,
                new com.devtools.richtextsanitize.RichTextSanitizeApiRequest("d", "<p></p>", null, false, false));
        assertThrows(RichTextSanitizeException.class, () -> service.sanitizeBatch(items));
    }

    /** 中文说明：空 HTML 输入——返回空结果，不抛异常。 */
    @Test
    void testEmptyHtml() {
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc10", "", false, false);
        assertTrue(r.success());
        assertEquals(0, r.strippedCount());
        assertEquals("", r.summary());
    }

    /** 中文说明：null HTML 输入——抛出 INVALID_FORMAT。 */
    @Test
    void testNullHtml() {
        assertThrows(RichTextSanitizeException.class,
                () -> service.sanitize("doc11", null, false, false));
    }

    /** 中文说明：iframe 危险标签被剥离——记录 HIGH 级别 witness。 */
    @Test
    void testIframeStripped() {
        String html = "<p>Text</p><iframe src=\"evil.html\"></iframe>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc12", html, false, false);
        assertTrue(r.success());
        boolean hasIframeWitness = r.witnesses().stream()
                .anyMatch(w -> "DANGEROUS_TAG".equals(w.type()) && "iframe".equals(w.tagName()));
        assertTrue(hasIframeWitness);
        assertFalse(r.sanitizedHtml().contains("<iframe>"));
    }

    /** 中文说明：纯文本摘要生成——HTML 标签被剥离，保留纯文本内容。 */
    @Test
    void testSummaryGeneration() {
        String html = "<h1>Title</h1><p>Paragraph 1</p><p>Paragraph 2</p>";
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc13", html, false, false);
        assertTrue(r.summary().contains("Title"));
        assertTrue(r.summary().contains("Paragraph 1"));
        assertTrue(r.summary().contains("Paragraph 2"));
        assertFalse(r.summary().contains("<h1>"));
        assertFalse(r.summary().contains("<p>"));
    }

    /** 中文说明：长摘要截断——超过 MAX_SUMMARY_LENGTH 时末尾加 ... */
    @Test
    void testLongSummaryTruncated() {
        StringBuilder sb = new StringBuilder();
        sb.append("<p>");
        for (int i = 0; i < RichTextSanitizeLimits.MAX_SUMMARY_LENGTH + 100; i++) {
            sb.append("x");
        }
        sb.append("</p>");
        RichTextSanitizeService.SanitizeResult r = service.sanitize("doc14", sb.toString(), false, false);
        assertTrue(r.summary().endsWith("..."));
        assertTrue(r.summary().length() <= RichTextSanitizeLimits.MAX_SUMMARY_LENGTH);
    }
}
