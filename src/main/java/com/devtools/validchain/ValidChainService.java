package com.devtools.validchain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;

@Service
public class ValidChainService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_GRAPH_INVALID = "GRAPH_INVALID";
    private static final String ERROR_CODE_UNKNOWN_SNAPSHOT = "UNKNOWN_SNAPSHOT";
    private static final String ERROR_CODE_SNAPSHOT_REQUIRED = "SNAPSHOT_REQUIRED";

    private static final int MAX_BATCH_SIZE = 50;
    private static final int MAX_VIOLATIONS_PER_FIELD = 10;

    private final AtomicReference<Map<String, RuleSnapshot>> snapshots;
    private final RuleGraphValidator graphValidator;
    private final MessageResolver messageResolver;
    private final List<RuleExecutor> executors;

    public ValidChainService() {
        this.snapshots = new AtomicReference<>(new ConcurrentHashMap<>());
        this.graphValidator = new RuleGraphValidator();
        this.messageResolver = new DefaultMessageResolver();
        this.executors = List.of(new DefaultRuleExecutor());
    }

    public ValidChainService(MessageResolver messageResolver, List<RuleExecutor> executors) {
        this.snapshots = new AtomicReference<>(new ConcurrentHashMap<>());
        this.graphValidator = new RuleGraphValidator();
        this.messageResolver = messageResolver != null ? messageResolver : new DefaultMessageResolver();
        this.executors = executors != null ? executors : List.of(new DefaultRuleExecutor());
    }

    public void loadSnapshot(RuleSnapshot snapshot) {
        if (snapshot == null) {
            throw new ValidChainException(ERROR_CODE_NULL_INPUT, "snapshot cannot be null");
        }

        GraphValidationResult graphResult = graphValidator.validate(snapshot.rules());
        if (!graphResult.valid()) {
            throw new ValidChainException(ERROR_CODE_GRAPH_INVALID, graphResult.errorMessage());
        }

        String key = buildSnapshotKey(snapshot.snapshotId(), snapshot.version());
        Map<String, RuleSnapshot> current = new ConcurrentHashMap<>(snapshots.get());
        current.put(key, snapshot);
        snapshots.set(Collections.unmodifiableMap(current));
    }

    public ValidationResult validate(String snapshotId, String version, Map<String, Object> fieldValues, String locale) {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new ValidChainException(ERROR_CODE_SNAPSHOT_REQUIRED, "snapshotId is required");
        }

        RuleSnapshot snapshot = findSnapshot(snapshotId, version);
        if (snapshot == null) {
            throw new ValidChainException(ERROR_CODE_UNKNOWN_SNAPSHOT,
                    "No snapshot found for id=" + snapshotId + ", version=" + version);
        }

        ValidationContext context = new ValidationContext(fieldValues, locale);
        return executeRules(snapshot, context);
    }

    public List<ValidationResult> validateBatch(String snapshotId, String version,
                                                 List<Map<String, Object>> fieldValuesList, String locale) {
        if (fieldValuesList == null) {
            throw new ValidChainException(ERROR_CODE_NULL_INPUT, "fieldValuesList cannot be null");
        }
        if (fieldValuesList.size() > MAX_BATCH_SIZE) {
            throw new ValidChainException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<ValidationResult> results = new ArrayList<>(fieldValuesList.size());
        for (Map<String, Object> values : fieldValuesList) {
            results.add(validate(snapshotId, version, values, locale));
        }
        return results;
    }

    private RuleSnapshot findSnapshot(String snapshotId, String version) {
        Map<String, RuleSnapshot> map = snapshots.get();
        String key = buildSnapshotKey(snapshotId, version);
        RuleSnapshot snapshot = map.get(key);
        if (snapshot != null) {
            return snapshot;
        }
        String latestKey = buildSnapshotKey(snapshotId, null);
        return map.get(latestKey);
    }

    private String buildSnapshotKey(String snapshotId, String version) {
        return (snapshotId == null ? "default" : snapshotId) + ":" +
                (version == null ? "latest" : version);
    }

    private ValidationResult executeRules(RuleSnapshot snapshot, ValidationContext context) {
        List<RuleDefinition> sortedRules = sortRules(snapshot.rules());
        int totalRules = sortedRules.size();

        List<Violation> violations = new ArrayList<>();
        Set<String> dedupKeys = new HashSet<>();
        Map<String, Integer> fieldViolationCount = new HashMap<>();
        Set<String> shortCircuitedFields = new HashSet<>();

        int shortCircuited = 0;
        int executionOrder = 0;

        for (RuleDefinition rule : sortedRules) {
            if (rule.ruleType() == RuleType.FIELD
                    && shortCircuitedFields.contains(rule.targetField())) {
                shortCircuited++;
                continue;
            }

            RuleExecutor executor = findExecutor(rule);
            if (executor == null) {
                continue;
            }

            executionOrder++;

            boolean passed = executor.execute(rule, context);
            if (!passed) {
                String dedupKey = Violation.of(rule.targetField(), rule.ruleId(),
                        rule.errorCode(), null, executionOrder).dedupKey();

                if (dedupKeys.contains(dedupKey)) {
                    continue;
                }

                int fieldCount = fieldViolationCount.getOrDefault(rule.targetField(), 0);
                if (fieldCount >= MAX_VIOLATIONS_PER_FIELD) {
                    continue;
                }

                String message = messageResolver.resolve(
                        rule.messageKey() != null ? rule.messageKey() : rule.errorCode(),
                        context.getLocale(),
                        rule.messageParams()
                );

                Violation violation = Violation.of(
                        rule.targetField(),
                        rule.ruleId(),
                        rule.errorCode(),
                        message,
                        executionOrder
                );

                violations.add(violation);
                dedupKeys.add(dedupKey);
                fieldViolationCount.put(rule.targetField(), fieldCount + 1);

                if (rule.failFast() && rule.ruleType() == RuleType.FIELD) {
                    shortCircuitedFields.add(rule.targetField());
                }
            }
        }

        if (violations.isEmpty()) {
            return ValidationResult.success(totalRules);
        }

        List<Violation> sortedViolations = violations.stream()
                .sorted(Comparator.comparingInt(Violation::executionOrder))
                .toList();

        return ValidationResult.failed(totalRules, shortCircuited, sortedViolations);
    }

    private List<RuleDefinition> sortRules(List<RuleDefinition> rules) {
        return rules.stream()
                .sorted(Comparator
                        .comparing((RuleDefinition r) -> r.ruleType() == RuleType.FIELD ? 0 : 1)
                        .thenComparingInt(RuleDefinition::priority)
                        .thenComparing(RuleDefinition::ruleId))
                .toList();
    }

    private RuleExecutor findExecutor(RuleDefinition rule) {
        for (RuleExecutor executor : executors) {
            if (executor.supports(rule)) {
                return executor;
            }
        }
        return null;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxViolationsPerField() {
        return MAX_VIOLATIONS_PER_FIELD;
    }
}
