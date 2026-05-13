package com.devtools.validchain;

import java.util.*;
import java.util.stream.Collectors;

public class RuleGraphValidator {

    public GraphValidationResult validate(List<RuleDefinition> rules) {
        if (rules == null || rules.isEmpty()) {
            return GraphValidationResult.success();
        }

        Map<String, RuleDefinition> ruleMap = rules.stream()
                .collect(Collectors.toMap(RuleDefinition::ruleId, r -> r));

        List<String> cycleRules = detectCycle(ruleMap);
        if (!cycleRules.isEmpty()) {
            return GraphValidationResult.cycle(cycleRules);
        }

        List<String> unreachable = detectUnreachable(rules, ruleMap);
        if (!unreachable.isEmpty()) {
            return GraphValidationResult.unreachable(unreachable);
        }

        return GraphValidationResult.success();
    }

    private List<String> detectCycle(Map<String, RuleDefinition> ruleMap) {
        Set<String> visited = new HashSet<>();
        Set<String> recStack = new HashSet<>();
        List<String> cyclePath = new ArrayList<>();

        for (String ruleId : ruleMap.keySet()) {
            if (hasCycle(ruleId, ruleMap, visited, recStack, cyclePath)) {
                return cyclePath;
            }
        }

        return List.of();
    }

    private boolean hasCycle(String ruleId, Map<String, RuleDefinition> ruleMap,
                             Set<String> visited, Set<String> recStack, List<String> cyclePath) {
        if (recStack.contains(ruleId)) {
            cyclePath.add(ruleId);
            return true;
        }
        if (visited.contains(ruleId)) {
            return false;
        }

        visited.add(ruleId);
        recStack.add(ruleId);
        cyclePath.add(ruleId);

        RuleDefinition rule = ruleMap.get(ruleId);
        if (rule != null && rule.dependentFields() != null) {
            for (String depField : rule.dependentFields()) {
                String depRuleId = findRuleByField(depField, ruleMap);
                if (depRuleId != null && hasCycle(depRuleId, ruleMap, visited, recStack, cyclePath)) {
                    return true;
                }
            }
        }

        recStack.remove(ruleId);
        cyclePath.remove(cyclePath.size() - 1);
        return false;
    }

    private String findRuleByField(String fieldName, Map<String, RuleDefinition> ruleMap) {
        for (RuleDefinition rule : ruleMap.values()) {
            if (fieldName.equals(rule.targetField())) {
                return rule.ruleId();
            }
        }
        return null;
    }

    private List<String> detectUnreachable(List<RuleDefinition> rules, Map<String, RuleDefinition> ruleMap) {
        Set<String> reachable = new HashSet<>();

        Set<String> fieldRules = rules.stream()
                .filter(r -> r.ruleType() == RuleType.FIELD)
                .map(RuleDefinition::ruleId)
                .collect(Collectors.toSet());

        for (String ruleId : fieldRules) {
            traverseReachable(ruleId, ruleMap, reachable);
        }

        List<String> unreachable = new ArrayList<>();
        for (RuleDefinition rule : rules) {
            if (!reachable.contains(rule.ruleId())) {
                unreachable.add(rule.ruleId());
            }
        }

        return unreachable;
    }

    private void traverseReachable(String ruleId, Map<String, RuleDefinition> ruleMap, Set<String> reachable) {
        if (reachable.contains(ruleId)) {
            return;
        }
        reachable.add(ruleId);

        RuleDefinition rule = ruleMap.get(ruleId);
        if (rule != null && rule.dependentFields() != null) {
            for (String depField : rule.dependentFields()) {
                String depRuleId = findRuleByField(depField, ruleMap);
                if (depRuleId != null) {
                    traverseReachable(depRuleId, ruleMap, reachable);
                }
            }
        }
    }
}
