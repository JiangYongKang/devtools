package com.devtools.optlock;

import java.math.BigDecimal;

/**
 * 版本比较器，提供数值与字符串版本的统一比较逻辑。
 * 线程安全：纯函数，无状态，线程安全。
 * 数值与字符串版本比较契约：
 *   - Integer(1) == Long(1L) == 相等（值比较）
 *   - Integer(1) != String("1") == 不相等（类型不同）
 *   - String 比较：字典序比较
 *   - null 版本：视为缺失版本，仅当两个 null 相等
 */
public final class VersionComparer {

    private VersionComparer() {
    }

    /**
     * 比较两个版本是否相等。
     * 数值与字符串版本比较契约：
     *   1. 同类型（Integer, Long, String）直接比较；
     *   2. 数值类型（Integer/Long）之间按值比较（Integer(1) == Long(1L)）；
     *   3. null 仅与 null 相等；
     *   4. 类型不同（除了 Integer/Long 混合）不相等。
     * 并发下可见性：纯函数，无共享状态。
     * 最坏情况比较次数：O(1) 类型检查 + 值比较。
     *
     * @param current 当前版本
     * @param expect  期望版本
     * @return 是否相等
     */
    public static boolean compareEquals(Object current, Object expect) {
        if (current == expect) {
            return true;
        }
        if (current == null || expect == null) {
            return false;
        }
        
        Class<?> cClass = current.getClass();
        Class<?> eClass = expect.getClass();
        
        if (cClass == Integer.class || cClass == Long.class) {
            if (eClass == Integer.class || eClass == Long.class) {
                BigDecimal cVal = new BigDecimal(current.toString());
                BigDecimal eVal = new BigDecimal(expect.toString());
                return cVal.compareTo(eVal) == 0;
            }
            return false;
        }
        
        if (cClass == String.class && eClass == String.class) {
            return current.equals(expect);
        }
        
        return false;
    }

    /**
     * 比较两个版本的大小。
     * 数值与字符串版本比较契约：
     *   - 数值类型（Integer/Long）按数值比较；
     *   - String 按字典序；
     *   - 类型不同（除 Integer/Long 混合）抛异常。
     * 并发下可见性：纯函数。
     * 最坏情况比较次数：O(1) 类型检查 + 值比较。
     *
     * @param v1 版本 1
     * @param v2 版本 2
     * @return 负整数、零、正整数，分别表示 v1 < v2, v1 == v2, v1 > v2
     * @throws OptLockException 类型不匹配时
     */
    public static int compare(Object v1, Object v2) {
        if (v1 == null && v2 == null) {
            return 0;
        }
        if (v1 == null) {
            return -1;
        }
        if (v2 == null) {
            return 1;
        }
        
        Class<?> c1 = v1.getClass();
        Class<?> c2 = v2.getClass();
        
        if (c1 == Integer.class || c1 == Long.class) {
            if (c2 == Integer.class || c2 == Long.class) {
                BigDecimal d1 = new BigDecimal(v1.toString());
                BigDecimal d2 = new BigDecimal(v2.toString());
                return d1.compareTo(d2);
            }
            throw new OptLockException("TYPE_MISMATCH", 
                    "Cannot compare numeric version with non-numeric: " + c2.getSimpleName());
        }
        
        if (c1 == String.class && c2 == String.class) {
            return ((String) v1).compareTo((String) v2);
        }
        
        throw new OptLockException("TYPE_MISMATCH", 
                "Type mismatch: " + c1.getSimpleName() + " vs " + c2.getSimpleName());
    }

    /**
     * 检查版本值是否为合法类型。
     * 版本字段类型白名单：Integer, Long, String。
     * 禁止对非法类型静默当作零版本。
     *
     * @param version 版本值
     * @return 是否合法
     */
    public static boolean isValidType(Object version) {
        if (version == null) {
            return false;
        }
        Class<?> clazz = version.getClass();
        return clazz == Integer.class || clazz == Long.class || clazz == String.class;
    }

    /**
     * 获取版本类型。
     *
     * @param version 版本值
     * @return 版本类型，非法类型抛异常
     * @throws OptLockException 非法类型时
     */
    public static VersionType getVersionType(Object version) {
        if (version == null) {
            throw new OptLockException("MISSING_VERSION", "Version value is null");
        }
        Class<?> clazz = version.getClass();
        if (clazz == Integer.class) {
            return VersionType.INTEGER;
        }
        if (clazz == Long.class) {
            return VersionType.LONG;
        }
        if (clazz == String.class) {
            return VersionType.STRING;
        }
        throw new OptLockException("ILLEGAL_VERSION_TYPE", 
                "Illegal version type: " + clazz.getSimpleName() + 
                "; allowed types: INTEGER, LONG, STRING");
    }
}
