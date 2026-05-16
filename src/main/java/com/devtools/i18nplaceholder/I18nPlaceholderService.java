package com.devtools.i18nplaceholder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class I18nPlaceholderService {

    private final I18nPlaceholderPolicy policy;

    public I18nPlaceholderService() {
        this.policy = new I18nPlaceholderPolicy();
    }

    public I18nPlaceholderService(I18nPlaceholderPolicy policy) {
        this.policy = policy != null ? policy : new I18nPlaceholderPolicy();
    }

    /**
     * 执行批量消息替换与诊断。
     * 
     * 实参转字符串边界：
     * - 数字类型直接使用 toString()，不做本地化格式化
     * - null 值显示为 "null"
     * - 布尔值显示为 "true"/"false"
     * 
     * 本地化数字格式化：
     * - 本实现不做任何数字格式化，保持原始值的 toString 输出
     * - 如需本地化，调用方须在传入前格式化
     * 
     * 线程安全只读包快照假设：
     * - resourceSnapshot 假定为只读快照，调用期间不会被修改
     * - 本服务无状态，多线程并发调用安全
     * 
     * 批量短路策略：
     * - 单个键处理失败不影响其他键
     * - 错误诊断累积到 diagnostics 列表
     * - 最终 success 为 false 表示存在任何错误级别诊断
     * 
     * @param request 批量替换请求
     * @return 替换结果与诊断
     */
    public I18nPlaceholderResult resolve(I18nPlaceholderRequest request) {
        if (request == null) {
            throw new I18nPlaceholderException(
                    I18nPlaceholderPolicy.ERROR_CODE_INVALID_PARAMETER,
                    "Request cannot be null"
            );
        }

        List<String> keys = request.keysOrDefault();
        if (keys.isEmpty()) {
            return createEmptyResult(request);
        }

        if (keys.size() > policy.getMaxBatchKeys()) {
            throw new I18nPlaceholderException(
                    I18nPlaceholderPolicy.ERROR_CODE_BATCH_TOO_LARGE,
                    String.format("Batch size %d exceeds limit %d", keys.size(), policy.getMaxBatchKeys()),
                    String.format("Max batch keys: %d", policy.getMaxBatchKeys())
            );
        }

        I18nPlaceholderSnapshot snapshot = request.resourceSnapshot();
        if (snapshot == null) {
            throw new I18nPlaceholderException(
                    I18nPlaceholderPolicy.ERROR_CODE_INVALID_PARAMETER,
                    "Resource snapshot is required"
            );
        }

        String locale = request.localeOrDefault();
        List<String> fallbackChain = buildFallbackChain(locale);
        String effectiveLocale = fallbackChain.get(fallbackChain.size() - 1);

        Map<String, String> resolvedMessages = new HashMap<>();
        Set<String> missingKeys = new LinkedHashSet<>();
        Set<String> extraArguments = new LinkedHashSet<>();
        List<DiagnosticItem> diagnostics = new ArrayList<>();
        boolean hasErrors = false;

        if (locale.isEmpty()) {
            diagnostics.add(DiagnosticItem.warning(
                    I18nPlaceholderPolicy.ERROR_CODE_EMPTY_LOCALE_WARNING,
                    null,
                    null,
                    "Empty locale provided, using root locale as fallback"
            ));
        }

        Map<String, Map<String, Object>> argumentsMap = request.argumentsOrDefault();

        for (String key : keys) {
            ResolveContext context = new ResolveContext(key, new HashSet<>(), 0);
            try {
                String template = findTemplateWithFallback(key, fallbackChain, snapshot, context);
                if (template == null) {
                    missingKeys.add(key);
                    diagnostics.add(DiagnosticItem.error(
                            I18nPlaceholderPolicy.ERROR_CODE_MISSING_KEY,
                            key,
                            0,
                            "Key not found in any locale of fallback chain"
                    ));
                    hasErrors = true;
                    continue;
                }

                Map<String, Object> args = argumentsMap.getOrDefault(key, Map.of());
                List<MessageTemplateParser.AstNode> ast = MessageTemplateParser.parse(template, key);

                Set<String> declaredPlaceholders = collectPlaceholders(ast, new HashSet<>());
                for (String argKey : args.keySet()) {
                    if (!declaredPlaceholders.contains(argKey)) {
                        extraArguments.add(key + "." + argKey);
                        diagnostics.add(DiagnosticItem.warning(
                                I18nPlaceholderPolicy.ERROR_CODE_EXTRA_ARGUMENT,
                                key,
                                0,
                                "Extra argument provided: " + argKey
                        ));
                    }
                }

                StringBuilder output = new StringBuilder();
                renderAst(ast, args, snapshot, fallbackChain, context, output, diagnostics);

                if (output.length() > policy.getMaxMessageLength()) {
                    diagnostics.add(DiagnosticItem.error(
                            I18nPlaceholderPolicy.ERROR_CODE_MESSAGE_TOO_LONG,
                            key,
                            0,
                            String.format("Message length %d exceeds limit %d",
                                    output.length(), policy.getMaxMessageLength())
                    ));
                    hasErrors = true;
                    continue;
                }

                resolvedMessages.put(key, output.toString());

            } catch (I18nPlaceholderException e) {
                if (e.getDiagnostics() != null) {
                    diagnostics.addAll(e.getDiagnostics());
                } else {
                    diagnostics.add(DiagnosticItem.error(
                            e.getErrorCode(),
                            key,
                            0,
                            e.getMessage(),
                            e.getErrorDetail()
                    ));
                }
                hasErrors = true;
            }
        }

        boolean hasErrorDiagnostics = diagnostics.stream()
                .anyMatch(d -> "ERROR".equals(d.severity()));

        return new I18nPlaceholderResult(
                effectiveLocale,
                Collections.unmodifiableMap(resolvedMessages),
                Collections.unmodifiableList(new ArrayList<>(missingKeys)),
                Collections.unmodifiableList(new ArrayList<>(extraArguments)),
                Collections.unmodifiableList(diagnostics),
                I18nPlaceholderPolicy.POLICY_VERSION,
                request.resourceVersion() != null ? request.resourceVersion() : snapshot.getVersion(),
                !(hasErrors || hasErrorDiagnostics)
        );
    }

    private I18nPlaceholderResult createEmptyResult(I18nPlaceholderRequest request) {
        I18nPlaceholderSnapshot snapshot = request.resourceSnapshot();
        String locale = request.localeOrDefault();
        return new I18nPlaceholderResult(
                locale.isEmpty() ? I18nPlaceholderPolicy.ROOT_LOCALE : locale,
                Collections.emptyMap(),
                Collections.emptyList(),
                Collections.emptyList(),
                List.of(),
                I18nPlaceholderPolicy.POLICY_VERSION,
                request.resourceVersion() != null ? request.resourceVersion() :
                        (snapshot != null ? snapshot.getVersion() : "1.0.0"),
                true
        );
    }

    /**
     * 构建回退链：父区域 → 根区域。
     * 
     * 确定性合并规则：
     * - 按 locale 从具体到通用顺序查找
     * - 例如 "zh-CN" → "zh" → "" (根)
     * - 首个找到的模板胜出
     * 
     * @param locale 目标区域
     * @return 回退链列表，最后一个为根区域
     */
    private List<String> buildFallbackChain(String locale) {
        List<String> chain = new ArrayList<>();
        if (locale == null || locale.isEmpty()) {
            chain.add(I18nPlaceholderPolicy.ROOT_LOCALE);
            return chain;
        }

        String normalized = locale.replace('_', '-');
        chain.add(normalized);

        int lastDash = normalized.lastIndexOf('-');
        while (lastDash > 0) {
            normalized = normalized.substring(0, lastDash);
            chain.add(normalized);
            lastDash = normalized.lastIndexOf('-');
        }

        chain.add(I18nPlaceholderPolicy.ROOT_LOCALE);
        return chain;
    }

    /**
     * 在回退链上查找模板。
     * 
     * 版本冲突仲裁规则：
     * - 回退链上同一键多版本时，优先选择更具体 locale 的版本
     * - keyVersions 中记录的版本戳仅用于诊断，不改变查找顺序
     * - 冲突诊断警告会记录不同版本的存在
     */
    private String findTemplateWithFallback(String key, List<String> fallbackChain,
                                            I18nPlaceholderSnapshot snapshot,
                                            ResolveContext context) {
        String foundVersion = null;
        String foundLocale = null;

        for (String loc : fallbackChain) {
            String template = snapshot.getMessage(loc, key);
            if (template != null) {
                String version = snapshot.getKeyVersion(key);
                if (foundVersion != null && !foundVersion.equals(version)) {
                    context.diagnostics.add(DiagnosticItem.warning(
                            I18nPlaceholderPolicy.ERROR_CODE_VERSION_CONFLICT,
                            key,
                            0,
                            String.format("Version conflict between %s (%s) and %s (%s)",
                                    foundLocale, foundVersion, loc, version)
                    ));
                }
                if (foundVersion == null) {
                    foundVersion = version;
                    foundLocale = loc;
                }
                return template;
            }
        }
        return null;
    }

    private Set<String> collectPlaceholders(List<MessageTemplateParser.AstNode> ast, Set<String> placeholders) {
        for (MessageTemplateParser.AstNode node : ast) {
            if (node instanceof MessageTemplateParser.PlaceholderNode) {
                MessageTemplateParser.PlaceholderNode p = (MessageTemplateParser.PlaceholderNode) node;
                placeholders.add(p.name());
            } else if (node instanceof MessageTemplateParser.SelectorNode) {
                MessageTemplateParser.SelectorNode s = (MessageTemplateParser.SelectorNode) node;
                placeholders.add(s.variableName());
                for (List<MessageTemplateParser.AstNode> branch : s.branches().values()) {
                    collectPlaceholders(branch, placeholders);
                }
            }
        }
        return placeholders;
    }

    private void renderAst(List<MessageTemplateParser.AstNode> ast,
                           Map<String, Object> arguments,
                           I18nPlaceholderSnapshot snapshot,
                           List<String> fallbackChain,
                           ResolveContext context,
                           StringBuilder output,
                           List<DiagnosticItem> diagnostics) {
        if (context.depth >= policy.getMaxNestingDepth()) {
            throw new I18nPlaceholderException(
                    I18nPlaceholderPolicy.ERROR_CODE_NESTING_TOO_DEEP,
                    String.format("Nesting depth %d exceeds limit %d",
                            context.depth, policy.getMaxNestingDepth()),
                    String.format("Key: %s, Max depth: %d",
                            context.currentKey, policy.getMaxNestingDepth())
            );
        }

        for (MessageTemplateParser.AstNode node : ast) {
            if (node instanceof MessageTemplateParser.TextNode) {
                MessageTemplateParser.TextNode t = (MessageTemplateParser.TextNode) node;
                output.append(t.text());
            } else if (node instanceof MessageTemplateParser.PlaceholderNode) {
                MessageTemplateParser.PlaceholderNode p = (MessageTemplateParser.PlaceholderNode) node;
                Object value = arguments.get(p.name());
                if (value == null && !arguments.containsKey(p.name())) {
                    diagnostics.add(DiagnosticItem.error(
                            I18nPlaceholderPolicy.ERROR_CODE_MISSING_ARGUMENT,
                            context.currentKey,
                            context.segmentIndex,
                            "Missing argument: " + p.name()
                    ));
                    output.append('{').append(p.name()).append('}');
                } else {
                    output.append(valueToString(value));
                }
                context.segmentIndex++;
            } else if (node instanceof MessageTemplateParser.SelectorNode) {
                MessageTemplateParser.SelectorNode s = (MessageTemplateParser.SelectorNode) node;
                Object selectorValue = arguments.get(s.variableName());
                if (selectorValue == null && !arguments.containsKey(s.variableName())) {
                    diagnostics.add(DiagnosticItem.error(
                            I18nPlaceholderPolicy.ERROR_CODE_MISSING_ARGUMENT,
                            context.currentKey,
                            context.segmentIndex,
                            "Missing selector argument: " + s.variableName()
                    ));
                    output.append('{').append(s.variableName()).append('}');
                } else {
                    String branchKey = resolveBranchKey(s, selectorValue);
                    List<MessageTemplateParser.AstNode> branchAst = s.branches().get(branchKey);
                    if (branchAst == null) {
                        branchAst = s.branches().get(s.defaultBranchKey());
                    }

                    Map<String, Object> augmentedArgs = new HashMap<>(arguments);
                    if (I18nPlaceholderPolicy.SELECTOR_PLURAL.equals(s.selectorType())) {
                        augmentedArgs.put("#", valueToString(selectorValue));
                    }

                    renderAst(branchAst, augmentedArgs, snapshot, fallbackChain,
                            new ResolveContext(context.currentKey, context.visitedKeys, context.depth + 1),
                            output, diagnostics);
                }
                context.segmentIndex++;
            } else if (node instanceof MessageTemplateParser.ReferenceNode) {
                MessageTemplateParser.ReferenceNode r = (MessageTemplateParser.ReferenceNode) node;
                if (context.visitedKeys.contains(r.targetKey())) {
                    List<String> cycle = new ArrayList<>(context.visitedKeys);
                    cycle.add(r.targetKey());
                    diagnostics.add(DiagnosticItem.error(
                            I18nPlaceholderPolicy.ERROR_CODE_CIRCULAR_REFERENCE,
                            context.currentKey,
                            context.segmentIndex,
                            "Circular reference detected",
                            String.format("Cycle: %s", String.join(" → ", cycle))
                    ));
                    output.append('{').append('@').append(r.targetKey()).append('}');
                } else {
                    Set<String> newVisited = new HashSet<>(context.visitedKeys);
                    newVisited.add(context.currentKey);

                    String refTemplate = findTemplateWithFallback(
                            r.targetKey(), fallbackChain, snapshot,
                            new ResolveContext(r.targetKey(), newVisited, context.depth));

                    if (refTemplate == null) {
                        diagnostics.add(DiagnosticItem.warning(
                                I18nPlaceholderPolicy.ERROR_CODE_MISSING_KEY,
                                r.targetKey(),
                                context.segmentIndex,
                                "Referenced key not found: " + r.targetKey()
                        ));
                        output.append('{').append('@').append(r.targetKey()).append('}');
                    } else {
                        List<MessageTemplateParser.AstNode> refAst = MessageTemplateParser.parse(
                                refTemplate, r.targetKey());
                        renderAst(refAst, arguments, snapshot, fallbackChain,
                                new ResolveContext(r.targetKey(), newVisited, context.depth + 1),
                                output, diagnostics);
                    }
                }
                context.segmentIndex++;
            }
        }
    }

    private String valueToString(Object value) {
        if (value == null) {
            return "null";
        }
        return value.toString();
    }

    /**
     * 复数分支求值确定性：
     * - 仅使用简单的数字判断，不依赖 CLDR
     * - zero: 值为 0
     * - one: 值为 1（整数）
     * - two: 值为 2（整数）
     * - few: 值为 3-10（整数）
     * - many: 其他数值
     * - other: 默认分支
     * 
     * 性别分支求值：
     * - male/female/other/neutral 精确匹配
     * - 不区分大小写
     */
    private String resolveBranchKey(MessageTemplateParser.SelectorNode selector, Object value) {
        if (I18nPlaceholderPolicy.SELECTOR_PLURAL.equals(selector.selectorType())) {
            return resolvePluralKey(value, selector.branches().keySet());
        } else {
            return resolveGenderKey(value, selector.branches().keySet());
        }
    }

    private String resolvePluralKey(Object value, Set<String> availableKeys) {
        long num;
        if (value instanceof Number) {
            Number n = (Number) value;
            num = n.longValue();
        } else {
            try {
                num = Long.parseLong(value.toString());
            } catch (NumberFormatException e) {
                return I18nPlaceholderPolicy.PLURAL_KEY_OTHER;
            }
        }

        if (num == 0 && availableKeys.contains(I18nPlaceholderPolicy.PLURAL_KEY_ZERO)) {
            return I18nPlaceholderPolicy.PLURAL_KEY_ZERO;
        }
        if (num == 1 && availableKeys.contains(I18nPlaceholderPolicy.PLURAL_KEY_ONE)) {
            return I18nPlaceholderPolicy.PLURAL_KEY_ONE;
        }
        if (num == 2 && availableKeys.contains(I18nPlaceholderPolicy.PLURAL_KEY_TWO)) {
            return I18nPlaceholderPolicy.PLURAL_KEY_TWO;
        }
        if (num >= 3 && num <= 10 && availableKeys.contains(I18nPlaceholderPolicy.PLURAL_KEY_FEW)) {
            return I18nPlaceholderPolicy.PLURAL_KEY_FEW;
        }
        if (availableKeys.contains(I18nPlaceholderPolicy.PLURAL_KEY_OTHER)) {
            return I18nPlaceholderPolicy.PLURAL_KEY_OTHER;
        }
        return I18nPlaceholderPolicy.PLURAL_KEY_OTHER;
    }

    private String resolveGenderKey(Object value, Set<String> availableKeys) {
        String gender = value.toString().toLowerCase();
        if (availableKeys.contains(gender)) {
            return gender;
        }
        if (availableKeys.contains(I18nPlaceholderPolicy.GENDER_KEY_OTHER)) {
            return I18nPlaceholderPolicy.GENDER_KEY_OTHER;
        }
        if (availableKeys.contains(I18nPlaceholderPolicy.GENDER_KEY_NEUTRAL)) {
            return I18nPlaceholderPolicy.GENDER_KEY_NEUTRAL;
        }
        return availableKeys.iterator().next();
    }

    private static class ResolveContext {
        final String currentKey;
        final Set<String> visitedKeys;
        int depth;
        int segmentIndex;
        final List<DiagnosticItem> diagnostics = new ArrayList<>();

        ResolveContext(String currentKey, Set<String> visitedKeys, int depth) {
            this.currentKey = currentKey;
            this.visitedKeys = new HashSet<>(visitedKeys);
            this.depth = depth;
            this.segmentIndex = 0;
        }
    }
}
