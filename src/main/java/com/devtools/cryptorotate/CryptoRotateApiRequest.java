package com.devtools.cryptorotate;

import java.util.List;
import java.util.stream.Collectors;

/**
 * HTTP API 批量请求。
 * 线程安全：record 不可变，线程安全。
 * 曲线名大小写规范化：转换为服务请求时会规范化曲线名。
 */
public record CryptoRotateApiRequest(
        String templateVersion,
        List<KeyRequestItem> items
) {

    /**
     * 单个密钥请求项（HTTP 层）。
     * 线程安全：record 不可变，线程安全。
     */
    public record KeyRequestItem(
            String family,
            Integer keySize,
            String curveName,
            String format,
            String keyId,
            String description
    ) {}

    /**
     * 转换为服务层请求。
     * 随机源质量假设：仅数据转换，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：与输入成正比。
     */
    public BatchKeyRequest toServiceRequest() {
        List<KeyRequest> serviceItems = items.stream()
                .map(this::toServiceItem)
                .collect(Collectors.toList());
        return new BatchKeyRequest(templateVersion, serviceItems);
    }

    private KeyRequest toServiceItem(KeyRequestItem item) {
        AlgorithmFamily family = parseFamily(item.family());
        KeyFormat format = parseFormat(item.format());
        return new KeyRequest(
                family,
                item.keySize(),
                item.curveName(),
                format,
                item.keyId(),
                item.description(),
                templateVersion
        );
    }

    private AlgorithmFamily parseFamily(String family) {
        if (family == null) {
            throw new CryptoRotateException("INVALID_FAMILY", "Algorithm family is required");
        }
        try {
            return AlgorithmFamily.valueOf(family.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CryptoRotateException("INVALID_FAMILY",
                    "Unknown algorithm family: " + family);
        }
    }

    private KeyFormat parseFormat(String format) {
        if (format == null) {
            return KeyFormat.PEM;
        }
        try {
            return KeyFormat.valueOf(format.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CryptoRotateException("INVALID_FORMAT",
                    "Unknown key format: " + format);
        }
    }
}
