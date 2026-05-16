package com.devtools.imagebatch;

/**
 * 处理策略快照。
 * 
 * 契约：
 * - 只读快照，不可修改
 * - 用于校验和对账
 * - 策略版本与指纹便于 CDN 回源一致性
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ProcessingPolicy(
        /**
         * 策略版本号。
         */
        String policyVersion,

        /**
         * 随机种子。
         * 用于可重复产出
         */
        Long randomSeed,

        /**
         * 缩放策略。
         */
        ResizePolicy resizePolicy,

        /**
         * 水印策略。
         * null 表示不加水印
         */
        WatermarkPolicy watermarkPolicy,

        /**
         * 输出格式。
         */
        OutputFormat outputFormat,

        /**
         * 元数据保留级别。
         */
        MetadataLevel metadataLevel,

        /**
         * 目标色彩空间。
         * null 表示不转换
         */
        ColorSpace targetColorSpace,

        /**
         * 是否静默降级质量。
         * 默认 false，禁止静默降级
         */
        Boolean allowSilentQualityDegrade,

        /**
         * JPEG 质量（1-100）。
         * null 表示使用默认
         */
        Integer jpegQuality,

        /**
         * PNG 压缩级别（1-9）。
         * null 表示使用默认
         */
        Integer pngCompressionLevel
) {

    /**
     * 默认策略版本。
     */
    public static final String DEFAULT_POLICY_VERSION = "1.0.0";

    /**
     * 创建默认策略。
     * 最坏情况复杂度：O(1)
     */
    public static ProcessingPolicy defaultPolicy() {
        return new ProcessingPolicy(
                DEFAULT_POLICY_VERSION,
                null,
                ResizePolicy.defaultPolicy(),
                null,
                OutputFormat.JPEG,
                MetadataLevel.NONE,
                ColorSpace.SRGB,
                false,
                85,
                6
        );
    }

    /**
     * 获取实际的静默降级标志。
     * 默认 false
     * 最坏情况复杂度：O(1)
     */
    public boolean actualAllowSilentDegrade() {
        return allowSilentQualityDegrade != null && allowSilentQualityDegrade;
    }

    /**
     * 计算策略指纹。
     * 用于对账和冲突检测
     * 像素与内存假设：仅字符串哈希，无像素分配
     * 线程安全边界：纯函数，无状态
     * 最坏情况复杂度：O(N)，N 为字符串长度
     */
    public String computeFingerprint() {
        StringBuilder sb = new StringBuilder();
        sb.append(policyVersion != null ? policyVersion : "");
        sb.append("|");
        sb.append(randomSeed != null ? randomSeed : "");
        sb.append("|");
        sb.append(resizePolicy != null ? resizePolicy.hashCode() : 0);
        sb.append("|");
        sb.append(watermarkPolicy != null ? watermarkPolicy.hashCode() : 0);
        sb.append("|");
        sb.append(outputFormat != null ? outputFormat : "");
        sb.append("|");
        sb.append(metadataLevel != null ? metadataLevel : "");
        sb.append("|");
        sb.append(targetColorSpace != null ? targetColorSpace : "");
        return Integer.toHexString(sb.toString().hashCode());
    }
}
