package com.devtools.dnsrr;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class DnsParseService {

    public static final int DEFAULT_TTL = 3600;
    public static final int MAX_RECORDS_PER_REQUEST = 100;
    public static final int MAX_RDATA_LENGTH = 4096;
    public static final int MAX_TXT_CHARACTER_STRING = 255;
    public static final String DEFAULT_ORIGIN = "example.com.";

    private static final Pattern OWNER_PATTERN = Pattern.compile(
            "^(\\*\\.)?[a-zA-Z0-9_-]+(\\.[a-zA-Z0-9_-]+)*\\.?$"
    );

    public static final Pattern TTL_PATTERN = Pattern.compile("^\\d+$");

    public DnsParseService() {
    }

    public DnsRecord parseSingleRecord(String zoneLine, String origin, Integer defaultTtl, Integer entryIndex) {
        if (zoneLine == null || zoneLine.trim().isEmpty()) {
            throw new DnsParseException("EMPTY_RECORD", "记录为空", entryIndex);
        }

        String trimmedLine = zoneLine.trim();
        if (trimmedLine.startsWith(";")) {
            throw new DnsParseException("COMMENT_LINE", "注释行跳过", entryIndex);
        }

        String[] tokens = tokenizeZoneLine(trimmedLine);
        if (tokens.length < 3) {
            throw new DnsParseException("INSUFFICIENT_TOKENS",
                    "记录格式错误，至少需要 3 个字段，实际 " + tokens.length + " 个", entryIndex);
        }

        int pos = 0;
        String ownerToken = tokens[pos++];
        String normalizedOwner = normalizeOwner(ownerToken, origin, entryIndex);

        int ttl = defaultTtl != null ? defaultTtl : DEFAULT_TTL;
        boolean ttlFromDefault = true;

        if (TTL_PATTERN.matcher(tokens[pos]).matches()) {
            try {
                ttl = Integer.parseInt(tokens[pos]);
                if (ttl < 0 || ttl > 2147483647) {
                    throw new DnsParseException("INVALID_TTL",
                            "TTL 值超出有效范围 (0-2147483647): " + ttl, entryIndex, "ttl");
                }
                ttlFromDefault = false;
                pos++;
            } catch (NumberFormatException e) {
                throw new DnsParseException("INVALID_TTL",
                        "TTL 格式错误: " + tokens[pos], entryIndex, "ttl");
            }
        }

        String recordClass = "IN";
        if (tokens[pos].equalsIgnoreCase("IN") || tokens[pos].equalsIgnoreCase("CH") ||
            tokens[pos].equalsIgnoreCase("HS") || tokens[pos].equalsIgnoreCase("CS")) {
            recordClass = tokens[pos].toUpperCase();
            pos++;
            if (!"IN".equals(recordClass)) {
                throw new DnsParseException("UNSUPPORTED_CLASS",
                        "仅支持 IN 类，实际: " + recordClass, entryIndex, "class");
            }
        }

        if (pos >= tokens.length) {
            throw new DnsParseException("MISSING_TYPE", "缺少记录类型", entryIndex, "type");
        }

        String typeToken = tokens[pos++];
        DnsRecordType type = DnsRecordType.fromCode(typeToken);
        if (type == null) {
            throw new DnsParseException("UNSUPPORTED_TYPE",
                    "不支持的记录类型: " + typeToken, entryIndex, "type");
        }

        if (pos >= tokens.length) {
            throw new DnsParseException("MISSING_RDATA", "缺少 RDATA 数据", entryIndex, "rdata");
        }

        StringBuilder rdataBuilder = new StringBuilder();
        for (int i = pos; i < tokens.length; i++) {
            if (rdataBuilder.length() > 0) {
                rdataBuilder.append(" ");
            }
            rdataBuilder.append(tokens[i]);
        }

        String rdata = rdataBuilder.toString();
        int rdataLength = rdata.length();
        boolean txtTruncated = false;

        if (type == DnsRecordType.TXT && rdataLength > MAX_TXT_CHARACTER_STRING) {
            rdata = rdata.substring(0, MAX_TXT_CHARACTER_STRING);
            txtTruncated = true;
        }

        if (rdataLength > MAX_RDATA_LENGTH) {
            throw new DnsParseException("RDATA_TOO_LONG",
                    "RDATA 长度超出限制 " + MAX_RDATA_LENGTH + " 字节", entryIndex, "rdata");
        }

        String summary = generateTypeSummary(type, rdata);

        return DnsRecord.builder()
                .owner(ownerToken)
                .normalizedOwner(normalizedOwner)
                .ttl(ttl)
                .ttlFromDefault(ttlFromDefault)
                .recordClass(recordClass)
                .type(type)
                .rdata(rdata)
                .summary(summary)
                .txtTruncated(txtTruncated)
                .rdataLength(rdataLength)
                .build();
    }

    private String[] tokenizeZoneLine(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean escapeNext = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escapeNext) {
                current.append(c);
                escapeNext = false;
            } else if (c == '\\') {
                escapeNext = true;
            } else if (c == '"') {
                inQuotes = !inQuotes;
                current.append(c);
            } else if (!inQuotes && (c == ' ' || c == '\t')) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                    current.append(c);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens.toArray(new String[0]);
    }

    public String normalizeOwner(String owner, String origin, Integer entryIndex) {
        if (owner == null || owner.isEmpty()) {
            throw new DnsParseException("EMPTY_OWNER", "Owner 为空", entryIndex, "owner");
        }

        String effectiveOrigin = origin != null ? origin : DEFAULT_ORIGIN;
        if (!effectiveOrigin.endsWith(".")) {
            effectiveOrigin = effectiveOrigin + ".";
        }

        String result;
        if (owner.equals("@")) {
            result = effectiveOrigin;
        } else if (owner.endsWith(".")) {
            result = owner;
        } else {
            result = owner + "." + effectiveOrigin;
        }

        if (!OWNER_PATTERN.matcher(result).matches()) {
            throw new DnsParseException("INVALID_OWNER_FORMAT",
                    "Owner 格式无效: " + result, entryIndex, "owner");
        }

        return result.toLowerCase();
    }

    private String generateTypeSummary(DnsRecordType type, String rdata) {
        return switch (type) {
            case A -> "IPv4: " + truncateSummary(rdata, 40);
            case AAAA -> "IPv6: " + truncateSummary(rdata, 50);
            case CNAME -> "指向: " + truncateSummary(rdata, 60);
            case MX -> {
                String[] parts = rdata.split("\\s+", 2);
                if (parts.length >= 2) {
                    yield "优先级 " + parts[0] + ": " + truncateSummary(parts[1], 50);
                }
                yield "邮件交换: " + truncateSummary(rdata, 50);
            }
            case TXT -> "文本: " + truncateSummary(rdata, 80);
            case NS -> "DNS: " + truncateSummary(rdata, 60);
            case SRV -> {
                String[] parts = rdata.split("\\s+");
                if (parts.length >= 4) {
                    yield "优先级 " + parts[0] + " 权重 " + parts[1] + " 端口 " + parts[2] + ": " + truncateSummary(parts[3], 40);
                }
                yield "服务: " + truncateSummary(rdata, 60);
            }
            case CAA -> {
                String[] parts = rdata.split("\\s+", 3);
                if (parts.length >= 3) {
                    yield parts[1] + " " + parts[0] + ": " + truncateSummary(parts[2], 50);
                }
                yield "CAA: " + truncateSummary(rdata, 60);
            }
        };
    }

    private String truncateSummary(String s, int maxLen) {
        if (s == null) return "";
        if (s.length() <= maxLen) return s;
        return s.substring(0, maxLen) + "...";
    }

    public List<DnsConflict> detectConflicts(List<DnsRecord> records) {
        List<DnsConflict> conflicts = new ArrayList<>();
        Map<String, Map<DnsRecordType, Integer>> ownerTypeMap = new HashMap<>();
        Map<String, Integer> cnameOwnerMap = new HashMap<>();

        for (int i = 0; i < records.size(); i++) {
            DnsRecord record = records.get(i);
            if (record == null) continue;

            String owner = record.normalizedOwner();
            DnsRecordType type = record.type();

            if (type == DnsRecordType.CNAME) {
                if (cnameOwnerMap.containsKey(owner)) {
                    conflicts.add(new DnsConflict(
                            "DUPLICATE_CNAME",
                            cnameOwnerMap.get(owner),
                            i,
                            owner,
                            "CNAME",
                            "CNAME",
                            "同一 Owner 存在多个 CNAME 记录"
                    ));
                } else {
                    cnameOwnerMap.put(owner, i);
                }
            }

            Map<DnsRecordType, Integer> typeMap = ownerTypeMap.computeIfAbsent(owner, k -> new HashMap<>());
            if (typeMap.containsKey(type)) {
                conflicts.add(new DnsConflict(
                        "DUPLICATE_OWNER_TYPE",
                        typeMap.get(type),
                        i,
                        owner,
                        type.getCode(),
                        type.getCode(),
                        "同一 Owner 存在重复的 " + type.getCode() + " 记录"
                ));
            } else {
                typeMap.put(type, i);
            }

            if (type == DnsRecordType.CNAME && typeMap.size() > 1) {
                for (Map.Entry<DnsRecordType, Integer> entry : typeMap.entrySet()) {
                    if (entry.getKey() != DnsRecordType.CNAME) {
                        conflicts.add(new DnsConflict(
                                "CNAME_WITH_OTHER_TYPE",
                                entry.getValue(),
                                i,
                                owner,
                                entry.getKey().getCode(),
                                "CNAME",
                                "CNAME 记录不能与其他类型记录共存于同一 Owner"
                        ));
                    }
                }
            }

            if (type != DnsRecordType.CNAME && cnameOwnerMap.containsKey(owner)) {
                conflicts.add(new DnsConflict(
                        "CNAME_WITH_OTHER_TYPE",
                        cnameOwnerMap.get(owner),
                        i,
                        owner,
                        "CNAME",
                        type.getCode(),
                        "CNAME 记录不能与其他类型记录共存于同一 Owner"
                ));
            }
        }

        return conflicts;
    }

    public BatchParseResult parseBatchRecords(List<String> zoneLines, String origin, Integer defaultTtl, boolean failFast) {
        if (zoneLines.size() > MAX_RECORDS_PER_REQUEST) {
            throw new DnsParseException("BATCH_TOO_LARGE",
                    "批量记录数超出限制: " + zoneLines.size() + " > " + MAX_RECORDS_PER_REQUEST);
        }

        List<DnsRecord> successRecords = new ArrayList<>();
        List<ParseError> errors = new ArrayList<>();

        for (int i = 0; i < zoneLines.size(); i++) {
            try {
                DnsRecord record = parseSingleRecord(zoneLines.get(i), origin, defaultTtl, i);
                successRecords.add(record);
            } catch (DnsParseException e) {
                errors.add(new ParseError(i, e.getErrorCode(), e.getMessage(), e.getErrorComponent()));
                if (failFast) {
                    break;
                }
            }
        }

        List<DnsConflict> conflicts = detectConflicts(successRecords);

        return new BatchParseResult(successRecords, errors, conflicts,
                successRecords.size(), errors.size(), zoneLines.size());
    }

    public record BatchParseResult(
            List<DnsRecord> successRecords,
            List<ParseError> errors,
            List<DnsConflict> conflicts,
            int successCount,
            int errorCount,
            int totalCount
    ) {
        public boolean hasConflicts() { return !conflicts.isEmpty(); }
        public boolean hasErrors() { return !errors.isEmpty(); }
    }

    public record ParseError(
            int entryIndex,
            String errorCode,
            String errorMessage,
            String errorComponent
    ) {
    }
}
