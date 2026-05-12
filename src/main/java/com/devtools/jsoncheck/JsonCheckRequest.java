package com.devtools.jsoncheck;

/**
 * JSON 语法校验请求。
 *
 * <p>记录：不可变数据类，承载待校验 JSON 文本及可选边界配置。
 *
 * @param jsonText      待校验 JSON 文本
 * @param maxLength     最大字符数（null 时使用默认 512000）
 * @param maxDepth      最大嵌套深度（null 时使用默认 100）
 * @param snippetRadius 错误片段半径（null 时使用默认 40）
 *
 * @since 1.0
 */
public record JsonCheckRequest(
        String jsonText,
        Integer maxLength,
        Integer maxDepth,
        Integer snippetRadius
) {
}
