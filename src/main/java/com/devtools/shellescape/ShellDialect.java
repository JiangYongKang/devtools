package com.devtools.shellescape;

/**
 * Shell 方言枚举。
 *
 * <p>当前仅支持 Bash，这是最广泛使用的 Unix Shell。
 * 设计为可扩展，未来可添加 Zsh、Fish 等支持。
 *
 * <p>安全说明：
 * <ul>
 *   <li>不同 Shell 的转义规则存在差异，必须严格匹配目标环境</li>
 *   <li>未明确指定时默认使用 BASH，这是最保守的选择</li>
 * </ul>
 *
 * <p>线程安全：枚举常量天然线程安全。
 *
 * @since 1.0
 */
public enum ShellDialect {

    /**
     * Bourne-Again Shell（Bash）。
     *
     * <p>Linux 和 macOS 默认 Shell，也是大多数容器环境的标准。
     */
    BASH
}
