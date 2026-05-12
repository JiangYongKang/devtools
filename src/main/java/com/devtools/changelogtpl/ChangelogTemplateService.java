package com.devtools.changelogtpl;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 未知占位策略：遇到未在 values 中定义的占位符时，抛出 UNKNOWN_PLACEHOLDER 异常并标记占位符名。
 * 换行归一：将输入模板和条目中的 \r\n 归一化为 \n，确保相同输入在 Windows/Unix 下输出一致。
 * 最坏情况条目数与长度乘积上界：默认 50 * 500 = 25000 字符，可通过 maxItemCount 和 maxItemLength 自定义。
 * 线程安全：无状态服务，所有方法线程安全；
 * 是否复用模板编译结果：不缓存模板编译结果，每次调用重新解析，避免内存泄漏和版本不一致问题。
 */
@Service
public class ChangelogTemplateService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_TEMPLATE = "EMPTY_TEMPLATE";
    private static final String ERROR_CODE_UNKNOWN_PLACEHOLDER = "UNKNOWN_PLACEHOLDER";
    private static final String ERROR_CODE_CIRCULAR_REFERENCE = "CIRCULAR_REFERENCE";
    private static final String ERROR_CODE_TOO_MANY_ITEMS = "TOO_MANY_ITEMS";
    private static final String ERROR_CODE_ITEM_TOO_LONG = "ITEM_TOO_LONG";
    private static final String ERROR_CODE_OUTPUT_TOO_LARGE = "OUTPUT_TOO_LARGE";

    private static final String TEMPLATE_VERSION = "1.0";

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([^{}]+)}");
    private static final Pattern ITEMS_BLOCK_PATTERN = Pattern.compile(
            "\\$\\{items:(\\w+)}(.*?)\\$\\{/items}",
            Pattern.DOTALL
    );

    private static final String ITEM_PLACEHOLDER_NUMBER = "item.number";
    private static final String ITEM_PLACEHOLDER_CONTENT = "item.content";
    private static final String ITEM_PLACEHOLDER_CATEGORY = "item.category";

    /**
     * 未知占位策略：严格模式，未定义占位符抛出异常。
     * 换行归一：统一为 \n，便于 diff。
     * 最坏情况体积：maxItemCount * maxItemLength + 模板体积。
     * 线程安全：无状态，可并发。
     * 模板复用：不缓存，每次重新解析。
     */
    public ChangelogTemplateResult render(ChangelogTemplateRequest request) {
        validateRequest(request);

        String normalizedTemplate = normalizeNewlines(request.template());
        Map<String, String> normalizedValues = normalizeValues(request);

        String rendered = renderTemplate(normalizedTemplate, normalizedValues, request);
        byte[] outputBytes = rendered.getBytes(StandardCharsets.UTF_8);

        if (outputBytes.length > request.maxOutputBytes()) {
            throw new ChangelogTemplateException(
                    ERROR_CODE_OUTPUT_TOO_LARGE,
                    "Output size exceeds limit: " + outputBytes.length + " > " + request.maxOutputBytes(),
                    (long) outputBytes.length,
                    (long) request.maxOutputBytes()
            );
        }

        int itemCount = request.items() != null ? request.items().size() : 0;
        return new ChangelogTemplateResult(rendered, itemCount, outputBytes.length, TEMPLATE_VERSION);
    }

    private void validateRequest(ChangelogTemplateRequest request) {
        if (request == null) {
            throw new ChangelogTemplateException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.template() == null || request.template().isBlank()) {
            throw new ChangelogTemplateException(ERROR_CODE_EMPTY_TEMPLATE, "Template cannot be null or blank");
        }
        if (request.items() != null) {
            if (request.items().size() > request.maxItemCount()) {
                throw new ChangelogTemplateException(
                        ERROR_CODE_TOO_MANY_ITEMS,
                        "Item count exceeds limit: " + request.items().size() + " > " + request.maxItemCount(),
                        (long) request.items().size(),
                        (long) request.maxItemCount()
                );
            }
            for (int i = 0; i < request.items().size(); i++) {
                ChangelogItem item = request.items().get(i);
                if (item.content() != null && item.content().length() > request.maxItemLength()) {
                    throw new ChangelogTemplateException(
                            ERROR_CODE_ITEM_TOO_LONG,
                            "Item at index " + i + " exceeds length limit: " +
                                    item.content().length() + " > " + request.maxItemLength(),
                            (long) i,
                            (long) request.maxItemLength()
                    );
                }
            }
        }
    }

    private String normalizeNewlines(String input) {
        if (input == null) return null;
        return input.replace("\r\n", "\n").replace("\r", "\n");
    }

    private Map<String, String> normalizeValues(ChangelogTemplateRequest request) {
        Map<String, String> result = new HashMap<>();
        if (request.values() != null) {
            for (Map.Entry<String, String> entry : request.values().entrySet()) {
                String value = entry.getValue();
                result.put(entry.getKey(), value != null ? normalizeNewlines(value) : null);
            }
        }
        if (request.version() != null) {
            result.put("version", request.version());
        }
        if (request.releaseDate() != null) {
            result.put("releaseDate", request.releaseDate());
        }
        return result;
    }

    private String renderTemplate(String template, Map<String, String> values, ChangelogTemplateRequest request) {
        String processed = processItemsBlocks(template, request);
        return replacePlaceholders(processed, values, new ArrayList<>());
    }

    private String processItemsBlocks(String template, ChangelogTemplateRequest request) {
        Matcher matcher = ITEMS_BLOCK_PATTERN.matcher(template);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String category = matcher.group(1);
            String itemTemplate = matcher.group(2);

            List<ChangelogItem> filteredItems = filterItemsByCategory(request.items(), category);
            StringBuilder itemsOutput = new StringBuilder();

            for (int i = 0; i < filteredItems.size(); i++) {
                ChangelogItem item = filteredItems.get(i);
                String renderedItem = renderItemTemplate(
                        itemTemplate,
                        item,
                        request.autoNumber() ? i + 1 : 0
                );
                itemsOutput.append(renderedItem);
            }

            matcher.appendReplacement(sb, Matcher.quoteReplacement(itemsOutput.toString()));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }

    private List<ChangelogItem> filterItemsByCategory(List<ChangelogItem> items, String category) {
        List<ChangelogItem> result = new ArrayList<>();
        if (items == null) return result;
        for (ChangelogItem item : items) {
            if (category.equalsIgnoreCase(item.category())) {
                result.add(item);
            }
        }
        return result;
    }

    private String renderItemTemplate(String itemTemplate, ChangelogItem item, int number) {
        Map<String, String> itemValues = new LinkedHashMap<>();
        if (number > 0) {
            itemValues.put(ITEM_PLACEHOLDER_NUMBER, String.valueOf(number));
        }
        itemValues.put(ITEM_PLACEHOLDER_CONTENT, item.content() != null ? normalizeNewlines(item.content()) : "");
        itemValues.put(ITEM_PLACEHOLDER_CATEGORY, item.category() != null ? normalizeNewlines(item.category()) : "");

        return replacePlaceholders(itemTemplate, itemValues, new ArrayList<>());
    }

    private String replacePlaceholders(String input, Map<String, String> values, List<String> resolutionStack) {
        if (input == null) return "";

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();

        while (matcher.find()) {
            String placeholderName = matcher.group(1).trim();

            if (resolutionStack.contains(placeholderName)) {
                throw new ChangelogTemplateException(
                        ERROR_CODE_CIRCULAR_REFERENCE,
                        "Circular reference detected in placeholder: " + placeholderName,
                        placeholderName
                );
            }

            if (!values.containsKey(placeholderName)) {
                throw new ChangelogTemplateException(
                        ERROR_CODE_UNKNOWN_PLACEHOLDER,
                        "Unknown placeholder: " + placeholderName,
                        placeholderName
                );
            }

            String value = values.get(placeholderName);
            if (value == null) {
                value = "";
            }

            if (PLACEHOLDER_PATTERN.matcher(value).find()) {
                List<String> newStack = new ArrayList<>(resolutionStack);
                newStack.add(placeholderName);
                value = replacePlaceholders(value, values, newStack);
            }

            matcher.appendReplacement(sb, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(sb);

        return sb.toString();
    }
}
