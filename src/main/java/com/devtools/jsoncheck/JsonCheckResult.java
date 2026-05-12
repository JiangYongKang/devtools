package com.devtools.jsoncheck;

/**
 * JSON 语法校验成功结果。
 *
 * <p>记录：不可变数据类，描述合法 JSON 的基本统计信息。
 *
 * @param valid          是否合法（始终为 true）
 * @param characterCount 字符总数
 * @param byteCount      UTF-8 编码字节数
 * @param nestingDepth   实际嵌套深度
 * @param structureType  顶层结构类型：OBJECT / ARRAY / PRIMITIVE
 *
 * @since 1.0
 */
public record JsonCheckResult(
        boolean valid,
        long characterCount,
        long byteCount,
        int nestingDepth,
        String structureType
) {
}
