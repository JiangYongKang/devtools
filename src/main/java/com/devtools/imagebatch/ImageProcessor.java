package com.devtools.imagebatch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 图片处理器抽象。
 * 
 * 契约：
 * - 用于处理单个图像
 * - 允许单测使用内存替身
 * - 处理完成须产生可对账的输出摘要
 * 
 * 线程安全：实现类须保证线程安全
 */
public interface ImageProcessor {

    /**
     * 处理单个图像。
     * 
     * 像素与内存假设：
     * - 处理期间内存峰值约为 3 * 宽 * 高 * 4 字节（输入+中间+输出缓冲）
     * - 若无法满足内存，抛出异常而非静默降级
     * 
     * 线程安全边界：
     * - 单个处理器实例可被多线程同时调用
     * - 实现须保证线程安全
     * 
     * 取消协作语义：
     * - 定期检查 cancelled 标志
     * - 被取消时清理临时资源
     * 
     * @param input 图像输入引用
     * @param policy 处理策略
     * @param cancelled 取消标志
     * @return 处理结果
     * @throws ImageBatchException 处理失败时抛出
     */
    ProcessResult process(ImageInput input, ProcessingPolicy policy, AtomicBoolean cancelled);

    /**
     * 处理结果。
     */
    record ProcessResult(
            boolean success,
            String outputStorageRef,
            String outputDigest,
            long processedPixels,
            String errorCode,
            String errorMessage
    ) {
    }
}
