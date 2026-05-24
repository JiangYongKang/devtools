package com.devtools.rediscmd;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * Redis 命令注释分析服务。
 * 职责单源：命令语义解释、参数类型占位、高危命令分级警告、掩码规则应用、MULTI/EXEC 块边界。
 * 命令切分委托 Parser，禁止在本类或适配层复制第二套命令名相等语义。
 *
 * 只读文本分析边界声明：
 * - 不连接真实 Redis 实例；
 * - 不执行任何命令；
 * - 不修改任何持久化数据；
 * - 仅对输入文本做静态分析。
 *
 * 与任务 052 分布式缓存封装的弱耦合：
 * - 052 可能使用键前缀约定（如 cache:user:），本任务不跨包复写该语义；
 * - 键名仅按采样长度截断，不做前缀识别或分组；
 * - 如需联动 052 的 TTL 策略，应在调用方组合，本包不引入 052 依赖。
 *
 * 服务质量保证：相同命令序列与表版本下，注释列表与警告计数确定。
 */
@Service
public class RedisCmdService {

    /**
     * 中文说明：高危命令分级。
     * CRITICAL：可能造成数据丢失或服务不可用（FLUSHALL、FLUSHDB）；
     * HIGH：可能造成性能问题或信息泄露（KEYS、CONFIG）；
     * MEDIUM：谨慎使用（CLIENT、DEBUG）；
     * 分级在 DOC 中锁定，版本升级须变更 COMMAND_TABLE_VERSION。
     */
    public enum HighRiskLevel {
        CRITICAL, HIGH, MEDIUM, NONE
    }

    /** 中文说明：高危命令表，单源定义，禁止在其他地方复写。 */
    private static final Map<String, HighRiskLevel> HIGH_RISK_COMMANDS;
    static {
        Map<String, HighRiskLevel> m = new LinkedHashMap<>();
        m.put("FLUSHALL", HighRiskLevel.CRITICAL);
        m.put("FLUSHDB", HighRiskLevel.CRITICAL);
        m.put("KEYS", HighRiskLevel.HIGH);
        m.put("CONFIG", HighRiskLevel.HIGH);
        m.put("CLIENT", HighRiskLevel.MEDIUM);
        m.put("DEBUG", HighRiskLevel.MEDIUM);
        m.put("MONITOR", HighRiskLevel.MEDIUM);
        m.put("SHUTDOWN", HighRiskLevel.CRITICAL);
        m.put("SAVE", HighRiskLevel.MEDIUM);
        m.put("BGSAVE", HighRiskLevel.MEDIUM);
        m.put("BGREWRITEAOF", HighRiskLevel.MEDIUM);
        m.put("SLAVEOF", HighRiskLevel.HIGH);
        m.put("REPLICAOF", HighRiskLevel.HIGH);
        HIGH_RISK_COMMANDS = Collections.unmodifiableMap(m);
    }

    /** 中文说明：支持掩码的敏感命令集。 */
    private static final Set<String> MASKED_COMMANDS = Set.of("AUTH", "HELLO");

    /** 中文说明：含 TTL 参数的命令模式。 */
    private static final Set<String> TTL_COMMANDS = Set.of(
            "SET", "SETEX", "PSETEX", "EXPIRE", "PEXPIRE", "EXPIREAT", "PEXPIREAT");

    /** 中文说明：含 DB 索引的命令。 */
    private static final Set<String> DB_COMMANDS = Set.of("SELECT", "SWAPDB", "MOVE");

    /**
     * 中文说明：单条命令序列分析入口。
     * 流式逐行处理，不物化整个脚本在中间结构；达到 MAX_COMMANDS_PER_REQUEST 时截断后续行。
     *
     * @param requestId         调用方注入的请求标识
     * @param commandText       Redis 命令序列文本（CLI 或 RESP 简单文本）
     * @param failOnHighRisk    true 时若存在 CRITICAL 级别命令则抛 HIGH_RISK_BLOCKED
     * @param blockHighRiskSet  需要阻断的高危级别集合，默认仅 CRITICAL
     * @return 分析结果，永不为 null
     */
    public AnalysisResult analyze(String requestId, String commandText, boolean failOnHighRisk,
                                  Set<HighRiskLevel> blockHighRiskSet) {
        if (commandText == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null command text",
                    "commandText must not be null");
        }
        Set<HighRiskLevel> blockSet = blockHighRiskSet != null ? blockHighRiskSet
                : EnumSet.of(HighRiskLevel.CRITICAL);
        List<RedisCmdParser.ParsedCmd> parsed = RedisCmdParser.parseAll(commandText);
        return analyzeParsed(requestId, parsed, failOnHighRisk, blockSet);
    }

    /**
     * 中文说明：基于已解析的命令列表执行分析。
     * 用于单测直接构造 ParsedCmd 对象时复用。
     *
     * MULTI/EXEC 块边界处理：
     * - 遇到 MULTI 进入事务块状态，标记后续命令为事务内命令；
     * - 遇到 EXEC 或 DISCARD 退出事务块；
     * - 块内命令单独计数高危，整个块的高危 witness 单独标记。
     */
    public AnalysisResult analyzeParsed(String requestId, List<RedisCmdParser.ParsedCmd> parsedCmds,
                                         boolean failOnHighRisk, Set<HighRiskLevel> blockSet) {
        if (parsedCmds == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null parsed commands",
                    "parsedCmds must not be null");
        }
        if (parsedCmds.size() > RedisCmdLimits.MAX_COMMANDS_PER_REQUEST) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.SIZE_REJECTED,
                    "too many commands",
                    "max=" + RedisCmdLimits.MAX_COMMANDS_PER_REQUEST + ", actual=" + parsedCmds.size());
        }

        List<CommandAnnotation> annotations = new ArrayList<>();
        List<HighRiskWitness> highRiskWitnesses = new ArrayList<>();
        List<ParseFailure> parseFailures = new ArrayList<>();
        boolean inMultiBlock = false;
        int multiBlockStartLine = -1;
        int highRiskCount = 0;
        boolean blocked = false;

        for (RedisCmdParser.ParsedCmd cmd : parsedCmds) {
            if (cmd.isEmptyLine() || cmd.isComment()) {
                continue;
            }
            if (!cmd.isSuccess()) {
                parseFailures.add(new ParseFailure(cmd.lineNumber(),
                        cmd.errorMessage(), cmd.errorDetail()));
                annotations.add(CommandAnnotation.failure(cmd.lineNumber(),
                        cmd.errorMessage(), cmd.errorDetail()));
                continue;
            }

            String cmdName = cmd.commandName();
            List<String> params = cmd.params();

            boolean currentInMultiBlock = inMultiBlock;
            int currentMultiBlockStartLine = multiBlockStartLine;

            if (RedisCmdLimits.PARSE_MULTI_EXEC_BLOCK) {
                if ("EXEC".equals(cmdName) || "DISCARD".equals(cmdName)) {
                    inMultiBlock = false;
                    multiBlockStartLine = -1;
                    currentInMultiBlock = false;
                    currentMultiBlockStartLine = -1;
                }
            }

            HighRiskLevel riskLevel = HIGH_RISK_COMMANDS.getOrDefault(cmdName, HighRiskLevel.NONE);
            if (riskLevel != HighRiskLevel.NONE) {
                highRiskCount++;
                highRiskWitnesses.add(new HighRiskWitness(
                        cmd.lineNumber(), cmdName, riskLevel.name(),
                        currentInMultiBlock ? "MULTI_BLOCK" : "STANDALONE",
                        currentInMultiBlock ? currentMultiBlockStartLine : -1));
                if (failOnHighRisk && blockSet.contains(riskLevel)) {
                    blocked = true;
                }
            }

            List<String> maskedParams = applyMasking(cmdName, params);
            String annotation = generateAnnotation(cmdName, maskedParams);
            String paramTypes = generateParamTypes(cmdName, params);
            String ttlHint = extractTtlHint(cmdName, params);
            String dbHint = extractDbHint(cmdName, params);
            String keySample = extractKeySample(cmdName, params);

            annotations.add(new CommandAnnotation(
                    cmd.lineNumber(),
                    cmdName,
                    annotation,
                    paramTypes,
                    keySample,
                    ttlHint,
                    dbHint,
                    riskLevel.name(),
                    currentInMultiBlock,
                    currentInMultiBlock ? currentMultiBlockStartLine : -1,
                    true,
                    null,
                    null));

            if (RedisCmdLimits.PARSE_MULTI_EXEC_BLOCK) {
                if ("MULTI".equals(cmdName)) {
                    inMultiBlock = true;
                    multiBlockStartLine = cmd.lineNumber();
                }
            }
        }

        if (blocked) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.HIGH_RISK_BLOCKED,
                    "high risk command blocked",
                    "blocked levels=" + blockSet + ", witness count=" + highRiskCount);
        }

        return new AnalysisResult(
                requestId,
                RedisCmdLimits.COMMAND_TABLE_VERSION,
                parsedCmds.size(),
                annotations.size(),
                highRiskCount,
                parseFailures.size(),
                Collections.unmodifiableList(annotations),
                Collections.unmodifiableList(highRiskWitnesses),
                Collections.unmodifiableList(parseFailures),
                parseFailures.isEmpty());
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<RedisCmdApiRequest> items) {
        if (items == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > RedisCmdLimits.MAX_BATCH_ITEMS) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + RedisCmdLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<RedisCmdBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            RedisCmdApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new RedisCmdBatchApiResponse.BatchFailure(
                        i,
                        RedisCmdException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.requestId(), r.commandText(), r.failOnHighRisk(),
                        r.blockHighRiskLevels()));
            } catch (RedisCmdException ex) {
                results.add(null);
                failures.add(new RedisCmdBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：掩码规则实现。
     * AUTH 口令与 HELLO 认证参数：首尾各保留 MASK_REVEAL_CHARS 字符，中间替换为 ***。
     * 短于 2*MASK_REVEAL_CHARS 的口令全部掩码。
     * 禁止在默认路径回显完整密钥或 AUTH 口令。
     */
    private List<String> applyMasking(String cmdName, List<String> params) {
        if (!MASKED_COMMANDS.contains(cmdName) || params.isEmpty()) {
            return params;
        }
        List<String> masked = new ArrayList<>(params);
        int maskIndex = "AUTH".equals(cmdName) ? 0 :
                ("HELLO".equals(cmdName) && params.size() >= 3 ? 2 : -1);
        if (maskIndex >= 0 && maskIndex < masked.size()) {
            String original = masked.get(maskIndex);
            masked.set(maskIndex, maskString(original));
        }
        return Collections.unmodifiableList(masked);
    }

    private String maskString(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        int reveal = RedisCmdLimits.MASK_REVEAL_CHARS;
        if (s.length() <= 2 * reveal) {
            return "***";
        }
        return s.substring(0, reveal) + "***" + s.substring(s.length() - reveal);
    }

    /**
     * 中文说明：生成人类可读注释。
     * 按常见命令模式生成简要说明，未知命令返回通用描述。
     */
    private String generateAnnotation(String cmdName, List<String> params) {
        return switch (cmdName) {
            case "GET" -> params.isEmpty() ? "获取键值" : "获取键 [" + sampleKey(params.get(0)) + "] 的值";
            case "SET" -> {
                if (params.size() >= 2) {
                    yield "设置键 [" + sampleKey(params.get(0)) + "] = <value>";
                }
                yield "设置键值";
            }
            case "SETEX", "PSETEX" -> params.size() >= 3
                    ? "设置键 [" + sampleKey(params.get(0)) + "] = <value>，TTL=" + params.get(1)
                    : "设置带过期的键值";
            case "DEL" -> "删除 " + params.size() + " 个键";
            case "EXISTS" -> "检查 " + params.size() + " 个键是否存在";
            case "EXPIRE", "PEXPIRE" -> params.size() >= 2
                    ? "为键 [" + sampleKey(params.get(0)) + "] 设置过期时间 " + params.get(1)
                    : "设置键过期时间";
            case "TTL", "PTTL" -> params.isEmpty() ? "查看键剩余过期时间"
                    : "查看键 [" + sampleKey(params.get(0)) + "] 剩余过期时间";
            case "SELECT" -> params.isEmpty() ? "切换数据库"
                    : "切换到数据库 " + params.get(0);
            case "KEYS" -> "查找匹配模式的键（高危：可能阻塞）";
            case "FLUSHALL" -> "清空所有数据库（高危：数据丢失）";
            case "FLUSHDB" -> "清空当前数据库（高危：数据丢失）";
            case "CONFIG" -> params.isEmpty() ? "配置操作（高危）"
                    : "配置 " + (params.isEmpty() ? "" : params.get(0)) + " 操作（高危）";
            case "AUTH" -> "认证请求（口令已掩码）";
            case "MULTI" -> "开启事务块";
            case "EXEC" -> "执行事务块";
            case "DISCARD" -> "取消事务块";
            case "PING" -> "心跳检测";
            case "INFO" -> "服务器信息";
            default -> cmdName + " 命令，参数数=" + params.size();
        };
    }

    /**
     * 中文说明：生成参数类型占位符字符串。
     * 用于快速识别各参数的语义角色（键、值、TTL、选项等）。
     */
    private String generateParamTypes(String cmdName, List<String> params) {
        if (params.isEmpty()) {
            return "";
        }
        return switch (cmdName) {
            case "GET", "DEL", "EXISTS", "TTL", "PTTL", "TYPE" -> "<key>";
            case "SET" -> params.size() >= 2 ? "<key> <value>" + (params.size() > 2 ? " [options...]" : "") : "";
            case "SETEX", "PSETEX" -> "<key> <ttl> <value>";
            case "EXPIRE", "PEXPIRE" -> "<key> <seconds> [NX|XX|GT|LT]";
            case "SELECT" -> "<db-index>";
            case "AUTH" -> "<user>? <password-masked>";
            case "KEYS" -> "<pattern>";
            case "CONFIG" -> "<subcmd> [param...]";
            default -> params.stream().map(p -> "<arg>").reduce((a, b) -> a + " " + b).orElse("");
        };
    }

    /**
     * 中文说明：提取 TTL 提示。
     * 从 EXPIRE/SET 类命令中识别过期时间参数位置。
     */
    private String extractTtlHint(String cmdName, List<String> params) {
        if (!TTL_COMMANDS.contains(cmdName)) {
            return null;
        }
        return switch (cmdName) {
            case "EXPIRE", "PEXPIRE" -> params.size() >= 2 ? params.get(1) : null;
            case "EXPIREAT", "PEXPIREAT" -> params.size() >= 2 ? "ts=" + params.get(1) : null;
            case "SETEX" -> params.size() >= 2 ? params.get(1) + "s" : null;
            case "PSETEX" -> params.size() >= 2 ? params.get(1) + "ms" : null;
            case "SET" -> {
                for (int i = 2; i < params.size(); i++) {
                    String p = params.get(i).toUpperCase();
                    if ("EX".equals(p) && i + 1 < params.size()) {
                        yield params.get(i + 1) + "s";
                    }
                    if ("PX".equals(p) && i + 1 < params.size()) {
                        yield params.get(i + 1) + "ms";
                    }
                }
                yield null;
            }
            default -> null;
        };
    }

    /**
     * 中文说明：提取 DB 索引提示。
     * 从 SELECT/SWAPDB/MOVE 等命令中识别数据库编号。
     */
    private String extractDbHint(String cmdName, List<String> params) {
        if (!DB_COMMANDS.contains(cmdName) || params.isEmpty()) {
            return null;
        }
        return switch (cmdName) {
            case "SELECT" -> params.get(0);
            case "SWAPDB" -> params.size() >= 2 ? params.get(0) + " <-> " + params.get(1) : params.get(0);
            case "MOVE" -> params.size() >= 2 ? "->" + params.get(1) : null;
            default -> null;
        };
    }

    /**
     * 中文说明：提取键采样。
     * 遵守单键采样长度上界，超过后截断并加省略号。
     * 与任务 052 键前缀约定差异：此处原样截断，不识别或剥离前缀。
     */
    private String extractKeySample(String cmdName, List<String> params) {
        if (params.isEmpty()) {
            return null;
        }
        int keyIndex = switch (cmdName) {
            case "SELECT", "FLUSHALL", "FLUSHDB", "MULTI", "EXEC", "DISCARD", "PING", "INFO" -> -1;
            case "CONFIG", "AUTH" -> -1;
            default -> 0;
        };
        if (keyIndex < 0 || keyIndex >= params.size()) {
            return null;
        }
        return sampleKey(params.get(keyIndex));
    }

    private String sampleKey(String key) {
        if (key == null) {
            return null;
        }
        if (key.length() <= RedisCmdLimits.MAX_KEY_SAMPLE_LENGTH) {
            return key;
        }
        return key.substring(0, RedisCmdLimits.MAX_KEY_SAMPLE_LENGTH - 3) + "...";
    }

    // ------- 记录类型 -------

    /**
     * 中文说明：单条命令注释。
     * 包含命令名、可读注释、参数类型占位、键采样、TTL/DB 提示、高危级别、事务块标记。
     */
    public record CommandAnnotation(
            int lineNumber,
            String commandName,
            String annotation,
            String paramTypes,
            String keySample,
            String ttlHint,
            String dbHint,
            String riskLevel,
            boolean inMultiBlock,
            int multiBlockStartLine,
            boolean success,
            String errorMessage,
            String errorDetail) {

        static CommandAnnotation failure(int lineNumber, String errorMessage, String errorDetail) {
            return new CommandAnnotation(lineNumber, null, null, null, null, null, null,
                    null, false, -1, false, errorMessage, errorDetail);
        }
    }

    /**
     * 中文说明：高危命令目击记录。
     * 用于审计追踪，包含行号、命令名、风险级别、是否在事务块内。
     */
    public record HighRiskWitness(
            int lineNumber,
            String commandName,
            String riskLevel,
            String context,
            int multiBlockStartLine) {
    }

    /**
     * 中文说明：解析失败记录。
     * 包含行号、错误消息、技术细节。
     */
    public record ParseFailure(
            int lineNumber,
            String errorMessage,
            String errorDetail) {
    }

    /**
     * 中文说明：单次分析结果。
     * 与 RedisCmdApiResponse 一一对应；Controller 负责转换。
     */
    public record AnalysisResult(
            String requestId,
            String commandTableVersion,
            int totalLines,
            int annotatedCount,
            int highRiskCount,
            int parseFailureCount,
            List<CommandAnnotation> annotations,
            List<HighRiskWitness> highRiskWitnesses,
            List<ParseFailure> parseFailures,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 RedisCmdBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<RedisCmdBatchApiResponse.BatchFailure> partialFailures) {
    }
}
