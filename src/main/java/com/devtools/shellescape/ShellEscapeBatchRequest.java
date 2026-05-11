package com.devtools.shellescape;

import java.util.List;

/**
 * 批量 Shell 转义请求记录。
 *
 * <p>批量处理策略：
 * <ul>
 *   <li>failFast=true：遇到第一个错误立即停止</li>
 *   <li>failFast=false（默认）：处理所有项，失败项单独标记</li>
 * </ul>
 *
 * <p>安全限制：
 * <ul>
 *   <li>单批次最大 100 条</li>
 *   <li>总字符数不超过 10000</li>
 * </ul>
 *
 * <p>线程安全：record 类型不可变，线程安全。
 *
 * @since 1.0
 */
public record ShellEscapeBatchRequest(
        /**
         * 转义请求列表。
         */
        List<ShellEscapeRequest> items,

        /**
         * 是否快速失败。
         *
         * <p>true = 遇到第一个错误立即停止处理
         * <p>false = 继续处理所有项（默认）
         */
        Boolean failFast
) {

    /**
     * 使用默认 failFast=false 的便捷构造函数。
     *
     * @param items 请求列表
     */
    public ShellEscapeBatchRequest(List<ShellEscapeRequest> items) {
        this(items, false);
    }
}
