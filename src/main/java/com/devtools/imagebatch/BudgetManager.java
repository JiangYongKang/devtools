package com.devtools.imagebatch;

import java.util.List;

/**
 * 预算管理器。
 * 
 * 契约：
 * - 硬上界，禁止静默降级
 * - 子项像素、总像素、子项数量三重校验
 * - 与 DOC_081 一致
 * 
 * 线程安全：无状态，多线程安全
 */
public class BudgetManager {

    private static final String ERROR_CODE_BUDGET_EXCEEDED = "BUDGET_EXCEEDED";
    private static final String ERROR_CODE_ITEMS_OVERFLOW = "ITEMS_OVERFLOW";
    private static final String ERROR_CODE_ITEM_PIXELS_OVERFLOW = "ITEM_PIXELS_OVERFLOW";
    private static final String ERROR_CODE_TOTAL_PIXELS_OVERFLOW = "TOTAL_PIXELS_OVERFLOW";

    private final BudgetConfig config;

    /**
     * 默认构造函数。
     * 使用默认预算配置
     * 像素与内存假设：仅引用
     * 线程安全边界：无状态
     * 最坏情况复杂度：O(1)
     */
    public BudgetManager() {
        this.config = BudgetConfig.defaultConfig();
    }

    /**
     * 带配置构造函数。
     * 允许注入自定义预算
     * 最坏情况复杂度：O(1)
     */
    public BudgetManager(BudgetConfig config) {
        this.config = config != null ? config : BudgetConfig.defaultConfig();
    }

    /**
     * 校验并预估总像素预算。
     * 校验顺序：子项数量 -> 单对象像素 -> 总像素
     * 像素与内存假设：仅整数运算，无实际像素分配
     * 线程安全边界：纯函数，无状态
     * 取消协作语义：不涉及取消
     * 最坏情况复杂度：O(N)，N 为输入列表长度
     * 
     * @param inputs 输入列表
     * @param policy 处理策略（用于策略指纹）
     * @return 预估总像素数
     * @throws ImageBatchException 预算超限时抛出
     */
    public long validateAndEstimateTotalPixels(List<ImageInput> inputs, ProcessingPolicy policy) {
        String fingerprint = policy != null ? policy.computeFingerprint() : null;

        if (inputs == null || inputs.isEmpty()) {
            throw new ImageBatchException(
                    ERROR_CODE_ITEMS_OVERFLOW,
                    "Input list cannot be null or empty",
                    "Minimum 1 item required",
                    fingerprint,
                    false
            );
        }

        if (inputs.size() > config.maxItemsPerJob()) {
            throw new ImageBatchException(
                    ERROR_CODE_ITEMS_OVERFLOW,
                    "Items count exceeds limit: " + inputs.size() + " > " + config.maxItemsPerJob(),
                    "Maximum items per job: " + config.maxItemsPerJob(),
                    fingerprint,
                    true
            );
        }

        long totalPixels = 0;
        for (ImageInput input : inputs) {
            long itemPixels = estimateItemPixels(input);

            if (itemPixels > config.maxPixelsPerItem()) {
                throw new ImageBatchException(
                        ERROR_CODE_ITEM_PIXELS_OVERFLOW,
                        "Item pixels exceed limit: " + itemPixels + " > " + config.maxPixelsPerItem(),
                        "Item: " + input.id() + ", Max per item: " + config.maxPixelsPerItem(),
                        fingerprint,
                        false
                );
            }

            totalPixels += itemPixels;

            if (totalPixels > config.maxTotalPixelsPerJob()) {
                throw new ImageBatchException(
                        ERROR_CODE_TOTAL_PIXELS_OVERFLOW,
                        "Total pixels exceed budget: " + totalPixels + " > " + config.maxTotalPixelsPerJob(),
                        "Total budget: " + config.maxTotalPixelsPerJob(),
                        fingerprint,
                        true
                );
            }
        }

        return totalPixels;
    }

    /**
     * 估算单个对象像素数。
     * 优先使用声明尺寸，否则使用默认假设
     * 像素与内存假设：无实际像素分配，仅估算
     * 最坏情况复杂度：O(1)
     */
    public long estimateItemPixels(ImageInput input) {
        if (input == null) {
            return 0;
        }

        if (input.declaredWidth() != null && input.declaredHeight() != null
                && input.declaredWidth() > 0 && input.declaredHeight() > 0) {
            return (long) input.declaredWidth() * input.declaredHeight();
        }

        return config.maxPixelsPerItem();
    }

    /**
     * 获取当前预算配置。
     * 最坏情况复杂度：O(1)
     */
    public BudgetConfig getConfig() {
        return config;
    }

    /**
     * 获取单任务最大子项数。
     * 最坏情况复杂度：O(1)
     */
    public int getMaxItemsPerJob() {
        return config.maxItemsPerJob();
    }

    /**
     * 获取单对象最大像素数。
     * 最坏情况复杂度：O(1)
     */
    public long getMaxPixelsPerItem() {
        return config.maxPixelsPerItem();
    }

    /**
     * 获取总像素预算。
     * 最坏情况复杂度：O(1)
     */
    public long getMaxTotalPixelsPerJob() {
        return config.maxTotalPixelsPerJob();
    }
}
