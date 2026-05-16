package com.devtools.imagebatch;

import java.util.ArrayList;
import java.util.List;

/**
 * 策略校验器。
 * 
 * 契约：
 * - 校验缩放、水印、输出格式等策略合法性
 * - 冲突或非法参数显式报告，包含策略指纹
 * - 校验逻辑单源，禁止在适配层复制第二套
 * 
 * 线程安全：无状态，多线程安全
 */
public class PolicyValidator {

    private static final String ERROR_CODE_POLICY_INVALID = "POLICY_INVALID";
    private static final String ERROR_CODE_COLOR_SPACE_UNSUPPORTED = "COLOR_SPACE_UNSUPPORTED";
    private static final String ERROR_CODE_WATERMARK_ASSET_REFUSED = "WATERMARK_ASSET_REFUSED";

    private final BudgetConfig budgetConfig;

    /**
     * 默认构造函数。
     * 使用默认预算配置
     * 像素与内存假设：仅引用，无像素分配
     * 线程安全边界：无状态
     * 最坏情况复杂度：O(1)
     */
    public PolicyValidator() {
        this.budgetConfig = BudgetConfig.defaultConfig();
    }

    /**
     * 带预算配置构造函数。
     * 允许注入自定义预算，便于单测
     * 像素与内存假设：仅引用
     * 线程安全边界：无状态
     * 最坏情况复杂度：O(1)
     */
    public PolicyValidator(BudgetConfig budgetConfig) {
        this.budgetConfig = budgetConfig != null ? budgetConfig : BudgetConfig.defaultConfig();
    }

    /**
     * 校验处理策略。
     * 校验顺序：缩放 -> 水印 -> 输出格式 -> 元数据 -> 色彩空间
     * 像素与内存假设：仅元数据校验，无像素分配
     * 线程安全边界：纯函数，无状态
     * 取消协作语义：不涉及取消
     * 最坏情况复杂度：O(1)
     * 
     * @param policy 处理策略
     * @throws ImageBatchException 策略非法时抛出
     */
    public void validatePolicy(ProcessingPolicy policy) {
        if (policy == null) {
            throw new ImageBatchException(
                    ERROR_CODE_POLICY_INVALID,
                    "Processing policy cannot be null"
            );
        }

        List<String> violations = new ArrayList<>();
        String fingerprint = policy.computeFingerprint();

        validateResizePolicy(policy.resizePolicy(), violations);
        validateWatermarkPolicy(policy.watermarkPolicy(), violations);
        validateOutputFormat(policy, violations);
        validateMetadataPolicy(policy.metadataLevel(), violations);
        validateColorSpacePolicy(policy, violations);

        if (!violations.isEmpty()) {
            throw new ImageBatchException(
                    ERROR_CODE_POLICY_INVALID,
                    "Processing policy validation failed: " + String.join("; ", violations),
                    "Violations: " + violations,
                    fingerprint,
                    false
            );
        }
    }

    /**
     * 校验缩放策略。
     * 像素与内存假设：仅整数校验，无像素分配
     * 最坏情况复杂度：O(1)
     */
    private void validateResizePolicy(ResizePolicy resize, List<String> violations) {
        if (resize == null) {
            violations.add("Resize policy is required");
            return;
        }

        if (resize.maxLongEdgePixels() != null && resize.maxLongEdgePixels() <= 0) {
            violations.add("maxLongEdgePixels must be positive");
        }

        if (resize.hasCrop()) {
            if (resize.cropX() < 0) violations.add("cropX must be non-negative");
            if (resize.cropY() < 0) violations.add("cropY must be non-negative");
            if (resize.cropWidth() <= 0) violations.add("cropWidth must be positive");
            if (resize.cropHeight() <= 0) violations.add("cropHeight must be positive");
        } else {
            boolean partial = (resize.cropX() != null || resize.cropY() != null
                    || resize.cropWidth() != null || resize.cropHeight() != null);
            if (partial) {
                violations.add("Crop parameters must be all provided or all null");
            }
        }
    }

    /**
     * 校验水印策略。
     * 像素与内存假设：仅元数据校验
     * 最坏情况复杂度：O(1)
     */
    private void validateWatermarkPolicy(WatermarkPolicy watermark, List<String> violations) {
        if (watermark == null) {
            return;
        }

        if (watermark.assetId() == null || watermark.assetId().trim().isEmpty()) {
            violations.add("Watermark assetId is required");
        }

        if (watermark.opacity() != null) {
            if (watermark.opacity() < 0.0f || watermark.opacity() > 1.0f) {
                violations.add("Watermark opacity must be in range [0.0, 1.0]");
            }
        }

        WatermarkMode mode = watermark.actualMode();
        if (mode == WatermarkMode.SINGLE) {
            validateSinglePosition(watermark, violations);
        } else {
            validateTiledParams(watermark, violations);
        }
    }

    /**
     * 校验单点水印位置。
     * 最坏情况复杂度：O(1)
     */
    private void validateSinglePosition(WatermarkPolicy watermark, List<String> violations) {
        if (watermark.positionXRatio() != null) {
            if (watermark.positionXRatio() < 0.0f || watermark.positionXRatio() > 1.0f) {
                violations.add("positionXRatio must be in range [0.0, 1.0]");
            }
        }
        if (watermark.positionYRatio() != null) {
            if (watermark.positionYRatio() < 0.0f || watermark.positionYRatio() > 1.0f) {
                violations.add("positionYRatio must be in range [0.0, 1.0]");
            }
        }
    }

    /**
     * 校验平铺水印参数。
     * 最坏情况复杂度：O(1)
     */
    private void validateTiledParams(WatermarkPolicy watermark, List<String> violations) {
        if (watermark.tileGapX() != null && watermark.tileGapX() < 0) {
            violations.add("tileGapX must be non-negative");
        }
        if (watermark.tileGapY() != null && watermark.tileGapY() < 0) {
            violations.add("tileGapY must be non-negative");
        }
    }

    /**
     * 校验输出格式。
     * 像素与内存假设：无像素分配
     * 最坏情况复杂度：O(1)
     */
    private void validateOutputFormat(ProcessingPolicy policy, List<String> violations) {
        if (policy.outputFormat() == null) {
            violations.add("Output format is required");
            return;
        }

        if (policy.jpegQuality() != null) {
            if (policy.jpegQuality() < 1 || policy.jpegQuality() > 100) {
                violations.add("JPEG quality must be in range [1, 100]");
            }
        }

        if (policy.pngCompressionLevel() != null) {
            if (policy.pngCompressionLevel() < 1 || policy.pngCompressionLevel() > 9) {
                violations.add("PNG compression level must be in range [1, 9]");
            }
        }
    }

    /**
     * 校验元数据策略。
     * 最坏情况复杂度：O(1)
     */
    private void validateMetadataPolicy(MetadataLevel level, List<String> violations) {
        if (level == null) {
            violations.add("Metadata level is required");
        }
    }

    /**
     * 校验色彩空间策略。
     * 回退路径副作用：若输入空间无法降级到目标，可能抛出异常
     * 最坏情况复杂度：O(1)
     */
    private void validateColorSpacePolicy(ProcessingPolicy policy, List<String> violations) {
        if (policy.targetColorSpace() == null) {
            return;
        }

        if (policy.watermarkPolicy() != null && policy.watermarkPolicy().targetColorSpace() != null) {
            ColorSpace wmSpace = policy.watermarkPolicy().targetColorSpace();
            ColorSpace targetSpace = policy.targetColorSpace();
            if (!wmSpace.canDowngradeTo(targetSpace)) {
                throw new ImageBatchException(
                        ERROR_CODE_COLOR_SPACE_UNSUPPORTED,
                        "Watermark color space cannot be converted to target: " + wmSpace + " -> " + targetSpace,
                        "Watermark: " + wmSpace + ", Target: " + targetSpace,
                        policy.computeFingerprint(),
                        false
                );
            }
        }
    }

    /**
     * 校验水印素材。
     * 像素与内存假设：仅字节大小校验
     * 线程安全边界：纯函数
     * 最坏情况复杂度：O(1)
     * 
     * @param assetBytes 素材字节
     * @param policy 处理策略
     * @throws ImageBatchException 素材拒绝时抛出
     */
    public void validateWatermarkAsset(byte[] assetBytes, ProcessingPolicy policy) {
        if (policy.watermarkPolicy() == null) {
            return;
        }

        if (assetBytes == null || assetBytes.length == 0) {
            throw new ImageBatchException(
                    ERROR_CODE_WATERMARK_ASSET_REFUSED,
                    "Watermark asset is empty",
                    null,
                    policy.computeFingerprint(),
                    false
            );
        }

        if (assetBytes.length > budgetConfig.maxWatermarkAssetBytes()) {
            throw new ImageBatchException(
                    ERROR_CODE_WATERMARK_ASSET_REFUSED,
                    "Watermark asset exceeds size limit: " + assetBytes.length + " > " + budgetConfig.maxWatermarkAssetBytes(),
                    "Maximum watermark asset size: " + budgetConfig.maxWatermarkAssetBytes() + " bytes",
                    policy.computeFingerprint(),
                    false
            );
        }
    }
}
