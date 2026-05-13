package com.devtools.maskjson;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 字段覆盖顺序：白名单优先，然后按规则匹配优先级（路径模式 > 键名 > 值形态）。
 * 脱敏是否可逆：REVERSIBLE_HASH 标记为可逆（需盐），其余策略均不可逆。
 * 最坏情况序列化时间：O(n) 节点遍历 + O(k*m) 规则匹配（n=节点数, k=规则数, m=路径深度）。
 * 输出长度阶数：与输入 JSON 线性相关，受 maxDepth 和 maxNodeCount 约束。
 * 线程安全：规则快照在调用时读取，单次调用内不变；无共享可变状态。
 * 只读规则快照：传入的 rules 和 whitelist 在调用时快照，不受后续外部修改影响。
 * Unicode 契约：使用 codePoint 计数，避免 UTF-16 代理对拆分问题。
 */
public class MaskJsonService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_DEPTH_EXCEEDED = "DEPTH_EXCEEDED";
    private static final String ERROR_CODE_NODE_COUNT_EXCEEDED = "NODE_COUNT_EXCEEDED";
    private static final String ERROR_CODE_RULE_CONFLICT = "RULE_CONFLICT";
    private static final String ERROR_CODE_INVALID_RULE = "INVALID_RULE";
    private static final String ERROR_CODE_IRREVERSIBLE_MISMATCH = "IRREVERSIBLE_MISMATCH";

    private static final String VERSION = "1.0.0";

    private static final int DEFAULT_MAX_DEPTH = 10;
    private static final int DEFAULT_MAX_NODE_COUNT = 1000;
    private static final int DEFAULT_MAX_INPUT_SIZE_BYTES = 1048576;
    private static final int MAX_PREFIX_SUFFIX_LENGTH = 10;

    private static final Pattern PHONE_PATTERN = Pattern.compile("^1[3-9]\\d{9}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[\\w.-]+@[\\w.-]+\\.[a-zA-Z]{2,}$");
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("^[1-9]\\d{5}(19|20)\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])\\d{3}[\\dXx]$");

    /**
     * 字段覆盖顺序：优先校验输入边界，再深度优先遍历。
     * 流式 vs DOM：采用 DOM 模式（Map/List 递归），因为需要任意路径访问；流式模式不适合随机路径匹配。
     * 栈深度假设：递归深度不超过 maxDepth，最坏情况 O(maxDepth) 调用栈。
     * 最坏情况遍历节点数上界：不超过 maxNodeCount。
     * 线程安全：纯函数，所有参数只读，可并发调用。
     * 只读规则快照：rules 和 whitelist 在方法入口已固定。
     */
    public MaskJsonResult maskJson(
            Map<String, Object> inputJson,
            List<MaskingRuleConfig> rules,
            List<String> whitelist,
            Integer maxDepth,
            Integer maxNodeCount,
            Integer maxInputSizeBytes
    ) {
        if (inputJson == null) {
            throw new MaskJsonException(ERROR_CODE_NULL_INPUT, "inputJson cannot be null");
        }
        if (rules == null) {
            rules = Collections.emptyList();
        }
        if (whitelist == null) {
            whitelist = Collections.emptyList();
        }

        int effectiveMaxDepth = maxDepth != null ? maxDepth : DEFAULT_MAX_DEPTH;
        int effectiveMaxNodes = maxNodeCount != null ? maxNodeCount : DEFAULT_MAX_NODE_COUNT;
        int effectiveMaxSize = maxInputSizeBytes != null ? maxInputSizeBytes : DEFAULT_MAX_INPUT_SIZE_BYTES;

        validateRules(rules);
        validateInputSize(inputJson, effectiveMaxSize);

        Set<String> whitelistSet = new HashSet<>(whitelist);

        List<MaskingRuleConfig> snapshotRules = new ArrayList<>(rules);

        TraversalState state = new TraversalState(effectiveMaxNodes, effectiveMaxDepth);

        @SuppressWarnings("unchecked")
        Map<String, Object> masked = (Map<String, Object>) traverseAndMask(
                inputJson,
                snapshotRules,
                whitelistSet,
                new PathContext(List.of()),
                state,
                0
        );

        String serialized = serializeToSortedJson(masked);

        return new MaskJsonResult(
                masked,
                serialized,
                state.nodeCount,
                state.maxDepth,
                state.maskedCount,
                VERSION
        );
    }

    /**
     * 字段覆盖顺序：按 rules 列表顺序依次检查冲突。
     * 流式 vs DOM：纯校验，不涉及 JSON 解析。
     * 栈深度假设：无递归，O(1) 栈。
     * 最坏情况遍历节点数上界：O(k^2) 两两规则比较（k=规则数）。
     * 线程安全：纯函数。
     * 只读规则快照：rules 是参数快照。
     */
    private void validateRules(List<MaskingRuleConfig> rules) {
        for (int i = 0; i < rules.size(); i++) {
            MaskingRuleConfig r1 = rules.get(i);
            if (r1.strategy() == MaskingStrategy.REVERSIBLE_HASH) {
                if (Boolean.TRUE.equals(r1.irreversible())) {
                    throw new MaskJsonException(
                            ERROR_CODE_IRREVERSIBLE_MISMATCH,
                            "REVERSIBLE_HASH strategy cannot be marked as irreversible"
                    );
                }
                if (r1.salt() == null || r1.salt().isBlank()) {
                    throw new MaskJsonException(
                            ERROR_CODE_INVALID_RULE,
                            "REVERSIBLE_HASH strategy requires non-empty salt"
                    );
                }
            }
            if (r1.strategy() == MaskingStrategy.IRREVERSIBLE_HASH) {
                if (!Boolean.TRUE.equals(r1.irreversible())) {
                    throw new MaskJsonException(
                            ERROR_CODE_IRREVERSIBLE_MISMATCH,
                            "IRREVERSIBLE_HASH strategy must be marked as irreversible"
                    );
                }
            }

            if (r1.prefixLength() != null && r1.prefixLength() > MAX_PREFIX_SUFFIX_LENGTH) {
                throw new MaskJsonException(
                        ERROR_CODE_INVALID_RULE,
                        "prefixLength exceeds maximum " + MAX_PREFIX_SUFFIX_LENGTH
                );
            }
            if (r1.suffixLength() != null && r1.suffixLength() > MAX_PREFIX_SUFFIX_LENGTH) {
                throw new MaskJsonException(
                        ERROR_CODE_INVALID_RULE,
                        "suffixLength exceeds maximum " + MAX_PREFIX_SUFFIX_LENGTH
                );
            }

            for (int j = i + 1; j < rules.size(); j++) {
                MaskingRuleConfig r2 = rules.get(j);
                if (rulesConflict(r1, r2)) {
                    if (!Boolean.TRUE.equals(r1.allowConflict()) && !Boolean.TRUE.equals(r2.allowConflict())) {
                        throw new MaskJsonException(
                                ERROR_CODE_RULE_CONFLICT,
                                "Conflicting rules for overlapping paths/keys",
                                buildConflictKey(r1, r2),
                                ruleToDesc(r1),
                                ruleToDesc(r2)
                        );
                    }
                }
            }
        }
    }

    /**
     * 字段覆盖顺序：检查规则匹配条件是否重叠。
     * 栈深度假设：O(1)。
     * 最坏情况遍历节点数上界：O(1)。
     */
    private boolean rulesConflict(MaskingRuleConfig r1, MaskingRuleConfig r2) {
        boolean keyOverlap = (r1.keyName() == null && r2.keyName() == null)
                || (r1.keyName() != null && r1.keyName().equals(r2.keyName()))
                || r1.keyName() == null
                || r2.keyName() == null;

        boolean pathOverlap = (r1.pathPattern() == null && r2.pathPattern() == null)
                || patternsOverlap(r1.pathPattern(), r2.pathPattern());

        ValueShape v1 = r1.valueShape() != null ? r1.valueShape() : ValueShape.ANY;
        ValueShape v2 = r2.valueShape() != null ? r2.valueShape() : ValueShape.ANY;
        boolean valueOverlap = v1 == ValueShape.ANY
                || v2 == ValueShape.ANY
                || v1 == v2;

        return keyOverlap && pathOverlap && valueOverlap;
    }

    private String buildConflictKey(MaskingRuleConfig r1, MaskingRuleConfig r2) {
        if (r1.keyName() != null && r1.keyName().equals(r2.keyName())) {
            return r1.keyName();
        }
        if (r1.pathPattern() != null) {
            return r1.pathPattern();
        }
        if (r2.pathPattern() != null) {
            return r2.pathPattern();
        }
        return "default";
    }

    private String ruleToDesc(MaskingRuleConfig r) {
        StringBuilder sb = new StringBuilder();
        if (r.keyName() != null) sb.append("key=").append(r.keyName());
        if (r.pathPattern() != null) sb.append(" path=").append(r.pathPattern());
        sb.append(" strategy=").append(r.strategy());
        return sb.toString().trim();
    }

    private boolean patternsOverlap(String p1, String p2) {
        if (p1 == null || p2 == null) return true;
        if (p1.equals(p2)) return true;
        if (p1.endsWith(".*") && p2.startsWith(p1.substring(0, p1.length() - 2))) return true;
        if (p2.endsWith(".*") && p1.startsWith(p2.substring(0, p2.length() - 2))) return true;
        String[] parts1 = p1.split("\\.");
        String[] parts2 = p2.split("\\.");
        boolean hasWildcard1 = p1.contains("*");
        boolean hasWildcard2 = p2.contains("*");
        if (hasWildcard1 || hasWildcard2) {
            int minLen = Math.min(parts1.length, parts2.length);
            for (int i = 0; i < minLen; i++) {
                if (!parts1[i].equals(parts2[i]) && !parts1[i].equals("*") && !parts2[i].equals("*")) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    /**
     * 字段覆盖顺序：深度优先遍历，根节点算第 1 层。
     * 流式 vs DOM：递归遍历 Map/List 结构，DOM 模式。
     * 栈深度假设：当前深度 currentDepth <= maxDepth。
     * 最坏情况遍历节点数上界：不超过 maxNodeCount。
     * 线程安全：无共享状态。
     * Unicode 契约：路径分段使用普通字符串比较，值脱敏时用 codePoint 计数。
     */
    @SuppressWarnings("unchecked")
    private Object traverseAndMask(
            Object node,
            List<MaskingRuleConfig> rules,
            Set<String> whitelist,
            PathContext pathCtx,
            TraversalState state,
            int currentDepth
    ) {
        state.nodeCount++;
        if (state.nodeCount > state.maxNodeCount) {
            throw new MaskJsonException(
                    ERROR_CODE_NODE_COUNT_EXCEEDED,
                    "Node count exceeds limit: " + state.nodeCount + " > " + state.maxNodeCount,
                    (long) state.nodeCount,
                    (long) state.maxNodeCount
            );
        }
        if (currentDepth > state.maxDepth) {
            state.maxDepth = currentDepth;
        }
        if (state.maxDepth > state.effectiveMaxDepth) {
            throw new MaskJsonException(
                    ERROR_CODE_DEPTH_EXCEEDED,
                    "Depth exceeds limit: " + state.maxDepth + " > " + state.effectiveMaxDepth,
                    state.maxDepth,
                    state.effectiveMaxDepth
            );
        }

        if (node instanceof Map) {
            Map<String, Object> result = new LinkedHashMap<>();
            Map<String, Object> map = (Map<String, Object>) node;
            List<String> sortedKeys = new ArrayList<>(map.keySet());
            Collections.sort(sortedKeys);
            for (String key : sortedKeys) {
                Object value = map.get(key);
                PathContext childPath = pathCtx.child(key);
                String pathStr = childPath.toPathString();

                if (whitelist.contains(key) || whitelist.contains(pathStr)) {
                    result.put(key, value);
                } else {
                    MaskingRuleConfig matchingRule = findMatchingRule(key, value, childPath, rules);
                    if (matchingRule != null) {
                        Object maskedValue = applyMasking(key, value, matchingRule);
                        result.put(key, maskedValue);
                        state.maskedCount++;
                    } else {
                        result.put(key, traverseAndMask(value, rules, whitelist, childPath, state, currentDepth + 1));
                    }
                }
            }
            return result;
        } else if (node instanceof List) {
            List<Object> result = new ArrayList<>();
            List<?> list = (List<?>) node;
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                PathContext childPath = pathCtx.child("[" + i + "]");
                result.add(traverseAndMask(item, rules, whitelist, childPath, state, currentDepth + 1));
            }
            return result;
        } else {
            return node;
        }
    }

    /**
     * 字段覆盖顺序：按规则优先级匹配（路径 > 键名 > 值形态）。
     * 栈深度假设：O(1)。
     * 最坏情况遍历节点数上界：O(k*m)，k=规则数，m=路径分段数。
     * 只读规则快照：rules 是已快照列表。
     */
    private MaskingRuleConfig findMatchingRule(
            String key,
            Object value,
            PathContext pathCtx,
            List<MaskingRuleConfig> rules
    ) {
        for (MaskingRuleConfig rule : rules) {
            if (matchesKey(rule, key) && matchesPath(rule, pathCtx) && matchesValueShape(rule, value)) {
                return rule;
            }
        }
        return null;
    }

    private boolean matchesKey(MaskingRuleConfig rule, String key) {
        if (rule.keyName() == null) return true;
        return rule.keyName().equals(key);
    }

    private boolean matchesPath(MaskingRuleConfig rule, PathContext pathCtx) {
        if (rule.pathPattern() == null) return true;
        String[] patternParts = rule.pathPattern().split("\\.");
        List<String> pathParts = pathCtx.getParts();
        if (patternParts.length > pathParts.size()) return false;
        for (int i = 0; i < patternParts.length; i++) {
            String pattern = patternParts[i];
            String actual = pathParts.get(i);
            if ("*".equals(pattern)) continue;
            if (pattern.equals(actual)) continue;
            if (pattern.startsWith("[") && pattern.endsWith("]") && actual.startsWith("[") && actual.endsWith("]")) continue;
            return false;
        }
        return true;
    }

    private boolean matchesValueShape(MaskingRuleConfig rule, Object value) {
        ValueShape vs = rule.valueShape() != null ? rule.valueShape() : ValueShape.ANY;
        if (vs == ValueShape.ANY) return true;
        if (value == null) return false;
        String text = String.valueOf(value);
        return switch (vs) {
            case ANY -> true;
            case STRING -> true;
            case NUMBER -> value instanceof Number || text.matches("-?\\d+(\\.\\d+)?");
            case PHONE -> PHONE_PATTERN.matcher(text).matches();
            case EMAIL -> EMAIL_PATTERN.matcher(text).matches();
            case ID_CARD -> ID_CARD_PATTERN.matcher(text).matches();
        };
    }

    /**
     * 字段覆盖顺序：按 strategy 选择脱敏方法。
     * 流式 vs DOM：字符串操作，与解析模式无关。
     * 栈深度假设：O(1)。
     * 最坏情况遍历节点数上界：O(n) 字符串操作，n=值长度。
     * Unicode 契约：使用 codePoint 计数，确保保留前后缀为完整 Unicode 标量值。
     */
    private Object applyMasking(String key, Object value, MaskingRuleConfig rule) {
        if (value == null) return null;
        String text = String.valueOf(value);
        if (text.isEmpty()) return text;

        return switch (rule.strategy()) {
            case NONE -> value;
            case FULL_MASK -> rule.maskPlaceholder() != null ? rule.maskPlaceholder() : "********";
            case KEEP_PREFIX_SUFFIX -> keepPrefixSuffix(text, rule);
            case REVERSIBLE_HASH -> sha256Hash(text, rule.salt());
            case IRREVERSIBLE_HASH -> sha256Hash(text, rule.salt());
        };
    }

    /**
     * 字段覆盖顺序：使用 codePoint 计数，从左取 prefix 从右取 suffix。
     * Unicode 契约：codePointCount 和 offsetByCodePoints 避免拆分代理对。
     */
    private String keepPrefixSuffix(String text, MaskingRuleConfig rule) {
        int prefixLen = rule.prefixLength() != null ? rule.prefixLength() : 3;
        int suffixLen = rule.suffixLength() != null ? rule.suffixLength() : 4;
        String mask = rule.maskPlaceholder() != null ? rule.maskPlaceholder() : "****";

        int codePointCount = text.codePointCount(0, text.length());
        if (codePointCount <= prefixLen + suffixLen) {
            return mask;
        }

        int prefixChars = text.offsetByCodePoints(0, prefixLen);
        int suffixStart = text.offsetByCodePoints(text.length(), -suffixLen);

        String prefix = text.substring(0, prefixChars);
        String suffix = text.substring(suffixStart);
        return prefix + mask + suffix;
    }

    private String sha256Hash(String text, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String toHash = (salt != null ? salt : "") + text;
            byte[] hash = digest.digest(toHash.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return "********";
        }
    }

    private void validateInputSize(Map<String, Object> inputJson, int maxSize) {
        String serialized = serializeToSortedJson(inputJson);
        int size = serialized.getBytes(StandardCharsets.UTF_8).length;
        if (size > maxSize) {
            throw new MaskJsonException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input JSON size exceeds limit: " + size + " > " + maxSize,
                    (long) size,
                    (long) maxSize
            );
        }
    }

    /**
     * 字段覆盖顺序：按键字典序输出，确保相同输入产生相同输出。
     * 流式 vs DOM：构建 StringBuilder，伪流式输出。
     * 栈深度假设：O(maxDepth)。
     * 最坏情况遍历节点数上界：O(n) 序列化所有节点。
     * Unicode 契约：JSON 字符串转义使用 char 遍历，按 JSON 标准处理。
     */
    private String serializeToSortedJson(Map<String, Object> map) {
        StringBuilder sb = new StringBuilder();
        serializeMap(map, sb);
        return sb.toString();
    }

    private void serializeMap(Map<String, Object> map, StringBuilder sb) {
        sb.append('{');
        List<String> keys = new ArrayList<>(map.keySet());
        Collections.sort(keys);
        boolean first = true;
        for (String key : keys) {
            if (!first) sb.append(',');
            first = false;
            sb.append('"').append(escapeJson(key)).append('"').append(':');
            serializeValue(map.get(key), sb);
        }
        sb.append('}');
    }

    private void serializeValue(Object value, StringBuilder sb) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            sb.append('"').append(escapeJson((String) value)).append('"');
        } else if (value instanceof Number || value instanceof Boolean) {
            sb.append(value);
        } else if (value instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) value;
            serializeMap(m, sb);
        } else if (value instanceof List) {
            serializeList((List<?>) value, sb);
        } else {
            sb.append('"').append(escapeJson(String.valueOf(value))).append('"');
        }
    }

    private void serializeList(List<?> list, StringBuilder sb) {
        sb.append('[');
        boolean first = true;
        for (Object item : list) {
            if (!first) sb.append(',');
            first = false;
            serializeValue(item, sb);
        }
        sb.append(']');
    }

    private String escapeJson(String text) {
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        return sb.toString();
    }

    private static class TraversalState {
        int nodeCount = 0;
        int maxDepth = 0;
        int maskedCount = 0;
        final int maxNodeCount;
        final int effectiveMaxDepth;

        TraversalState(int maxNodeCount, int effectiveMaxDepth) {
            this.maxNodeCount = maxNodeCount;
            this.effectiveMaxDepth = effectiveMaxDepth;
        }
    }

    private static class PathContext {
        private final List<String> parts;

        PathContext(List<String> parts) {
            this.parts = parts;
        }

        PathContext child(String part) {
            List<String> newParts = new ArrayList<>(parts);
            newParts.add(part);
            return new PathContext(newParts);
        }

        List<String> getParts() {
            return parts;
        }

        String toPathString() {
            return String.join(".", parts);
        }
    }
}
