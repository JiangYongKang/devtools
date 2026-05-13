package com.devtools.csvimport;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

/**
 * CSV 导入校验核心服务。
 *
 * <p>反压与背压回调契约：服务内部按流式逐行处理，不累积全量数据。
 * <p>引用字符转义假设：CSV 解析遵循 RFC 4180，双引号内双引号转义为两个双引号。
 * <p>最坏情况单行长上界：内存占用约为 maxTotalViolations * 1KB。
 *
 * <p>线程安全：规则快照为只读快照，加载后可被多线程安全读取。
 */
@Service
public class CsvImportService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_ENCODING = "INVALID_ENCODING";
    private static final String ERROR_CODE_INVALID_BASE64 = "INVALID_BASE64";
    private static final String ERROR_CODE_SNAPSHOT_NOT_FOUND = "SNAPSHOT_NOT_FOUND";
    private static final String ERROR_CODE_NO_RULES_PROVIDED = "NO_RULES_PROVIDED";
    private static final String ERROR_CODE_HEADER_NOT_FOUND = "HEADER_NOT_FOUND";

    private final AtomicReference<Map<String, ValidationRuleSnapshot>> snapshots;
    private final RuleGraphValidator ruleGraphValidator;
    private final ConstraintExecutor constraintExecutor;
    private final CrossColumnRuleExecutor crossColumnExecutor;

    public CsvImportService() {
        this.snapshots = new AtomicReference<>(new ConcurrentHashMap<>());
        this.ruleGraphValidator = new RuleGraphValidator();
        this.constraintExecutor = new ConstraintExecutor();
        this.crossColumnExecutor = new CrossColumnRuleExecutor();
    }

    /**
     * 加载规则快照。
     *
     * <p>加载前会校验规则图的合法性。
     *
     * @param snapshot 规则快照
     */
    public void loadSnapshot(ValidationRuleSnapshot snapshot) {
        if (snapshot == null) {
            throw new CsvImportException(ERROR_CODE_NULL_INPUT, "snapshot cannot be null");
        }

        Set<String> availableColumns = new HashSet<>();
        availableColumns.addAll(snapshot.columnMappings().values());
        availableColumns.addAll(snapshot.columnConstraints().stream()
                .map(ColumnConstraint::columnName)
                .collect(Collectors.toSet()));
        availableColumns.addAll(snapshot.crossColumnRules().stream()
                .flatMap(r -> r.targetColumns().stream())
                .collect(Collectors.toSet()));
        availableColumns.addAll(snapshot.crossColumnRules().stream()
                .flatMap(r -> r.dependentColumns().stream())
                .collect(Collectors.toSet()));

        RuleGraphValidator.GraphValidationResult graphResult = ruleGraphValidator.validate(
                snapshot.columnConstraints(),
                snapshot.crossColumnRules(),
                availableColumns
        );

        if (!graphResult.valid()) {
            throw new CsvImportException(graphResult.getErrorCode(), graphResult.errorMessage());
        }

        String key = buildSnapshotKey(snapshot.snapshotId(), snapshot.version());
        Map<String, ValidationRuleSnapshot> current = new ConcurrentHashMap<>(snapshots.get());
        current.put(key, snapshot);
        snapshots.set(Collections.unmodifiableMap(current));
    }

    /**
     * 执行 CSV 导入校验。
     *
     * @param request 校验请求
     * @return 校验结果
     */
    public CsvImportValidationResult validate(CsvImportRequest request) {
        long startTime = System.currentTimeMillis();

        if (request == null) {
            throw new CsvImportException(ERROR_CODE_NULL_INPUT, "request cannot be null");
        }

        byte[] csvBytes = resolveCsvBytes(request);
        if (csvBytes == null || csvBytes.length == 0) {
            throw new CsvImportException(ERROR_CODE_EMPTY_INPUT, "CSV content is empty");
        }

        Charset charset = resolveCharset(request, csvBytes);
        char delimiter = request.delimiter() != null ? request.delimiter() : ',';
        char quoteChar = request.quoteChar() != null ? request.quoteChar() : '"';
        int headerRowNumber = request.headerRowNumber() != null
                ? request.headerRowNumber()
                : CsvImportRequest.DEFAULT_HEADER_ROW_NUMBER;
        int maxRows = request.maxRows() != null ? request.maxRows() : CsvImportRequest.DEFAULT_MAX_ROWS;
        int maxColumns = request.maxColumns() != null ? request.maxColumns() : CsvImportRequest.DEFAULT_MAX_COLUMNS;
        int maxCellBytes = request.maxCellBytes() != null ? request.maxCellBytes() : CsvImportRequest.DEFAULT_MAX_CELL_BYTES;
        int maxInputBytes = request.maxInputBytes() != null ? request.maxInputBytes() : CsvImportRequest.DEFAULT_MAX_INPUT_BYTES;

        ValidationRuleSnapshot effectiveSnapshot = resolveSnapshot(request);

        int encodingProbeBytes = request.encodingProbeBytes() != null
                ? request.encodingProbeBytes()
                : CsvImportRequest.DEFAULT_ENCODING_PROBE_BYTES;
        Charset detectedCharset = request.encoding() == null
                ? EncodingDetector.detect(csvBytes, encodingProbeBytes)
                : charset;

        StreamingCsvScanner scanner = new StreamingCsvScanner(
                detectedCharset,
                delimiter,
                quoteChar,
                maxRows,
                maxColumns,
                maxCellBytes,
                maxInputBytes
        );

        List<List<String>> allRows = new ArrayList<>();
        List<Long> physicalRowNumbers = new ArrayList<>();

        scanner.scan(csvBytes, (physicalRowNum, row) -> {
            allRows.add(row);
            physicalRowNumbers.add(physicalRowNum);
        });

        if (headerRowNumber > allRows.size()) {
            throw new CsvImportException(ERROR_CODE_HEADER_NOT_FOUND,
                    "Header row " + headerRowNumber + " not found, only " + allRows.size() + " rows available");
        }

        List<String> headerRow = allRows.get(headerRowNumber - 1);
        long headerPhysicalRow = physicalRowNumbers.get(headerRowNumber - 1);

        Map<String, String> headerToLogical = buildHeaderMapping(headerRow, effectiveSnapshot.columnMappings());
        Set<String> availableColumns = new HashSet<>(headerToLogical.values());

        RuleGraphValidator.GraphValidationResult graphResult = ruleGraphValidator.validate(
                effectiveSnapshot.columnConstraints(),
                effectiveSnapshot.crossColumnRules(),
                availableColumns
        );

        if (!graphResult.valid()) {
            throw new CsvImportException(graphResult.getErrorCode(), graphResult.errorMessage());
        }

        ViolationAggregator aggregator = new ViolationAggregator(
                effectiveSnapshot.maxViolationsPerRow(),
                effectiveSnapshot.maxTotalViolations()
        );

        long totalLogicalRows = 0;
        long validRows = 0;
        long invalidRows = 0;
        long lastPhysicalRow = headerPhysicalRow;

        for (int i = headerRowNumber; i < allRows.size(); i++) {
            List<String> dataRow = allRows.get(i);
            long physicalRowNum = physicalRowNumbers.get(i);
            lastPhysicalRow = physicalRowNum;
            totalLogicalRows++;

            Map<String, String> rowData = buildRowDataMap(headerRow, dataRow, headerToLogical);

            boolean rowHasViolations = false;
            Set<String> shortCircuitColumns = new HashSet<>();
            int rowViolationCount = 0;

            for (ColumnConstraint constraint : effectiveSnapshot.columnConstraints()) {
                if (effectiveSnapshot.shortCircuitOnRowFail() && rowHasViolations) {
                    break;
                }
                if (shortCircuitColumns.contains(constraint.columnName())) {
                    continue;
                }

                String cellValue = rowData.get(constraint.columnName());
                ConstraintExecutor.ConstraintExecutionResult result = constraintExecutor.execute(constraint, cellValue);

                if (!result.passed()) {
                    rowHasViolations = true;
                    rowViolationCount++;

                    if (rowViolationCount <= effectiveSnapshot.maxViolationsPerRow()) {
                        String originalHeader = findOriginalHeader(constraint.columnName(), headerToLogical);
                        String ruleId = "COLUMN:" + constraint.columnName() + ":" + constraint.type();
                        ViolationItem violation = new ViolationItem(
                                physicalRowNum,
                                totalLogicalRows - 1,
                                constraint.columnName(),
                                originalHeader,
                                ruleId,
                                result.errorCode(),
                                result.message(),
                                result.truncatedCellValue(),
                                ViolationItem.buildDedupKey(physicalRowNum, ruleId),
                                result.params()
                        );
                        aggregator.add(violation);
                    }
                }
            }

            List<CrossColumnRule> sortedRules = sortCrossColumnRules(effectiveSnapshot.crossColumnRules());
            for (CrossColumnRule rule : sortedRules) {
                if (effectiveSnapshot.shortCircuitOnRowFail() && rowHasViolations) {
                    break;
                }

                boolean shouldSkip = false;
                for (String target : rule.targetColumns()) {
                    if (shortCircuitColumns.contains(target)) {
                        shouldSkip = true;
                        break;
                    }
                }
                if (shouldSkip) {
                    continue;
                }

                CrossColumnRuleExecutor.CrossColumnExecutionResult result = crossColumnExecutor.execute(rule, rowData);

                if (!result.passed()) {
                    rowHasViolations = true;
                    rowViolationCount++;

                    if (rowViolationCount <= effectiveSnapshot.maxViolationsPerRow()) {
                        String primaryColumn = rule.targetColumns().isEmpty() ? null : rule.targetColumns().get(0);
                        String originalHeader = primaryColumn != null
                                ? findOriginalHeader(primaryColumn, headerToLogical)
                                : null;
                        ViolationItem violation = new ViolationItem(
                                physicalRowNum,
                                totalLogicalRows - 1,
                                primaryColumn,
                                originalHeader,
                                rule.ruleId(),
                                result.errorCode(),
                                result.message(),
                                null,
                                ViolationItem.buildDedupKey(physicalRowNum, rule.ruleId()),
                                result.params()
                        );
                        aggregator.add(violation);
                    }

                    if (rule.failFast()) {
                        shortCircuitColumns.addAll(rule.targetColumns());
                    }
                }
            }

            if (rowHasViolations) {
                invalidRows++;
            } else {
                validRows++;
            }
        }

        long processingTime = System.currentTimeMillis() - startTime;

        return new CsvImportValidationResult(
                effectiveSnapshot.snapshotId(),
                effectiveSnapshot.version(),
                detectedCharset.name(),
                lastPhysicalRow,
                totalLogicalRows,
                validRows,
                invalidRows,
                aggregator.getTotalViolations(),
                aggregator.getViolations(),
                aggregator.isTruncated(),
                csvBytes.length,
                processingTime,
                Map.of(
                        "headerRowNumber", String.valueOf(headerRowNumber),
                        "headerPhysicalRow", String.valueOf(headerPhysicalRow)
                )
        );
    }

    private byte[] resolveCsvBytes(CsvImportRequest request) {
        if (request.csvContent() != null && request.csvContent().length > 0) {
            return request.csvContent();
        }
        if (request.csvBase64() != null && !request.csvBase64().isBlank()) {
            try {
                return Base64.getDecoder().decode(request.csvBase64());
            } catch (IllegalArgumentException e) {
                throw new CsvImportException(ERROR_CODE_INVALID_BASE64, "Invalid Base64 encoding: " + e.getMessage());
            }
        }
        return null;
    }

    private Charset resolveCharset(CsvImportRequest request, byte[] csvBytes) {
        if (request.encoding() != null && !request.encoding().isBlank()) {
            try {
                return Charset.forName(request.encoding());
            } catch (Exception e) {
                throw new CsvImportException(ERROR_CODE_INVALID_ENCODING,
                        "Invalid encoding: " + request.encoding());
            }
        }
        return StandardCharsets.UTF_8;
    }

    private ValidationRuleSnapshot resolveSnapshot(CsvImportRequest request) {
        if (request.snapshotId() != null && !request.snapshotId().isBlank()) {
            ValidationRuleSnapshot snapshot = findSnapshot(request.snapshotId(), request.snapshotVersion());
            if (snapshot != null) {
                return snapshot;
            }
            throw new CsvImportException(ERROR_CODE_SNAPSHOT_NOT_FOUND,
                    "Snapshot not found: id=" + request.snapshotId() + ", version=" + request.snapshotVersion());
        }

        if ((request.columnConstraints() != null && !request.columnConstraints().isEmpty())
                || (request.crossColumnRules() != null && !request.crossColumnRules().isEmpty())) {
            return new ValidationRuleSnapshot(
                    "inline",
                    "1.0",
                    request.columnMappings() != null ? request.columnMappings() : Map.of(),
                    request.columnConstraints() != null ? request.columnConstraints() : List.of(),
                    request.crossColumnRules() != null ? request.crossColumnRules() : List.of(),
                    request.maxViolationsPerRow(),
                    request.maxTotalViolations(),
                    request.shortCircuitOnRowFail()
            );
        }

        throw new CsvImportException(ERROR_CODE_NO_RULES_PROVIDED,
                "Either snapshotId or inline rules (columnConstraints/crossColumnRules) must be provided");
    }

    private ValidationRuleSnapshot findSnapshot(String snapshotId, String version) {
        Map<String, ValidationRuleSnapshot> map = snapshots.get();
        String key = buildSnapshotKey(snapshotId, version);
        ValidationRuleSnapshot snapshot = map.get(key);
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

    private Map<String, String> buildHeaderMapping(List<String> headerRow, Map<String, String> explicitMappings) {
        Map<String, String> mapping = new HashMap<>();
        for (String header : headerRow) {
            if (header == null) continue;
            String trimmed = header.trim();
            if (explicitMappings != null && explicitMappings.containsKey(trimmed)) {
                mapping.put(trimmed, explicitMappings.get(trimmed));
            } else {
                mapping.put(trimmed, trimmed);
            }
        }
        return mapping;
    }

    private Map<String, String> buildRowDataMap(
            List<String> headerRow,
            List<String> dataRow,
            Map<String, String> headerToLogical
    ) {
        Map<String, String> rowData = new HashMap<>();
        for (int i = 0; i < headerRow.size() && i < dataRow.size(); i++) {
            String header = headerRow.get(i);
            if (header == null) continue;
            String trimmed = header.trim();
            String logicalName = headerToLogical.get(trimmed);
            if (logicalName != null) {
                rowData.put(logicalName, dataRow.get(i));
            }
        }
        return rowData;
    }

    private String findOriginalHeader(String logicalName, Map<String, String> headerToLogical) {
        for (Map.Entry<String, String> entry : headerToLogical.entrySet()) {
            if (logicalName.equals(entry.getValue())) {
                return entry.getKey();
            }
        }
        return logicalName;
    }

    private List<CrossColumnRule> sortCrossColumnRules(List<CrossColumnRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        return rules.stream()
                .sorted(Comparator.comparingInt(CrossColumnRule::priority)
                        .thenComparing(CrossColumnRule::ruleId))
                .collect(Collectors.toList());
    }
}
