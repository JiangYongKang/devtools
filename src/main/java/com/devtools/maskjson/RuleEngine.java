package com.devtools.maskjson;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RuleEngine {

    private static final String ERROR_CODE_RULE_CONFLICT = "RULE_CONFLICT";
    private static final String ERROR_CODE_INVALID_RULE = "INVALID_RULE";
    private static final String ERROR_CODE_IRREVERSIBLE_DECLARATION = "IRREVERSIBLE_DECLARATION_ERROR";

    private final List<CompiledRule> compiledRules;
    private final List<PathMatcher> whitelistMatchers;
    private final MaskJsonConfig config;
    private final Map<String, CompiledRule> conflictCache;

    private static class CompiledRule {
        final MaskRule original;
        final PathMatcher matcher;
        final int priority;
        final boolean isReversible;

        CompiledRule(MaskRule original, PathMatcher matcher, int priority) {
            this.original = original;
            this.matcher = matcher;
            this.priority = priority;
            this.isReversible = calculateReversible(original);
        }

        private boolean calculateReversible(MaskRule rule) {
            if (rule.reversible() != null) {
                return rule.reversible();
            }
            return switch (rule.ruleType()) {
                case NONE -> true;
                case PREFIX_SUFFIX -> true;
                case FULL_MASK -> false;
                case HASH_SHA256, HASH_MD5 -> false;
            };
        }
    }

    /**
     * 规则优先级计算：
     * - 流式与 DOM 两种模式取舍：引擎仅在规则编译时运行一次，DOM 模式下可缓存匹配结果
     * - 栈深度假设：无递归，使用迭代式模式匹配，栈深度为 0
     * - 最坏情况遍历节点数上界：规则数 * 平均路径段数，受 maxNodeCount 间接约束
     * - 线程安全：规则快照不可变，编译结果只读，可安全并发使用
     * - Unicode 标量与代理对边界：路径匹配使用 code point 比较，确保代理对正确处理
     */
    public RuleEngine(MaskJsonConfig config) {
        if (config == null) {
            config = MaskJsonConfig.defaults();
        }
        this.config = config;
        this.compiledRules = new ArrayList<>();
        this.whitelistMatchers = new ArrayList<>();
        this.conflictCache = new LinkedHashMap<>();

        compileRules(config.rules());
        compileWhitelist(config.whitelistPaths());
        validateNoConflicts();
    }

    private void compileRules(List<MaskRule> rules) {
        int idx = 0;
        for (MaskRule rule : rules) {
            validateRule(rule);
            PathMatcher matcher = new PathMatcher(rule.pathPattern());
            int priority = calculatePriority(matcher, idx);
            compiledRules.add(new CompiledRule(rule, matcher, priority));
            idx++;
        }
        compiledRules.sort(Comparator.comparingInt((CompiledRule r) -> r.priority).reversed());
    }

    private void compileWhitelist(List<String> whitelistPaths) {
        for (String path : whitelistPaths) {
            if (path != null && !path.isBlank()) {
                whitelistMatchers.add(new PathMatcher(path));
            }
        }
    }

    private int calculatePriority(PathMatcher matcher, int insertionOrder) {
        int basePriority = switch (matcher.getPatternType()) {
            case EXACT -> 1000;
            case SUFFIX, PREFIX -> 700;
            case CONTAINS -> 400;
            case COMPLEX -> 100;
        };
        basePriority += matcher.getSegmentCount() * 10;
        return basePriority * 100000 + (100000 - insertionOrder);
    }

    private void validateRule(MaskRule rule) {
        if (rule.ruleType() == MaskRuleType.PREFIX_SUFFIX) {
            Integer keepPrefix = rule.keepPrefix();
            Integer keepSuffix = rule.keepSuffix();
            if (keepPrefix != null && keepPrefix < 0) {
                throw new MaskJsonException(ERROR_CODE_INVALID_RULE,
                        "keepPrefix cannot be negative: " + keepPrefix);
            }
            if (keepSuffix != null && keepSuffix < 0) {
                throw new MaskJsonException(ERROR_CODE_INVALID_RULE,
                        "keepSuffix cannot be negative: " + keepSuffix);
            }
            if (keepPrefix != null && keepPrefix > config.maxKeepLength()) {
                throw new MaskJsonException(ERROR_CODE_INVALID_RULE,
                        "keepPrefix exceeds maxKeepLength: " + keepPrefix + " > " + config.maxKeepLength());
            }
            if (keepSuffix != null && keepSuffix > config.maxKeepLength()) {
                throw new MaskJsonException(ERROR_CODE_INVALID_RULE,
                        "keepSuffix exceeds maxKeepLength: " + keepSuffix + " > " + config.maxKeepLength());
            }
        }
        validateReversibleDeclaration(rule);
    }

    private void validateReversibleDeclaration(MaskRule rule) {
        if (rule.reversible() == null) {
            return;
        }
        boolean intrinsicallyReversible = switch (rule.ruleType()) {
            case NONE -> true;
            case PREFIX_SUFFIX -> true;
            case FULL_MASK -> false;
            case HASH_SHA256, HASH_MD5 -> false;
        };
        if (rule.reversible() && !intrinsicallyReversible) {
            throw new MaskJsonException(ERROR_CODE_IRREVERSIBLE_DECLARATION,
                    "Rule type " + rule.ruleType() + " is intrinsically irreversible, cannot claim reversible=true");
        }
    }

    private void validateNoConflicts() {
        for (int i = 0; i < compiledRules.size(); i++) {
            for (int j = i + 1; j < compiledRules.size(); j++) {
                CompiledRule r1 = compiledRules.get(i);
                CompiledRule r2 = compiledRules.get(j);
                if (r1.priority == r2.priority && patternsMayOverlap(r1, r2)) {
                    String msg = String.format("Rule conflict detected: '%s' and '%s' have same priority",
                            r1.original.pathPattern(), r2.original.pathPattern());
                    throw new MaskJsonException(ERROR_CODE_RULE_CONFLICT, msg);
                }
            }
        }
    }

    private boolean patternsMayOverlap(CompiledRule r1, CompiledRule r2) {
        String p1 = r1.original.pathPattern();
        String p2 = r2.original.pathPattern();
        return p1.equals(p2) ||
               p1.contains("**") || p2.contains("**") ||
               p1.contains("*") || p2.contains("*");
    }

    /**
     * 匹配规则：
     * - 流式与 DOM 两种模式取舍：DOM 模式下可缓存路径匹配结果，流式模式每次重新匹配
     * - 栈深度假设：迭代式匹配，无递归调用，栈深度为 0
     * - 最坏情况遍历节点数上界：规则数 * 路径段数，O(r * s)
     * - 线程安全：规则快照不可变，匹配操作只读，可并发调用
     * - Unicode 标量与代理对边界：路径段比较使用 String.equals，Java 字符串已处理代理对
     */
    public MatchResult match(List<String> pathSegments, boolean isArrayIndex) {
        if (isWhitelisted(pathSegments, isArrayIndex)) {
            return new MatchResult(null, true, false, null);
        }
        for (CompiledRule rule : compiledRules) {
            if (rule.matcher.matches(pathSegments, isArrayIndex)) {
                return new MatchResult(
                        rule.original,
                        false,
                        rule.isReversible,
                        rule.original.pathPattern()
                );
            }
        }
        return new MatchResult(null, false, true, null);
    }

    private boolean isWhitelisted(List<String> pathSegments, boolean isArrayIndex) {
        for (PathMatcher matcher : whitelistMatchers) {
            if (matcher.matches(pathSegments, isArrayIndex)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 获取白名单匹配器列表，用于外部访问
     * - 流式与 DOM 两种模式取舍：返回只读视图，避免外部修改
     * - 栈深度假设：无
     * - 最坏情况遍历节点数上界：O(1) 返回集合
     * - 线程安全：返回不可变列表
     * - Unicode 标量与代理对边界：不涉及
     */
    public List<PathMatcher> getWhitelistMatchers() {
        return Collections.unmodifiableList(whitelistMatchers);
    }

    /**
     * 获取规则数量，用于统计
     * - 流式与 DOM 两种模式取舍：无
     * - 栈深度假设：无
     * - 最坏情况遍历节点数上界：O(1)
     * - 线程安全：只读访问
     * - Unicode 标量与代理对边界：不涉及
     */
    public int getRuleCount() {
        return compiledRules.size();
    }

    public static class MatchResult {
        public final MaskRule matchedRule;
        public final boolean isWhitelisted;
        public final boolean noRuleMatched;
        public final String matchedPattern;

        public MatchResult(MaskRule matchedRule, boolean isWhitelisted,
                          boolean noRuleMatched, String matchedPattern) {
            this.matchedRule = matchedRule;
            this.isWhitelisted = isWhitelisted;
            this.noRuleMatched = noRuleMatched;
            this.matchedPattern = matchedPattern;
        }
    }
}
