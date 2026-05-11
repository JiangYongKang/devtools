package com.devtools.shellescape;

/**
 * 单值 Shell 转义请求记录。
 *
 * <p>请求参数说明：
 * <ul>
 *   <li>value - 待转义的字符串，必填，不可为 null</li>
 *   <li>dialect - Shell 方言，可选，默认 BASH</li>
 *   <li>quoteStyle - 引用风格，可选，默认 SINGLE_QUOTE（最安全）</li>
 *   <li>strictMode - 严格模式，可选，默认 true（禁止不安全序列）</li>
 *   <li>preserveWhitespace - 保留空白字符语义，可选，默认 true</li>
 * </ul>
 *
 * <p>互斥选项：
 * <ul>
 *   <li>dialect 只允许 BASH（当前版本）</li>
 *   <li>quoteStyle 为 SINGLE_QUOTE 时，preserveWhitespace 自动生效</li>
 * </ul>
 *
 * <p>线程安全：record 类型不可变，线程安全。
 *
 * @since 1.0
 */
public record ShellEscapeRequest(
        String value,
        ShellDialect dialect,
        QuoteStyle quoteStyle,
        Boolean strictMode,
        Boolean preserveWhitespace
) {

    /**
     * 使用默认参数的便捷构造函数。
     *
     * <p>默认值：
     * <ul>
     *   <li>dialect = BASH</li>
     *   <li>quoteStyle = SINGLE_QUOTE</li>
     *   <li>strictMode = true</li>
     *   <li>preserveWhitespace = true</li>
     * </ul>
     *
     * @param value 待转义的字符串
     */
    public ShellEscapeRequest(String value) {
        this(value, ShellDialect.BASH, QuoteStyle.SINGLE_QUOTE, true, true);
    }
}
