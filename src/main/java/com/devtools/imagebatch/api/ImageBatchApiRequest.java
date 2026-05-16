package com.devtools.imagebatch.api;

import java.util.List;

/**
 * HTTP API 请求记录。
 * 
 * 契约：
 * - 与 DOC_081 字段表对齐
 * - 仅做参数承载，不包含业务逻辑
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ImageBatchApiRequest(
        /**
         * 输入列表。
         */
        List<ImageInputSpec> inputs,

        /**
         * 处理策略。
         */
        PolicySpec policy,

        /**
         * 水印素材 Base64（可选）。
         */
        String watermarkAssetBase64
) {

    /**
     * 输入规格。
     */
    public record ImageInputSpec(
            String id,
            String storageRef,
            String digest,
            Integer declaredWidth,
            Integer declaredHeight,
            String declaredMimeType
    ) {
    }

    /**
     * 策略规格。
     */
    public record PolicySpec(
            String policyVersion,
            Long randomSeed,
            ResizeSpec resize,
            WatermarkSpec watermark,
            String outputFormat,
            String metadataLevel,
            String targetColorSpace,
            Boolean allowSilentQualityDegrade,
            Integer jpegQuality,
            Integer pngCompressionLevel
    ) {
    }

    /**
     * 缩放规格。
     */
    public record ResizeSpec(
            Integer maxLongEdgePixels,
            Integer cropX,
            Integer cropY,
            Integer cropWidth,
            Integer cropHeight,
            Boolean maintainAspectRatio
    ) {
    }

    /**
     * 水印规格。
     */
    public record WatermarkSpec(
            String mode,
            String assetId,
            Float opacity,
            String targetColorSpace,
            Float positionXRatio,
            Float positionYRatio,
            Integer tileGapX,
            Integer tileGapY,
            Float tileRotationDegrees
    ) {
    }
}
