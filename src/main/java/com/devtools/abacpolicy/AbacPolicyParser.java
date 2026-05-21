package com.devtools.abacpolicy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * ABAC 策略文本解析器。
 * 仅接受方言子集 V1 的 JSON 占位格式，输出 Policy/Rule/Condition 对象。
 * 解析职责仅为文本→对象，不包含冲突检测/评分，避免与 Service 职责耦合。
 *
 * 方言子集 V1（JSON）：
 * {
 *   "dialect": "abac-dialect-v1.0.0",
 *   "id": "policy-id",
 *   "default": "DENY" | "ALLOW" | null,
 *   "rules": [
 *     { "id": "rule-id", "effect": "ALLOW"|"DENY", "priority": int,
 *       "when": <condition> }
 *   ]
 * }
 * 其中 condition：
 * - LEAF：{ "attribute": "subject.role", "op": "==", "value": "admin" }
 * - AND：{ "and": [ ... ] }
 * - OR：{ "or": [ ... ] }
 * 不支持 NOT/forall/exists/regex/集合操作；出现即 UNSUPPORTED_CONSTRUCT。
 *
 * 与任务 135 RBAC、137 OAuth2 scope 的差异：
 * - 135 使用 \t 分隔文本；本任务使用 JSON。
 * - 137 使用空格分隔字符串；本任务使用规则+条件树。
 * - 三包禁止跨包复写解析逻辑。
 */
public final class AbacPolicyParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AbacPolicyParser() {
    }

    /**
     * 中文说明：解析策略文本为 Policy 对象。
     * 解析阶段仅检查结构合法性与节点上界；属性类型匹配由 Service 层完成。
     *
     * @param policyId   调用方注入的策略标识
     * @param policyText 方言子集 V1 格式的 JSON 文本
     * @return 解析后的 Policy，永不为 null
     */
    public static Policy parse(String policyId, String policyText) {
        if (policyText == null || policyText.isBlank()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "empty policy text",
                    "policyText must not be empty");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(policyText);
        } catch (JsonProcessingException ex) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "invalid JSON",
                    ex.getOriginalMessage() == null ? "malformed JSON" : ex.getOriginalMessage());
        }
        if (root == null || !root.isObject()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "policy must be JSON object",
                    "root must be object");
        }
        JsonNode dialectNode = root.get("dialect");
        if (dialectNode != null) {
            String dv = dialectNode.asText();
            if (!AbacPolicyLimits.DIALECT_VERSION.equals(dv)) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "unsupported dialect",
                        "expected=" + AbacPolicyLimits.DIALECT_VERSION + ", got=" + dv);
            }
        }
        String id = root.hasNonNull("id") ? root.get("id").asText() : policyId;
        if (id == null || id.isEmpty()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "missing policy id",
                    "policy id must not be empty");
        }

        Policy.DefaultAction defaultAction = null;
        if (root.hasNonNull("default")) {
            String d = root.get("default").asText();
            defaultAction = switch (d) {
                case "ALLOW" -> Policy.DefaultAction.ALLOW;
                case "DENY" -> Policy.DefaultAction.DENY;
                default -> throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "invalid default",
                        "expected ALLOW or DENY, got=" + d);
            };
        }

        JsonNode rulesNode = root.get("rules");
        if (rulesNode == null || !rulesNode.isArray()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "missing rules array",
                    "rules must be array");
        }
        if (rulesNode.size() > AbacPolicyLimits.MAX_RULES_PER_POLICY) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.SIZE_REJECTED,
                    "too many rules",
                    "max=" + AbacPolicyLimits.MAX_RULES_PER_POLICY + ", actual=" + rulesNode.size());
        }
        Set<String> seenIds = new LinkedHashSet<>();
        List<Rule> rules = new ArrayList<>(rulesNode.size());
        int totalNodes = 0;
        for (JsonNode rn : rulesNode) {
            Rule r = parseRule(rn, seenIds);
            totalNodes += r.condition().nodeCount();
            if (totalNodes > AbacPolicyLimits.MAX_NODES_PER_POLICY) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.SIZE_REJECTED,
                        "too many condition nodes",
                        "max=" + AbacPolicyLimits.MAX_NODES_PER_POLICY);
            }
            if (r.condition().depth() > AbacPolicyLimits.MAX_NESTING_DEPTH) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.SIZE_REJECTED,
                        "condition nesting too deep",
                        "max=" + AbacPolicyLimits.MAX_NESTING_DEPTH);
            }
            rules.add(r);
        }
        return new Policy(id, defaultAction, rules);
    }

    /**
     * 中文说明：解析单条规则；不做属性类型校验，仅解析结构。
     */
    private static Rule parseRule(JsonNode rn, Set<String> seenIds) {
        if (!rn.isObject()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "rule must be object",
                    "");
        }
        JsonNode idNode = rn.get("id");
        if (idNode == null || idNode.asText().isEmpty()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "missing rule id",
                    "");
        }
        String rid = idNode.asText();
        if (!seenIds.add(rid)) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "duplicate rule id",
                    rid);
        }
        JsonNode effectNode = rn.get("effect");
        if (effectNode == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "missing effect",
                    "rule=" + rid);
        }
        Rule.Effect effect = switch (effectNode.asText()) {
            case "ALLOW" -> Rule.Effect.ALLOW;
            case "DENY" -> Rule.Effect.DENY;
            default -> throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "invalid effect",
                    "expected ALLOW or DENY, got=" + effectNode.asText());
        };
        int priority = rn.hasNonNull("priority") ? rn.get("priority").asInt() : 0;
        JsonNode whenNode = rn.get("when");
        if (whenNode == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "missing when",
                    "rule=" + rid);
        }
        Condition c = parseCondition(whenNode, rid);
        return new Rule(rid, effect, priority, c);
    }

    /**
     * 中文说明：递归解析条件节点。
     * 方言子集不支持 NOT/集合操作；不识别的字段组合以 UNSUPPORTED_CONSTRUCT 拒绝。
     */
    private static Condition parseCondition(JsonNode node, String ruleId) {
        if (node == null || node.isNull()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null condition",
                    "rule=" + ruleId);
        }
        if (!node.isObject()) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "condition must be object",
                    "rule=" + ruleId);
        }
        if (node.has("and")) {
            JsonNode arr = node.get("and");
            if (!arr.isArray() || arr.isEmpty()) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "empty and",
                        "rule=" + ruleId);
            }
            List<Condition> children = new ArrayList<>(arr.size());
            for (JsonNode c : arr) {
                children.add(parseCondition(c, ruleId));
            }
            return new Condition.And(children);
        }
        if (node.has("or")) {
            JsonNode arr = node.get("or");
            if (!arr.isArray() || arr.isEmpty()) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "empty or",
                        "rule=" + ruleId);
            }
            List<Condition> children = new ArrayList<>(arr.size());
            for (JsonNode c : arr) {
                children.add(parseCondition(c, ruleId));
            }
            return new Condition.Or(children);
        }
        if (node.has("not")) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.UNSUPPORTED_CONSTRUCT,
                    "NOT not supported",
                    "rule=" + ruleId);
        }
        if (node.has("attribute") && node.has("op") && node.has("value")) {
            String attr = node.get("attribute").asText();
            String opStr = node.get("op").asText();
            Condition.ComparisonOp op = Condition.ComparisonOp.from(opStr);
            if (op == null) {
                throw new AbacPolicyException(
                        AbacPolicyException.ErrorCode.INVALID_FORMAT,
                        "unknown op",
                        "op=" + opStr);
            }
            String value = node.get("value").asText();
            return new Condition.Leaf(attr, op, value);
        }
        throw new AbacPolicyException(
                AbacPolicyException.ErrorCode.UNSUPPORTED_CONSTRUCT,
                "unsupported condition shape",
                "rule=" + ruleId);
    }

    /**
     * 中文说明：将 Policy 对象序列化为不可变 JSON；用于 DOC 示例与测试构造，不包含任何动态字段。
     */
    public static String toJson(Policy policy) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("dialect", AbacPolicyLimits.DIALECT_VERSION);
        root.put("id", policy.id());
        if (policy.defaultAction() != null) {
            root.put("default", policy.defaultAction().name());
        }
        List<Map<String, Object>> rules = new ArrayList<>();
        for (Rule r : policy.rules()) {
            Map<String, Object> rm = new LinkedHashMap<>();
            rm.put("id", r.id());
            rm.put("effect", r.effect().name());
            rm.put("priority", r.priority());
            rm.put("when", serializeCondition(r.condition()));
            rules.add(rm);
        }
        root.put("rules", rules);
        try {
            return MAPPER.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "serialize failed",
                    e.getMessage());
        }
    }

    private static Object serializeCondition(Condition c) {
        return switch (c) {
            case Condition.Leaf l -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("attribute", l.attribute());
                m.put("op", l.op().name());
                m.put("value", l.value());
                yield m;
            }
            case Condition.And a -> Map.of("and", a.children().stream().map(AbacPolicyParser::serializeCondition).toList());
            case Condition.Or o -> Map.of("or", o.children().stream().map(AbacPolicyParser::serializeCondition).toList());
        };
    }
}
