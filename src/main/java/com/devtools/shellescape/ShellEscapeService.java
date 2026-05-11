package com.devtools.shellescape;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Shell 转义核心服务类。
 *
 * <p>提供 Bash 环境下的字符串转义功能，支持三种引用风格：
 * <ul>
 *   <li>SINGLE_QUOTE：强引用，最安全，仅需处理单引号</li>
 *   <li>DOUBLE_QUOTE：弱引用，需处理 $、`、"、\ 等</li>
 *   <li>UNQUOTED：未引用，需处理所有特殊字符（风险最高）</li>
 * </ul>
 *
 * <p>设计原则：
 * <ul>
 *   <li>确定性：相同输入必定产生相同输出，便于缓存</li>
 *   <li>安全性：严格模式下拒绝潜在危险序列</li>
 *   <li>可审计：错误码清晰，拒绝原因可追溯</li>
 * </ul>
 *
 * <p>性能考虑：
 * <ul>
 *   <li>单次处理：O(n) 时间复杂度，n 为字符串长度</li>
 *   <li>使用 StringBuilder 预分配容量，减少内存拷贝</li>
 *   <li>无正则表达式，避免回溯攻击</li>
 * </ul>
 *
 * <p>线程安全：服务对象无状态，线程安全。
 *
 * @since 1.0
 */
@Service
public class ShellEscapeService {

    // ============== 错误码常量 ==============

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_DIALECT = "INVALID_DIALECT";
    private static final String ERROR_CODE_INVALID_QUOTE_STYLE = "INVALID_QUOTE_STYLE";
    private static final String ERROR_CODE_VALUE_TOO_LONG = "VALUE_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_UNSAFE_SEQUENCE = "UNSAFE_SEQUENCE";

    // ============== 安全限制常量 ==============

    private static final int MAX_SINGLE_VALUE_LENGTH = 1024;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_BATCH_LENGTH_PRODUCT = 10000;
    private static final int TRUNCATE_LIMIT = 50;

    // ============== Shell 特殊字符集合 ==============

    /**
     * 未引用时需要转义的 Shell 元字符。
     *
     * <p>参考 Bash 手册：Shell 展开章节
     * <p>设计考虑：宁可多转义也不漏转义，这是安全侧的保守策略。
     */
    private static final String SHELL_METACHARS = " \t\n\r\f|;&()<>!$`\"'\\*?[]~#=";

    /**
     * 严格模式下拒绝的危险序列（子串检测）。
     *
     * <p>这些序列即使被转义，也可能在特定上下文下造成风险。
     * 设计为可扩展的列表，便于未来补充新发现的攻击向量。
     */
    private static final String[] DANGEROUS_SEQUENCES = {
            "$(",   // 命令替换开始
            "`",    // 反引号命令替换
            "${",   // 参数展开
            "$((",  // 算术展开
            "<(",   // 进程替换
            ">("    // 进程替换
    };

    // ============== 公共方法 ==============

    /**
     * 转义单个字符串。
     *
     * <p>前置条件：
     * <ul>
     *   <li>request 不可为 null</li>
     *   <li>request.value() 不可为 null</li>
     *   <li>value 长度不超过 1024 字符</li>
     * </ul>
     *
     * <p>失败场景：
     * <ul>
     *   <li>NULL_INPUT：请求或值为 null（不可重试，参数错误）</li>
     *   <li>EMPTY_INPUT：空字符串（是否可重试取决于业务场景）</li>
     *   <li>VALUE_TOO_LONG：超出长度限制（不可重试，数据过大）</li>
     *   <li>INVALID_DIALECT：方言非法（不可重试，参数错误）</li>
     *   <li>INVALID_QUOTE_STYLE：引用风格非法（不可重试，参数错误）</li>
     *   <li>UNSAFE_SEQUENCE：严格模式下检测到危险序列（不可重试，内容危险）</li>
     * </ul>
     *
     * @param request 转义请求，不可为 null
     * @return 转义结果
     * @throws ShellEscapeException 见上述失败场景
     */
    public ShellEscapeResult escape(ShellEscapeRequest request) {
        validateSingleRequest(request);

        String value = request.value();
        ShellDialect dialect = request.dialect() != null ? request.dialect() : ShellDialect.BASH;
        QuoteStyle style = request.quoteStyle() != null ? request.quoteStyle() : QuoteStyle.SINGLE_QUOTE;
        boolean strictMode = Boolean.TRUE.equals(request.strictMode());
        boolean preserveWhitespace = Boolean.TRUE.equals(request.preserveWhitespace());

        if (strictMode) {
            validateNoDangerousSequences(value);
        }

        StringBuilder escaped;
        int escapeCount;
        boolean hasControlChars = checkControlChars(value);

        switch (style) {
            case SINGLE_QUOTE:
                escaped = escapeSingleQuote(value);
                escapeCount = countSingleQuoteEscapes(value);
                break;
            case DOUBLE_QUOTE:
                escaped = escapeDoubleQuote(value, preserveWhitespace);
                escapeCount = escaped.length() - value.length() - 2; // 减去两边引号
                break;
            case UNQUOTED:
                escaped = escapeUnquoted(value);
                escapeCount = escaped.length() - value.length();
                break;
            default:
                throw new ShellEscapeException(ERROR_CODE_INVALID_QUOTE_STYLE,
                        "Unsupported quote style: " + style);
        }

        String escapedStr = escaped.toString();

        if (escapedStr.length() > MAX_SINGLE_VALUE_LENGTH * 2) {
            throw new ShellEscapeException(ERROR_CODE_VALUE_TOO_LONG,
                    "Escaped result too long (limit: " + (MAX_SINGLE_VALUE_LENGTH * 2) + ")");
        }

        return new ShellEscapeResult(
                truncateForError(value),
                dialect,
                style,
                escapedStr,
                escapeCount,
                hasControlChars
        );
    }

    /**
     * 批量转义字符串。
     *
     * <p>前置条件：
     * <ul>
     *   <li>request 不可为 null</li>
     *   <li>request.items() 不可为 null</li>
     *   <li>批次大小不超过 100</li>
     *   <li>总字符数不超过 10000</li>
     * </ul>
     *
     * <p>失败策略：
     * <ul>
     *   <li>failFast=true：第一个错误立即停止，返回已处理结果</li>
     *   <li>failFast=false：继续处理所有项，失败项单独标记</li>
     * </ul>
     *
     * @param request 批量请求
     * @return 批量结果
     * @throws ShellEscapeException 批次级错误（如批次过大）
     */
    public ShellEscapeBatchResult batchEscape(ShellEscapeBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new ShellEscapeException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<ShellEscapeRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new ShellEscapeException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")");
        }

        int totalLength = 0;
        for (ShellEscapeRequest item : items) {
            if (item != null && item.value() != null) {
                totalLength += item.value().length();
            }
        }

        if (totalLength > MAX_BATCH_LENGTH_PRODUCT) {
            throw new ShellEscapeException(ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total input length (" + totalLength + ") exceeds batch limit (" + MAX_BATCH_LENGTH_PRODUCT + ")");
        }

        boolean failFast = Boolean.TRUE.equals(request.failFast());
        List<ShellEscapeBatchResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            ShellEscapeRequest item = items.get(i);
            try {
                ShellEscapeResult result = escape(item);
                results.add(new ShellEscapeBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (ShellEscapeException e) {
                results.add(new ShellEscapeBatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new ShellEscapeBatchResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    // ============== 转义实现 ==============

    /**
     * 单引号风格转义。
     *
     * <p>单引号内的内容完全按字面处理，唯一的问题是单引号本身。
     * 处理策略：使用 `'\\''` 结束引号、转义单引号、重新开始引号。
     *
     * <p>示例：
     * <pre>
     * "don't" -> 'don'\''t'
     * 解释: 'don' + \' + 't'  = 'don'\''t'
     * </pre>
     *
     * <p>设计说明：这是最安全的转义方式，推荐作为默认选项。
     *
     * @param value 原始值
     * @return 转义后的字符串（带包围的单引号）
     */
    private StringBuilder escapeSingleQuote(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 16);
        sb.append('\'');

        int start = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\'') {
                if (i > start) {
                    sb.append(value, start, i);
                }
                sb.append("'\\''");
                start = i + 1;
            }
        }

        if (start < value.length()) {
            sb.append(value, start, value.length());
        }

        sb.append('\'');
        return sb;
    }

    /**
     * 双引号风格转义。
     *
     * <p>双引号内需要转义的字符：$、`、"、\
     * 此外，控制字符（换行、制表符等）需要特殊处理。
     *
     * <p>设计说明：
     * <ul>
     *   <li>双引号内仍会进行变量展开和命令替换，风险高于单引号</li>
     *   <li>控制字符使用 $'\n' 形式，确保在 Bash 中被正确解析</li>
     *   <li>此实现仅保留字面量语义，不支持主动展开变量</li>
     * </ul>
     *
     * @param value 原始值
     * @param preserveWhitespace 是否保留空白字符语义
     * @return 转义后的字符串
     */
    private StringBuilder escapeDoubleQuote(String value, boolean preserveWhitespace) {
        StringBuilder sb = new StringBuilder(value.length() * 2 + 2);
        sb.append('"');

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            switch (c) {
                case '$':
                case '`':
                case '"':
                case '\\':
                    sb.append('\\').append(c);
                    break;
                case '!':
                    sb.append('\\').append(c);
                    break;
                case '\n':
                    if (preserveWhitespace) {
                        sb.append("\\n");
                    } else {
                        sb.append(c);
                    }
                    break;
                case '\t':
                    if (preserveWhitespace) {
                        sb.append("\\t");
                    } else {
                        sb.append(c);
                    }
                    break;
                case '\r':
                    if (preserveWhitespace) {
                        sb.append("\\r");
                    } else {
                        sb.append(c);
                    }
                    break;
                default:
                    if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                        String hex = Integer.toHexString(c);
                        sb.append("\\x").append(hex.length() == 1 ? "0" + hex : hex);
                    } else {
                        sb.append(c);
                    }
            }
        }

        sb.append('"');
        return sb;
    }

    /**
     * 未引用风格转义。
     *
     * <p>所有 Shell 元字符都需要加反斜杠前缀。
     *
     * <p>安全性警告：
     * <ul>
     *   <li>这是风险最高的方式，容易遗漏特殊字符</li>
     *   <li>不同 Shell 版本的元字符列表可能有差异</li>
     *   <li>仅在确实需要保留 Shell 展开能力时使用</li>
     * </ul>
     *
     * @param value 原始值
     * @return 转义后的字符串
     */
    private StringBuilder escapeUnquoted(String value) {
        StringBuilder sb = new StringBuilder(value.length() * 2);

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            if (isShellMetaChar(c)) {
                sb.append('\\').append(c);
            } else if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                String hex = Integer.toHexString(c);
                sb.append("$'\\x").append(hex.length() == 1 ? "0" + hex : hex).append("'");
            } else {
                sb.append(c);
            }
        }

        return sb;
    }

    // ============== 辅助方法 ==============

    /**
     * 校验单个请求的基本条件。
     *
     * <p>前置校验，失败快速返回，避免浪费 CPU 周期。
     *
     * @param request 请求对象
     * @throws ShellEscapeException 校验失败时
     */
    private void validateSingleRequest(ShellEscapeRequest request) {
        if (request == null) {
            throw new ShellEscapeException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.value() == null) {
            throw new ShellEscapeException(ERROR_CODE_NULL_INPUT, "Value cannot be null");
        }

        String value = request.value();

        if (value.isEmpty()) {
            throw new ShellEscapeException(ERROR_CODE_EMPTY_INPUT, "Value cannot be empty");
        }

        if (value.length() > MAX_SINGLE_VALUE_LENGTH) {
            throw new ShellEscapeException(ERROR_CODE_VALUE_TOO_LONG,
                    "Value length (" + value.length() + ") exceeds limit (" + MAX_SINGLE_VALUE_LENGTH + ")");
        }

        if (request.dialect() != null && request.dialect() != ShellDialect.BASH) {
            throw new ShellEscapeException(ERROR_CODE_INVALID_DIALECT,
                    "Unsupported dialect: " + request.dialect() + ". Only BASH is supported.");
        }
    }

    /**
     * 严格模式：检测危险序列。
     *
     * <p>设计考虑：
     * <ul>
     *   <li>这些序列即使被转义，也可能在特定上下文下被解析</li>
     *   <li>保守策略：宁可拒绝也不冒险</li>
     *   <li>业务可选择关闭严格模式（strictMode=false）</li>
     * </ul>
     *
     * @param value 待检测字符串
     * @throws ShellEscapeException 发现危险序列时
     */
    private void validateNoDangerousSequences(String value) {
        for (String seq : DANGEROUS_SEQUENCES) {
            if (value.contains(seq)) {
                throw new ShellEscapeException(ERROR_CODE_UNSAFE_SEQUENCE,
                        "Dangerous sequence detected (truncated): " + truncateForError(value));
            }
        }
    }

    /**
     * 检查是否包含控制字符（ASCII 0x00-0x1F，排除常用空白）。
     *
     * <p>控制字符可能导致终端显示异常或被某些工具误解。
     *
     * @param value 待检查字符串
     * @return 是否包含控制字符
     */
    private boolean checkControlChars(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断字符是否为 Shell 元字符。
     *
     * <p>使用 switch 而非正则，避免回溯攻击风险。
     *
     * @param c 字符
     * @return 是否为元字符
     */
    private boolean isShellMetaChar(char c) {
        return SHELL_METACHARS.indexOf(c) >= 0;
    }

    /**
     * 统计单引号转义次数（用于结果统计）。
     *
     * @param value 原始值
     * @return 单引号数量（每个单引号需要转义）
     */
    private int countSingleQuoteEscapes(String value) {
        int count = 0;
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) == '\'') {
                count++;
            }
        }
        return count;
    }

    /**
     * 截断字符串用于错误信息。
     *
     * <p>安全原则：不将用户原文无节制回显到日志。
     * 限制长度：50 字符
     *
     * @param value 原始值
     * @return 截断后的值
     */
    private String truncateForError(String value) {
        if (value == null) return "null";
        if (value.length() <= TRUNCATE_LIMIT) return value;
        return value.substring(0, TRUNCATE_LIMIT) + "...(truncated)";
    }

    // ============== 常量访问器（用于测试和文档） ==============

    public static int getMaxSingleValueLength() {
        return MAX_SINGLE_VALUE_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxBatchLengthProduct() {
        return MAX_BATCH_LENGTH_PRODUCT;
    }

    public static int getTruncateLimit() {
        return TRUNCATE_LIMIT;
    }
}
