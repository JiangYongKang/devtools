package com.devtools.ftquery;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 字段白名单目录快照。
 * 线程安全：类加载时构建只读快照，所有读取路径无锁，线程安全。
 * 字段目录约束：仅登记字段允许出现在约束树中，未登记字段在校验阶段拒绝。
 */
public final class FtQueryFieldCatalog {

    private static final Map<String, FtQueryFieldType> FIELDS;

    static {
        Map<String, FtQueryFieldType> fields = new LinkedHashMap<>();
        
        fields.put("user_id", FtQueryFieldType.LONG);
        fields.put("user_name", FtQueryFieldType.STRING);
        fields.put("user_email", FtQueryFieldType.STRING);
        fields.put("user_status", FtQueryFieldType.STRING);
        fields.put("user_age", FtQueryFieldType.INTEGER);
        fields.put("user_score", FtQueryFieldType.DOUBLE);
        fields.put("is_active", FtQueryFieldType.BOOLEAN);
        fields.put("created_at", FtQueryFieldType.DATE);
        fields.put("updated_at", FtQueryFieldType.DATE);
        fields.put("order_id", FtQueryFieldType.STRING);
        fields.put("order_amount", FtQueryFieldType.DOUBLE);
        fields.put("order_status", FtQueryFieldType.STRING);
        fields.put("product_id", FtQueryFieldType.STRING);
        fields.put("product_name", FtQueryFieldType.STRING);
        fields.put("product_category", FtQueryFieldType.STRING);
        fields.put("product_price", FtQueryFieldType.DOUBLE);
        fields.put("region_code", FtQueryFieldType.STRING);
        fields.put("tenant_id", FtQueryFieldType.STRING);
        
        FIELDS = Collections.unmodifiableMap(fields);
    }

    private FtQueryFieldCatalog() {}

    /**
     * 检查字段是否在白名单中。
     * 转义完备性假设：字段名进行大小写规范化为小写后查询。
     * 拒绝策略：未登记字段抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param fieldName 字段名
     * @return 是否在白名单中
     */
    public static boolean isAllowed(String fieldName) {
        if (fieldName == null) {
            return false;
        }
        return FIELDS.containsKey(fieldName.toLowerCase());
    }

    /**
     * 获取字段类型。
     * 转义完备性假设：字段名进行大小写规范化为小写后查询。
     * 拒绝策略：未登记字段抛出异常。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param fieldName 字段名
     * @return 字段类型
     * @throws FtQueryException 未登记字段
     */
    public static FtQueryFieldType getFieldType(String fieldName) {
        if (fieldName == null) {
            throw new FtQueryException("UNREGISTERED_FIELD", "Field name cannot be null");
        }
        String normalized = fieldName.toLowerCase();
        if (!FIELDS.containsKey(normalized)) {
            throw new FtQueryException("UNREGISTERED_FIELD", 
                    "Unregistered field: " + fieldName);
        }
        return FIELDS.get(normalized);
    }

    /**
     * 获取所有登记字段名。
     * 转义完备性假设：返回的字段名已规范化为小写。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 字段名集合
     */
    public static Set<String> getAllFields() {
        return FIELDS.keySet();
    }

    /**
     * 获取字段数量。
     * 转义完备性假设：无。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 字段数量
     */
    public static int size() {
        return FIELDS.size();
    }
}
