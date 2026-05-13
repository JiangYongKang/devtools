package com.devtools.crudaudit;

/**
 * 字段覆盖顺序：填充策略枚举，定义两种填充模式。
 * 浅拷贝与深路径写入：枚举为不可变值。
 * 时钟单调与最坏情况：O(1)。
 * 线程安全：枚举天然线程安全，只读策略快照。
 */
public enum FillStrategy {

    FILL_NULL("FILL_NULL"),
    FORCE_OVERWRITE("FORCE_OVERWRITE");

    private final String strategyName;

    /**
     * 字段覆盖顺序：设置策略名常量。
     * 浅拷贝与深路径写入：字符串按值传递。
     * 时钟单调与最坏情况：O(1)。
     * 线程安全：枚举构造在类加载时完成。
     */
    FillStrategy(String strategyName) {
        this.strategyName = strategyName;
    }

    public String strategyName() {
        return strategyName;
    }

    /**
     * 字段覆盖顺序：按字符串值解析策略。
     * 浅拷贝与深路径写入：输入字符串为不可变。
     * 时钟单调与最坏情况：遍历枚举值 O(n)，n=2，等价于 O(1)。
     * 线程安全：纯函数，无共享状态。
     */
    public static FillStrategy fromName(String name) {
        if (name == null) {
            return null;
        }
        for (FillStrategy s : values()) {
            if (s.strategyName.equalsIgnoreCase(name)) {
                return s;
            }
        }
        return null;
    }
}
