package com.devtools.imagebatch;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.springframework.stereotype.Service;

import com.devtools.imagebatch.api.ImageBatchApiRequest;

/**
 * 图片批处理 Spring Service 门面。
 * 
 * 契约：
 * - 批处理编排、策略校验、进度聚合同源
 * - 不复制第二套预算或计数语义
 * - 仅做参数转换，业务逻辑委托给 Orchestrator
 * 
 * 线程安全：无状态，多线程安全
 */
@Service
public class ImageBatchService {

    private final ImageBatchOrchestrator orchestrator;

    /**
     * 默认构造函数。
     * 使用默认编排器
     * 
     * 像素与内存假设：仅引用
     * 线程安全边界：无状态
     * 取消协作语义：透传
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchService() {
        this(new ImageBatchOrchestrator());
    }

    /**
     * 带编排器构造函数。
     * 允许注入自定义编排器，便于单测
     */
    public ImageBatchService(ImageBatchOrchestrator orchestrator) {
        this.orchestrator = orchestrator != null ? orchestrator : new ImageBatchOrchestrator();
    }

    /**
     * 提交批处理任务。
     * 
     * 像素与内存假设：
     * - 仅元数据转换，不全量存储原图
     * - Base64 解码水印素材仅用于校验
     * 
     * 线程安全边界：
     * - 无状态，并发安全
     * 
     * 取消协作语义：
     * - 返回任务 ID 后可取消
     * 
     * 最坏情况复杂度：O(N)，N 为输入数
     */
    public String submit(ImageBatchApiRequest request) {
        if (request == null) {
            throw new ImageBatchException("NULL_INPUT", "Request cannot be null");
        }

        List<ImageInput> inputs = convertInputs(request.inputs());
        ProcessingPolicy policy = convertPolicy(request.policy());
        byte[] watermarkAsset = decodeWatermarkAsset(request.watermarkAssetBase64());

        return orchestrator.submit(inputs, policy, watermarkAsset);
    }

    /**
     * 获取任务进度。
     * 最坏情况复杂度：O(N)
     */
    public JobProgress getProgress(String jobId) {
        return orchestrator.getProgress(jobId);
    }

    /**
     * 取消任务。
     * 最坏情况复杂度：O(1)
     */
    public boolean cancel(String jobId) {
        return orchestrator.cancel(jobId);
    }

    /**
     * 获取预算配置。
     * 最坏情况复杂度：O(1)
     */
    public BudgetConfig getBudgetConfig() {
        return orchestrator.getBudgetConfig();
    }

    /**
     * 转换输入列表。
     * 最坏情况复杂度：O(N)
     */
    private List<ImageInput> convertInputs(List<ImageBatchApiRequest.ImageInputSpec> specs) {
        if (specs == null) {
            return List.of();
        }

        List<ImageInput> result = new ArrayList<>(specs.size());
        for (int i = 0; i < specs.size(); i++) {
            ImageBatchApiRequest.ImageInputSpec spec = specs.get(i);
            if (spec == null) continue;

            String id = spec.id() != null ? spec.id() : String.valueOf(i);
            result.add(new ImageInput(
                    id,
                    spec.storageRef(),
                    spec.digest(),
                    spec.declaredWidth(),
                    spec.declaredHeight(),
                    spec.declaredMimeType(),
                    null
            ));
        }
        return result;
    }

    /**
     * 转换策略。
     * 最坏情况复杂度：O(1)
     */
    private ProcessingPolicy convertPolicy(ImageBatchApiRequest.PolicySpec spec) {
        if (spec == null) {
            return ProcessingPolicy.defaultPolicy();
        }

        ResizePolicy resize = spec.resize() != null
                ? new ResizePolicy(
                        spec.resize().maxLongEdgePixels(),
                        spec.resize().cropX(),
                        spec.resize().cropY(),
                        spec.resize().cropWidth(),
                        spec.resize().cropHeight(),
                        spec.resize().maintainAspectRatio()
                )
                : ResizePolicy.defaultPolicy();

        WatermarkPolicy watermark = null;
        if (spec.watermark() != null) {
            watermark = new WatermarkPolicy(
                    WatermarkMode.fromString(spec.watermark().mode()),
                    spec.watermark().assetId(),
                    spec.watermark().opacity(),
                    spec.watermark().targetColorSpace() != null
                            ? ColorSpace.fromString(spec.watermark().targetColorSpace())
                            : null,
                    spec.watermark().positionXRatio(),
                    spec.watermark().positionYRatio(),
                    spec.watermark().tileGapX(),
                    spec.watermark().tileGapY(),
                    spec.watermark().tileRotationDegrees()
            );
        }

        return new ProcessingPolicy(
                spec.policyVersion() != null ? spec.policyVersion() : ProcessingPolicy.DEFAULT_POLICY_VERSION,
                spec.randomSeed(),
                resize,
                watermark,
                OutputFormat.fromString(spec.outputFormat()),
                MetadataLevel.fromString(spec.metadataLevel()),
                spec.targetColorSpace() != null
                        ? ColorSpace.fromString(spec.targetColorSpace())
                        : ColorSpace.SRGB,
                spec.allowSilentQualityDegrade(),
                spec.jpegQuality(),
                spec.pngCompressionLevel()
        );
    }

    /**
     * 解码水印素材。
     * 最坏情况复杂度：O(N)，N 为 Base64 长度
     */
    private byte[] decodeWatermarkAsset(String base64) {
        if (base64 == null || base64.trim().isEmpty()) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            throw new ImageBatchException(
                    "INVALID_PARAMETER",
                    "Invalid Base64 for watermark asset",
                    e.getMessage()
            );
        }
    }
}
