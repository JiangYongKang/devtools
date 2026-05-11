package com.devtools.markdown.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.markdown.MarkdownException;
import com.devtools.markdown.MarkdownPreviewRequest;
import com.devtools.markdown.MarkdownPreviewResult;
import com.devtools.markdown.MarkdownService;

class MarkdownServiceTest {

    private MarkdownService service;

    @BeforeEach
    void setUp() {
        service = new MarkdownService();
    }

    @Test
    void testPreviewMainPath() {
        String markdown = """
                # Test Title

                This is **bold** and *italic* text.

                ## Section

                - Item 1
                - Item 2
                - Item 3

                | Col A | Col B |
                |-------|-------|
                | 1     | 2     |
                | 3     | 4     |

                ```java
                public class Hello { }
                ```

                [Link](https://example.com)
                """;

        MarkdownPreviewRequest request = new MarkdownPreviewRequest(markdown, null);
        MarkdownPreviewResult result = service.preview(request);

        assertNotNull(result);
        assertEquals("GFM-SAFE-1.0", result.securityPolicyVersion());
        assertTrue(result.sourceLength() > 0);
        assertTrue(result.renderedLength() > 0);
        assertNotNull(result.sourceSummary());
        assertTrue(result.sourceSummary().length() <= 83);

        String html = result.previewHtml();
        assertTrue(html.contains("<h1>"), "Should contain h1 heading");
        assertTrue(html.contains("<strong>"), "Should contain strong tag for bold");
        assertTrue(html.contains("<em>"), "Should contain em tag for italic");
        assertTrue(html.contains("<ul>"), "Should contain ul for list");
        assertTrue(html.contains("<table>"), "Should contain table");
        assertTrue(html.contains("<pre>"), "Should contain pre for code block");
        assertTrue(html.contains("<a"), "Should contain anchor tag");
        assertTrue(html.contains("href=\"https://example.com\""), "Should contain link href");
        assertTrue(html.contains(">Link<"), "Should contain link text");
        assertTrue(result.sanitizationNotes().isEmpty(), "Should have no sanitization notes for safe input");
    }

    @Test
    void testXssSanitization() {
        String malicious = """
                # Safe Title

                <script>alert('xss')</script>

                <img src="javascript:alert('xss')" onerror="alert('xss')">

                [Bad Link](javascript:alert('xss'))

                <iframe src="http://evil.com"></iframe>
                """;

        MarkdownPreviewRequest request = new MarkdownPreviewRequest(malicious, null);
        MarkdownPreviewResult result = service.preview(request);

        assertNotNull(result);
        String html = result.previewHtml();

        assertFalse(html.contains("<script"), "Script tags should be sanitized");
        assertFalse(html.contains("javascript:"), "javascript: protocol should be blocked");
        assertFalse(html.contains("onerror"), "Event handlers should be removed");
        assertFalse(html.contains("<iframe"), "Iframe should be sanitized");

        assertFalse(html.contains("alert('xss')"), "Malicious script content should not appear");

        assertNotNull(result.sanitizationNotes());
        assertTrue(
                result.sanitizationNotes().contains("SCRIPT_TAG_BLOCKED") ||
                result.sanitizationNotes().contains("EVENT_ATTRIBUTES_REMOVED") ||
                result.sanitizationNotes().contains("EMBED_TAGS_BLOCKED"),
                "Should have sanitization notes: " + result.sanitizationNotes()
        );
    }

    @Test
    void testErrorBranches() {
        MarkdownException e1 = assertThrows(MarkdownException.class,
                () -> service.preview(new MarkdownPreviewRequest(null, null)));
        assertEquals("NULL_INPUT", e1.getErrorCode());

        MarkdownException e2 = assertThrows(MarkdownException.class,
                () -> service.preview(new MarkdownPreviewRequest("   ", null)));
        assertEquals("SOURCE_EMPTY", e2.getErrorCode());

        StringBuilder largeSource = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            largeSource.append("x".repeat(1024));
        }
        largeSource.append("x");
        MarkdownException e3 = assertThrows(MarkdownException.class,
                () -> service.preview(new MarkdownPreviewRequest(largeSource.toString(), null)));
        assertEquals("SOURCE_TOO_LARGE", e3.getErrorCode());
    }
}
