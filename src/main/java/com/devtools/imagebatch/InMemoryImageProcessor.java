package com.devtools.imagebatch;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 内存图像替身处理器。
 * 
 * 契约：
 * - 不真实处理图像，仅用于单测编排与预算契约
 * - 产生可对账的输出摘要
 * - 不访问真实对象存储或 GPU
 * 
 * 线程安全：无状态，多线程安全
 */
public class InMemoryImageProcessor implements ImageProcessor {

    private final boolean shouldFail;
    private final int failEveryN;

    /**
     * 默认构造函数。
     * 所有子项处理成功
     * 
     * 像素与内存假设：仅字符串生成，无真实像素
     * 线程安全边界：无状态
     * 取消协作语义：检查 cancelled 标志
     * 最坏情况复杂度：O(1)
     */
    public InMemoryImageProcessor() {
        this(false, 0);
    }

    /**
     * 带失败模式构造函数。
     * 便于单测部分失败聚合
     * 
     * @param shouldFail 是否启用失败模式
     * @param failEveryN 每 N 个失败一个（从 0 开始）
     */
    public InMemoryImageProcessor(boolean shouldFail, int failEveryN) {
        this.shouldFail = shouldFail;
        this.failEveryN = failEveryN;
    }

    /**
     * 处理图像（内存替身版）。
     * 
     * 像素与内存假设：
     * - 不分配真实像素缓冲
     * - 仅计算摘要用于对账
     * 
     * 线程安全边界：
     * - 纯函数，无共享状态
     * - 多线程并发安全
     * 
     * 取消协作语义：
     * - 处理开始前检查 cancelled
     * - 被取消时返回 CANCELLED 状态
     * 
     * 最坏情况复杂度：O(1)
     */
    @Override
    public ProcessResult process(ImageInput input, ProcessingPolicy policy, AtomicBoolean cancelled) {
        if (cancelled != null && cancelled.get()) {
            return new ProcessResult(
                    false, null, null, 0,
                    "CANCELLED", "Processing cancelled"
            );
        }

        if (input == null) {
            return new ProcessResult(
                    false, null, null, 0,
                    "NULL_INPUT", "Input is null"
            );
        }

        if (shouldFail && failEveryN > 0) {
            try {
                int idx = Integer.parseInt(input.id());
                if (idx % failEveryN == 0) {
                    return new ProcessResult(
                            false, null, null, 0,
                            "SIMULATED_FAILURE", "Simulated failure for testing"
                    );
                }
            } catch (NumberFormatException e) {
            }
        }

        String baseDigest = input.digest() != null ? input.digest() : "unknown";
        String fingerprint = policy.computeFingerprint();
        Long seed = policy.randomSeed() != null ? policy.randomSeed() : 0L;

        String outputDigest = UUID.nameUUIDFromBytes(
                (baseDigest + "|" + fingerprint + "|" + seed).getBytes()
        ).toString();

        String outputRef = "memory://output/" + outputDigest;

        long processedPixels = 0;
        if (input.declaredWidth() != null && input.declaredHeight() != null) {
            processedPixels = (long) input.declaredWidth() * input.declaredHeight();
        }

        return new ProcessResult(
                true,
                outputRef,
                outputDigest,
                processedPixels,
                null, null
        );
    }
}
