package com.devtools.mailtemplate.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.mailtemplate.MailTemplateConfig;
import com.devtools.mailtemplate.MailTemplateException;
import com.devtools.mailtemplate.MailTemplateRenderer;
import com.devtools.mailtemplate.MailTemplateRequest;
import com.devtools.mailtemplate.MailTemplateResult;

class MailTemplateServiceCoreTest {

    private MailTemplateRenderer renderer;

    @BeforeEach
    void setUp() {
        renderer = new MailTemplateRenderer();
    }

    @Test
    void testSuccess_HtmlOnly() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "Alice");
        vars.put("isPremium", true);

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-001")
                .templateHtml("<p>Hello, {{ name }}! {% if isPremium %}Welcome premium user{% endif %}</p>")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertNotNull(result);
        assertEquals("test-001", result.templateId());
        assertTrue(result.renderedHtml().contains("Alice"));
        assertTrue(result.renderedHtml().contains("Welcome premium user"));
        assertNull(result.renderedText());
    }

    @Test
    void testSuccess_DualTrack() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("name", "Bob");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-002")
                .templateHtml("<h1>{{ name }}</h1>")
                .templateText("Hello {{ name }}!")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertNotNull(result);
        assertTrue(result.renderedHtml().contains("Bob"));
        assertTrue(result.renderedText().contains("Bob"));
    }

    @Test
    void testSuccess_ConditionalFalse() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("showBonus", false);

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-003")
                .templateHtml("A{% if showBonus %}B{% else %}C{% endif %}D")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertEquals("ACD", result.renderedHtml());
    }

    @Test
    void testSuccess_PluralBranches() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("itemCount", 3);

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-004")
                .templateHtml("{% plural itemCount %}{% case zero %}No items{% case one %}One item{% case other %}{{ itemCount }} items{% endplural %}")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertTrue(result.renderedHtml().contains("3 items"));
    }

    @Test
    void testError_MissingVariable() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("other", "value");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-005")
                .templateHtml("Hello {{ username }}!")
                .variables(vars)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("MISSING_VARIABLE", ex.getErrorCode());
        assertNotNull(ex.getOffset());
        assertNotNull(ex.getBlockId());
    }

    @Test
    void testError_TypeMismatch() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("count", "not-a-number");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-006")
                .templateHtml("{% plural count %}{% case one %}1{% endplural %}")
                .variables(vars)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("TYPE_MISMATCH", ex.getErrorCode());
    }

    @Test
    void testError_SyntaxError() {
        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-007")
                .templateHtml("{% if x %}Missing endif")
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testSuccess_HtmlEscape() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("unsafe", "<script>alert(1)</script>");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-008")
                .templateHtml("Value: {{ unsafe }}")
                .variables(vars)
                .escapeStrategy(MailTemplateRequest.EscapeStrategy.ESCAPE)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertTrue(result.renderedHtml().contains("&lt;script&gt;"));
        assertFalse(result.renderedHtml().contains("<script>"));
    }

    @Test
    void testError_RejectStrategy() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("unsafe", "<html>");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-009")
                .templateHtml("Value: {{ unsafe }}")
                .variables(vars)
                .escapeStrategy(MailTemplateRequest.EscapeStrategy.REJECT)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("UNSAFE_CONTENT", ex.getErrorCode());
    }

    @Test
    void testSuccess_PreviewModeMasking() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("userPassword", "secret123");
        vars.put("name", "TestUser");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-010")
                .templateHtml("User: {{ name }}, Pass: {{ userPassword }}")
                .variables(vars)
                .mode(MailTemplateRequest.RenderMode.PREVIEW)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertTrue(result.watermarks().contains(MailTemplateConfig.PREVIEW_WATERMARK));
        assertTrue(result.maskedFields().contains("userPassword"));
        assertTrue(result.renderedHtml().contains("****"));
    }

    @Test
    void testError_EmptyTemplate() {
        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-011")
                .templateHtml("")
                .templateText("")
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("EMPTY_TEMPLATE", ex.getErrorCode());
    }

    @Test
    void testError_NullInput() {
        assertThrows(MailTemplateException.class, () -> renderer.render(null));
    }

    @Test
    void testError_NullTemplateId() {
        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId(null)
                .templateHtml("test")
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testSuccess_TextOnly() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("msg", "Hello\nWorld");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-012")
                .templateText("Message: {{ msg }}")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertNotNull(result.renderedText());
        assertNull(result.renderedHtml());
        assertTrue(result.outputBytesText() > 0);
    }

    @Test
    void testError_UrlNotAllowed() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("link", "https://evil.example.com/malware.exe");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-013")
                .templateHtml("Click: <a href=\"{{ link }}\">here</a>")
                .variables(vars)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("URL_NOT_ALLOWED", ex.getErrorCode());
    }

    @Test
    void testSuccess_UrlAllowed() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("link", "https://cdn.example.com/image.png");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-014")
                .templateHtml("Image: <img src=\"{{ link }}\"/>")
                .variables(vars)
                .build();

        MailTemplateResult result = renderer.render(request);

        assertTrue(result.urlsAllowed().contains("https://cdn.example.com/image.png"));
    }

    @Test
    void testError_TooManyVariables() {
        Map<String, Object> vars = new HashMap<>();
        for (int i = 0; i < MailTemplateConfig.MAX_VARIABLES + 10; i++) {
            vars.put("var" + i, "value" + i);
        }

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-015")
                .templateHtml("test")
                .variables(vars)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("TOO_MANY_VARIABLES", ex.getErrorCode());
    }

    @Test
    void testSuccess_CancellationInterrupt() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("x", "test");
        Semaphore cancelSignal = new Semaphore(1);

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-016")
                .templateHtml("Value: {{ x }}")
                .variables(vars)
                .cancellationSignal(cancelSignal)
                .build();

        MailTemplateException ex = assertThrows(MailTemplateException.class, () -> renderer.render(request));
        assertEquals("CANCELLED", ex.getErrorCode());
    }

    @Test
    void testSuccess_ExplicitMaskFields() {
        Map<String, Object> vars = new HashMap<>();
        vars.put("email", "user@example.com");
        vars.put("name", "Test");

        MailTemplateRequest request = MailTemplateRequest.builder()
                .templateId("test-017")
                .templateHtml("Email: {{ email }}, Name: {{ name }}")
                .variables(vars)
                .maskFields(Set.of("email"))
                .build();

        MailTemplateResult result = renderer.render(request);

        assertTrue(result.maskedFields().contains("email"));
        assertFalse(result.maskedFields().contains("name"));
    }
}
