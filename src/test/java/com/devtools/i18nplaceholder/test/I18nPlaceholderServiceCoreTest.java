package com.devtools.i18nplaceholder.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.i18nplaceholder.DiagnosticItem;
import com.devtools.i18nplaceholder.I18nPlaceholderException;
import com.devtools.i18nplaceholder.I18nPlaceholderPolicy;
import com.devtools.i18nplaceholder.I18nPlaceholderRequest;
import com.devtools.i18nplaceholder.I18nPlaceholderResult;
import com.devtools.i18nplaceholder.I18nPlaceholderService;
import com.devtools.i18nplaceholder.I18nPlaceholderSnapshot;

class I18nPlaceholderServiceCoreTest {

    private I18nPlaceholderService service;

    @BeforeEach
    void setUp() {
        service = new I18nPlaceholderService();
    }

    @Test
    void testSuccess_SimplePlaceholder() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "greeting", "Hello, {name}!");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("greeting"),
                Map.of("greeting", Map.of("name", "Alice")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("", result.effectiveLocale());
        assertEquals("Hello, Alice!", result.resolvedMessages().get("greeting"));
        assertTrue(result.missingKeys().isEmpty());
    }

    @Test
    void testSuccess_PluralSelector_One() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "item.count",
                "{count, plural, one {# item} other {# items}}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("item.count"),
                Map.of("item.count", Map.of("count", 1)),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("1 item", result.resolvedMessages().get("item.count"));
    }

    @Test
    void testSuccess_PluralSelector_Other() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "item.count",
                "{count, plural, one {# item} other {# items}}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("item.count"),
                Map.of("item.count", Map.of("count", 5)),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("5 items", result.resolvedMessages().get("item.count"));
    }

    @Test
    void testSuccess_GenderSelector_Male() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "user.action",
                "{gender, gender, male {He did it} female {She did it} other {They did it}}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("user.action"),
                Map.of("user.action", Map.of("gender", "male")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("He did it", result.resolvedMessages().get("user.action"));
    }

    @Test
    void testSuccess_GenderSelector_Female() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "user.action",
                "{gender, gender, male {He did it} female {She did it} other {They did it}}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("user.action"),
                Map.of("user.action", Map.of("gender", "female")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("She did it", result.resolvedMessages().get("user.action"));
    }

    @Test
    void testSuccess_FallbackChain() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("zh-CN", "greeting", "你好，{name}！");
        snapshot.addMessage("", "fallback.msg", "Root fallback");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "zh-CN",
                List.of("greeting", "fallback.msg"),
                Map.of(
                        "greeting", Map.of("name", "张三"),
                        "fallback.msg", Map.of()
                ),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("你好，张三！", result.resolvedMessages().get("greeting"));
        assertEquals("Root fallback", result.resolvedMessages().get("fallback.msg"));
    }

    @Test
    void testSuccess_ParentLocaleFallback() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("zh", "greeting", "你好，{name}！");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "zh-CN",
                List.of("greeting"),
                Map.of("greeting", Map.of("name", "张三")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("你好，张三！", result.resolvedMessages().get("greeting"));
    }

    @Test
    void testSuccess_MessageReference() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "app.name", "MyApp");
        snapshot.addMessage("en", "welcome", "Welcome to {@app.name}, {user}!");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("welcome"),
                Map.of("welcome", Map.of("user", "Bob")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals("Welcome to MyApp, Bob!", result.resolvedMessages().get("welcome"));
    }

    @Test
    void testError_MissingKey() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "existing", "I exist");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("missing.key", "existing"),
                Map.of(
                        "missing.key", Map.of(),
                        "existing", Map.of()
                ),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertFalse(result.success());
        assertEquals(1, result.missingKeys().size());
        assertEquals("missing.key", result.missingKeys().get(0));
        assertEquals("I exist", result.resolvedMessages().get("existing"));

        boolean hasMissingKeyError = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_MISSING_KEY.equals(d.code()));
        assertTrue(hasMissingKeyError);
    }

    @Test
    void testError_MissingArgument() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "greeting", "Hello, {name}!");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("greeting"),
                Map.of("greeting", Map.of()),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertFalse(result.success());
        boolean hasMissingArg = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_MISSING_ARGUMENT.equals(d.code()));
        assertTrue(hasMissingArg);
    }

    @Test
    void testWarning_ExtraArgument() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "greeting", "Hello, {name}!");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("greeting"),
                Map.of("greeting", Map.of("name", "Alice", "extra", "ignored")),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        assertEquals(1, result.extraArguments().size());
        assertEquals("greeting.extra", result.extraArguments().get(0));
    }

    @Test
    void testError_CircularReference() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "key.a", "A refers to {@key.b}");
        snapshot.addMessage("en", "key.b", "B refers to {@key.a}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("key.a"),
                Map.of("key.a", Map.of()),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertFalse(result.success());
        boolean hasCircular = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_CIRCULAR_REFERENCE.equals(d.code()));
        assertTrue(hasCircular);
    }

    @Test
    void testError_SyntaxError_InvalidSelector() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "bad", "{x, unknown, one {a} other {b}}");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("bad"),
                Map.of("bad", Map.of("x", 1)),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertFalse(result.success());
        boolean hasSyntaxError = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR.equals(d.code()));
        assertTrue(hasSyntaxError);
    }

    @Test
    void testError_BatchTooLarge() {
        I18nPlaceholderService smallBatchService = new I18nPlaceholderService(
                new I18nPlaceholderPolicy(2, 10000, 10, 1000)
        );
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("k1", "k2", "k3"),
                Map.of(),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderException ex = assertThrows(I18nPlaceholderException.class,
                () -> smallBatchService.resolve(request));
        assertEquals(I18nPlaceholderPolicy.ERROR_CODE_BATCH_TOO_LARGE, ex.getErrorCode());
    }

    @Test
    void testError_NestingTooDeep() {
        I18nPlaceholderService shallowService = new I18nPlaceholderService(
                new I18nPlaceholderPolicy(100, 10000, 2, 1000)
        );
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "l1", "Level 1: {@l2}");
        snapshot.addMessage("en", "l2", "Level 2: {@l3}");
        snapshot.addMessage("en", "l3", "Level 3");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("l1"),
                Map.of("l1", Map.of()),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = shallowService.resolve(request);
        assertFalse(result.success());
        boolean hasNestingError = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_NESTING_TOO_DEEP.equals(d.code()));
        assertTrue(hasNestingError);
    }

    @Test
    void testWarning_EmptyLocale() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("", "msg", "Root message");

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "",
                List.of("msg"),
                Map.of("msg", Map.of()),
                snapshot.freeze(),
                "1.0.0"
        );

        I18nPlaceholderResult result = service.resolve(request);

        assertTrue(result.success());
        boolean hasEmptyLocaleWarning = result.diagnostics().stream()
                .anyMatch(d -> I18nPlaceholderPolicy.ERROR_CODE_EMPTY_LOCALE_WARNING.equals(d.code()));
        assertTrue(hasEmptyLocaleWarning);
    }

    @Test
    void testOutputDeterminism() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "greeting", "Hello, {name}!");
        snapshot.addMessage("en", "count", "{n, plural, one {# item} other {# items}}");
        I18nPlaceholderSnapshot frozen = snapshot.freeze();

        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("greeting", "count"),
                Map.of(
                        "greeting", Map.of("name", "Test"),
                        "count", Map.of("n", 3)
                ),
                frozen,
                "1.0.0"
        );

        I18nPlaceholderResult r1 = service.resolve(request);
        I18nPlaceholderResult r2 = service.resolve(request);

        assertEquals(r1.success(), r2.success());
        assertEquals(r1.resolvedMessages(), r2.resolvedMessages());
        assertEquals(r1.missingKeys(), r2.missingKeys());
        assertEquals(r1.policyVersion(), r2.policyVersion());
    }

    @Test
    void testPluralBranches_AllKeys() {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        snapshot.addMessage("en", "items",
                "{n, plural, zero {zero} one {one} two {two} few {few} many {many} other {other}}");

        assertPlural(snapshot, 0, "zero");
        assertPlural(snapshot, 1, "one");
        assertPlural(snapshot, 2, "two");
        assertPlural(snapshot, 5, "few");
        assertPlural(snapshot, 100, "other");
    }

    private void assertPlural(I18nPlaceholderSnapshot snapshot, int count, String expected) {
        I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                "en",
                List.of("items"),
                Map.of("items", Map.of("n", count)),
                snapshot.freeze(),
                "1.0.0"
        );
        I18nPlaceholderResult result = service.resolve(request);
        assertEquals(expected, result.resolvedMessages().get("items"));
    }
}
