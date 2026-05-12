package com.devtools.changelogtpl.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.changelogtpl.ChangelogItem;
import com.devtools.changelogtpl.ChangelogTemplateException;
import com.devtools.changelogtpl.ChangelogTemplateRequest;
import com.devtools.changelogtpl.ChangelogTemplateResult;
import com.devtools.changelogtpl.ChangelogTemplateService;

class ChangelogTemplateServiceTest {

    private ChangelogTemplateService service;

    @BeforeEach
    void setUp() {
        service = new ChangelogTemplateService();
    }

    private String buildBasicTemplate() {
        return "Release ${version} - ${releaseDate}\n${items:feature}${item.number}. ${item.content}\n${/items}";
    }

    @Test
    void testRenderBasicSuccess() {
        String template = "Release ${version} - ${releaseDate}\n${items:feature}- ${item.content}\n${/items}";
        Map<String, String> values = new HashMap<>();
        values.put("project", "MyProject");
        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", "Added new authentication feature"),
                new ChangelogItem("feature", "Improved performance")
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", values, items, 50, 500, 100000, true
        );

        ChangelogTemplateResult result = service.render(request);

        assertNotNull(result);
        assertTrue(result.output().contains("Release v1.0.0 - 2024-01-15"));
        assertTrue(result.output().contains("- Added new authentication feature"));
        assertTrue(result.output().contains("- Improved performance"));
        assertEquals(2, result.itemCount());
        assertTrue(result.outputBytes() > 0);
    }

    @Test
    void testRenderMultipleCategories() {
        String template =
                "# Changelog\n" +
                "Version: ${version}\n" +
                "\n## Features\n" +
                "${items:feature}${item.number}. ${item.content}\n${/items}" +
                "\n## Bug Fixes\n" +
                "${items:fix}${item.number}. ${item.content}\n${/items}";

        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", "New dashboard"),
                new ChangelogItem("fix", "Fixed login issue"),
                new ChangelogItem("feature", "Dark mode support"),
                new ChangelogItem("fix", "Performance optimization")
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v2.0.0", "2024-02-01", null, items, 50, 500, 100000, true
        );

        ChangelogTemplateResult result = service.render(request);

        assertNotNull(result);
        assertTrue(result.output().contains("## Features"));
        assertTrue(result.output().contains("1. New dashboard"));
        assertTrue(result.output().contains("2. Dark mode support"));
        assertTrue(result.output().contains("## Bug Fixes"));
        assertTrue(result.output().contains("1. Fixed login issue"));
        assertTrue(result.output().contains("2. Performance optimization"));
    }

    @Test
    void testUnknownPlaceholderThrowsException() {
        String template = "Version: ${version}, Project: ${unknownPlaceholder}";

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, null, 50, 500, 100000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("UNKNOWN_PLACEHOLDER", exception.getErrorCode());
        assertEquals("unknownPlaceholder", exception.getPlaceholderName());
    }

    @Test
    void testCircularReferenceThrowsException() {
        String template = "Version: ${a}";
        Map<String, String> values = new HashMap<>();
        values.put("a", "${b}");
        values.put("b", "${a}");

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, null, null, values, null, 50, 500, 100000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("CIRCULAR_REFERENCE", exception.getErrorCode());
        assertNotNull(exception.getPlaceholderName());
    }

    @Test
    void testTooManyItemsThrowsException() {
        String template = "${items:feature}${item.content}\n${/items}";
        ChangelogItem[] arr = new ChangelogItem[6];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = new ChangelogItem("feature", "item " + i);
        }
        List<ChangelogItem> items = Arrays.asList(arr);

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, items, 5, 500, 100000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("TOO_MANY_ITEMS", exception.getErrorCode());
        assertEquals(Long.valueOf(6), exception.getActualSize());
        assertEquals(Long.valueOf(5), exception.getMaxSize());
    }

    @Test
    void testItemTooLongThrowsException() {
        String template = "${items:feature}${item.content}\n${/items}";
        String longContent = "a".repeat(600);
        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", longContent)
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, items, 50, 500, 100000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("ITEM_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testOutputTooLargeThrowsException() {
        String template = "${items:feature}${item.content}\n${/items}";
        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", "X".repeat(1000)),
                new ChangelogItem("feature", "Y".repeat(1000)),
                new ChangelogItem("feature", "Z".repeat(1000))
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, items, 50, 2000, 2000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("OUTPUT_TOO_LARGE", exception.getErrorCode());
        assertTrue(exception.getActualSize() > 2000);
        assertEquals(Long.valueOf(2000), exception.getMaxSize());
    }

    @Test
    void testNullInputThrowsException() {
        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyTemplateThrowsException() {
        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                "", "v1.0.0", "2024-01-15", null, null, 50, 500, 100000, true
        );

        ChangelogTemplateException exception = assertThrows(
                ChangelogTemplateException.class,
                () -> service.render(request)
        );

        assertEquals("EMPTY_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testNewlineNormalization() {
        String template = "Line1\r\nLine2\nLine3\r";
        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, null, 50, 500, 100000, true
        );

        ChangelogTemplateResult result = service.render(request);

        String output = result.output();
        assertTrue(output.contains("Line1\nLine2\nLine3"));
    }

    @Test
    void testDeterministicOutput() {
        String template = buildBasicTemplate();
        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", "Feature A"),
                new ChangelogItem("feature", "Feature B"),
                new ChangelogItem("feature", "Feature C")
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, items, 50, 500, 100000, true
        );

        ChangelogTemplateResult result1 = service.render(request);
        ChangelogTemplateResult result2 = service.render(request);
        ChangelogTemplateResult result3 = service.render(request);

        assertEquals(result1.output(), result2.output());
        assertEquals(result2.output(), result3.output());
        assertEquals(result1.outputBytes(), result2.outputBytes());
        assertEquals(result2.outputBytes(), result3.outputBytes());
    }

    @Test
    void testNoAutoNumber() {
        String template = "${items:feature}- ${item.content}\n${/items}";
        List<ChangelogItem> items = Arrays.asList(
                new ChangelogItem("feature", "First"),
                new ChangelogItem("feature", "Second")
        );

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "v1.0.0", "2024-01-15", null, items, 50, 500, 100000, false
        );

        ChangelogTemplateResult result = service.render(request);

        assertTrue(result.output().contains("- First"));
        assertTrue(result.output().contains("- Second"));
    }

    @Test
    void testCustomValuesMergeWithBuiltins() {
        String template = "${project} v${version} released on ${releaseDate}";
        Map<String, String> values = new HashMap<>();
        values.put("project", "AwesomeApp");

        ChangelogTemplateRequest request = new ChangelogTemplateRequest(
                template, "2.0.0", "2024-03-01", values, null, 50, 500, 100000, true
        );

        ChangelogTemplateResult result = service.render(request);

        assertEquals("AwesomeApp v2.0.0 released on 2024-03-01", result.output());
    }
}
