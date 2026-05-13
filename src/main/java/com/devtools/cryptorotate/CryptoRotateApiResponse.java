package com.devtools.cryptorotate;

import java.util.List;
import java.util.stream.Collectors;

/**
 * HTTP API 响应包装。
 * 线程安全：record 不可变，线程安全。
 */
public record CryptoRotateApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    /**
     * 成功响应。
     * 随机源质量假设：仅包装，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：与 data 成正比。
     */
    public static <T> CryptoRotateApiResponse<T> success(T data) {
        return new CryptoRotateApiResponse<>(true, data, null, null);
    }

    /**
     * 错误响应。
     * 随机源质量假设：仅包装，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：约 500 字节。
     */
    public static <T> CryptoRotateApiResponse<T> error(String errorCode, String errorMessage) {
        return new CryptoRotateApiResponse<>(false, null, errorCode, errorMessage);
    }

    /**
     * 批量结果的 API 视图。
     * 线程安全：record 不可变，线程安全。
     */
    public record BatchKeyResultView(
            boolean allSuccess,
            int totalCount,
            int successCount,
            int errorCount,
            String templateVersion,
            String batchDigest,
            List<KeyResultView> items
    ) {

        /**
         * 从服务层结果转换。
         * 随机源质量假设：仅数据转换，无随机源依赖。
         * 敏感缓冲区清零义务：无。
         * 最坏情况编码输出长度上界：与输入成正比。
         */
        public static BatchKeyResultView from(BatchKeyResult result) {
            List<KeyResultView> views = result.items().stream()
                    .map(KeyResultView::from)
                    .collect(Collectors.toList());
            return new BatchKeyResultView(
                    result.allSuccess(),
                    result.totalCount(),
                    result.successCount(),
                    result.errorCount(),
                    result.templateVersion(),
                    result.batchDigest(),
                    views
            );
        }
    }

    /**
     * 单个密钥结果的 API 视图。
     * 线程安全：record 不可变，线程安全。
     * 私钥不落日志：privateKeyMaterial 标记为敏感字段。
     */
    public record KeyResultView(
            boolean success,
            String keyId,
            String family,
            Integer keySize,
            String curveName,
            String format,
            String publicKeyFingerprint,
            String parameterDigest,
            String publicKeyMaterial,
            String privateKeyMaterial,
            boolean sensitiveMaterialInResponse,
            boolean hasDeprecationWarning,
            String deprecationLevel,
            String deprecationMessage,
            Integer recommendedRotationDays,
            String recommendedRotateBy,
            String errorCode,
            String errorMessage
    ) {

        /**
         * 从服务层结果转换。
         * 随机源质量假设：仅数据转换，无随机源依赖。
         * 敏感缓冲区清零义务：无额外缓冲区需清理。
         * 最坏情况编码输出长度上界：取决于密钥材料大小。
         */
        public static KeyResultView from(KeyResult result) {
            return new KeyResultView(
                    result.success(),
                    result.keyId(),
                    result.family() != null ? result.family().name() : null,
                    result.keySize(),
                    result.curveName(),
                    result.format() != null ? result.format().name() : null,
                    result.publicKeyFingerprint(),
                    result.parameterDigest(),
                    result.publicKeyMaterial(),
                    result.privateKeyMaterial(),
                    result.privateKeyMaterial() != null,
                    result.hasDeprecationWarning(),
                    result.deprecationLevel() != null ? result.deprecationLevel().name() : null,
                    result.deprecationMessage(),
                    result.recommendedRotationDays(),
                    result.recommendedRotateBy() != null ? result.recommendedRotateBy().toString() : null,
                    result.errorCode(),
                    result.errorMessage()
            );
        }
    }

    /**
     * 轮换提示的 API 视图。
     * 线程安全：record 不可变，线程安全。
     */
    public record RotationHintView(
            String family,
            Integer keySize,
            String curveName,
            String deprecationLevel,
            String deprecationMessage,
            Integer recommendedRotationDays,
            String recommendedRotateBy,
            String estimatedExpiryDate,
            boolean isDeprecationImminent
    ) {

        public static RotationHintView from(RotationHintResult result) {
            return new RotationHintView(
                    result.family() != null ? result.family().name() : null,
                    result.keySize(),
                    result.curveName(),
                    result.deprecationLevel() != null ? result.deprecationLevel().name() : null,
                    result.deprecationMessage(),
                    result.recommendedRotationDays(),
                    result.recommendedRotateBy() != null ? result.recommendedRotateBy().toString() : null,
                    result.estimatedExpiryDate() != null ? result.estimatedExpiryDate().toString() : null,
                    result.isDeprecationImminent()
            );
        }
    }
}
