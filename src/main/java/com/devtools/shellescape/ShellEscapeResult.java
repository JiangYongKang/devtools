package com.devtools.shellescape;

/**
 * 单值 Shell 转义结果记录。
 *
 * <p>结果包含原始输入和转义后的输出，便于对比和审计。
 * 同时返回使用的方言和引用风格，确保结果可复现。
 *
 * <p>线程安全：record 类型不可变，线程安全。
 *
 * @since 1.0
 */
public record ShellEscapeResult(
        /**
         * 原始输入值（截断版本，避免日志泄露敏感信息）。
         *
         * <p>注意：此字段用于调试和对比，不应包含完整的敏感数据。
         */
        String originalTruncated,

        /**
         * 使用的 Shell 方言。
         */
        ShellDialect dialect,

        /**
         * 使用的引用风格。
         */
        QuoteStyle quoteStyle,

        /**
         * 转义后的完整字符串。
         *
         * <p>此字符串可直接嵌入 Shell 命令中。
         */
        String escaped,

        /**
         * 转义的字符数（用于统计和分析）。
         */
        int escapeCount,

        /**
         * 是否包含需要特殊处理的控制字符。
         */
        boolean hasControlChars
) {
}
