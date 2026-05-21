package com.devtools.abacpolicy;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ABAC 属性类型表（只读发布）。
 * 仅支持两类属性类型：STRING 与 NUMERIC。
 * 类型推断边界：NUMERIC 仅允许与 ==/!=//>= 比较；STRING 仅允许 ==/!= 比较。
 * 跨类型比较在解析阶段以 TYPE_MISMATCH 拒绝，避免在冲突检测阶段做隐式转换。
 *
 * 与任务 135 RBAC、137 OAuth2 scope 的语义差异：
 * - 135 不解析属性类型；137 仅处理小写 ASCII scope。
 * - 本类型表命名空间为 com.devtools.abacpolicy.attribute，禁止跨包读取。
 */
public final class AttributeTypeTable {

    /** 中文说明：属性类型枚举；仅在本任务包内使用。 */
    public enum AttributeType {
        STRING,
        NUMERIC
    }

    private static final Map<String, AttributeType> TABLE;

    static {
        Map<String, AttributeType> m = new LinkedHashMap<>();
        m.put("subject.role", AttributeType.STRING);
        m.put("subject.team", AttributeType.STRING);
        m.put("subject.clearance", AttributeType.NUMERIC);
        m.put("resource.type", AttributeType.STRING);
        m.put("resource.owner", AttributeType.STRING);
        m.put("resource.sensitivity", AttributeType.NUMERIC);
        m.put("action.name", AttributeType.STRING);
        m.put("environment.region", AttributeType.STRING);
        m.put("environment.mfa", AttributeType.STRING);
        m.put("environment.timeOfDay", AttributeType.NUMERIC);
        TABLE = Collections.unmodifiableMap(m);
    }

    private AttributeTypeTable() {
    }

    /**
     * 中文说明：返回属性类型；若未登记返回 null，调用方据此抛出 UNKNOWN_ATTRIBUTE。
     * 推断边界：仅本方法可查询属性类型，禁止在 Service 层硬编码其他属性名。
     */
    public static AttributeType typeOf(String attribute) {
        return TABLE.get(attribute);
    }

    /**
     * 中文说明：只读快照；用于 DOC 与测试构造，不做可变副本。
     */
    public static Map<String, AttributeType> snapshot() {
        return TABLE;
    }

    /**
     * 中文说明：是否在类型表中登记；用于冲突检测与覆盖分析阶段的快速判定。
     */
    public static boolean contains(String attribute) {
        return TABLE.containsKey(attribute);
    }
}
