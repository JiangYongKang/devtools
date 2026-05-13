package com.devtools.cryptorotate;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 最小长度与曲线配置。
 * 线程安全：此类为只读快照，不可变数据结构，线程安全。
 * 弃用日历快照：与 DeprecationCalendar 保持一致。
 * 曲线名大小写规范化：曲线名集合使用小写存储，查询前规范化。
 */
public final class MinLengthCurve {

    private static final Map<AlgorithmFamily, Integer> MIN_KEY_SIZE;
    private static final Map<AlgorithmFamily, Set<Integer>> ALLOWED_KEY_SIZES;
    private static final Set<String> ALLOWED_EC_CURVES;

    static {
        Map<AlgorithmFamily, Integer> minSize = new HashMap<>();
        minSize.put(AlgorithmFamily.AES, 128);
        minSize.put(AlgorithmFamily.DEPRECATED_3DES, 112);
        minSize.put(AlgorithmFamily.RSA, 2048);
        minSize.put(AlgorithmFamily.ECDSA, 256);
        minSize.put(AlgorithmFamily.EDDSA, 255);
        MIN_KEY_SIZE = Collections.unmodifiableMap(minSize);

        Map<AlgorithmFamily, Set<Integer>> allowed = new HashMap<>();
        allowed.put(AlgorithmFamily.AES, Set.of(128, 192, 256));
        allowed.put(AlgorithmFamily.DEPRECATED_3DES, Set.of(112, 168));
        allowed.put(AlgorithmFamily.RSA, Set.of(2048, 3072, 4096));
        allowed.put(AlgorithmFamily.ECDSA, Set.of(256, 384, 521));
        allowed.put(AlgorithmFamily.EDDSA, Set.of(255, 448));
        ALLOWED_KEY_SIZES = Collections.unmodifiableMap(allowed);

        ALLOWED_EC_CURVES = Set.of(
                "secp192r1", "secp224r1", "secp256r1", "secp384r1", "secp521r1",
                "x25519", "x448", "ed25519", "ed448"
        );
    }

    private MinLengthCurve() {}

    /**
     * 获取算法族的最小密钥长度。
     * 随机源质量假设：只读查询，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：整数。
     */
    public static int getMinKeySize(AlgorithmFamily family) {
        return MIN_KEY_SIZE.getOrDefault(family, 128);
    }

    /**
     * 检查密钥长度是否允许。
     * 随机源质量假设：只读查询，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：布尔值。
     */
    public static boolean isKeySizeAllowed(AlgorithmFamily family, int keySize) {
        Set<Integer> allowed = ALLOWED_KEY_SIZES.get(family);
        return allowed != null && allowed.contains(keySize);
    }

    /**
     * 获取允许的密钥长度集合。
     * 随机源质量假设：只读查询，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：返回集合约 200 字节。
     */
    public static Set<Integer> getAllowedKeySizes(AlgorithmFamily family) {
        return ALLOWED_KEY_SIZES.getOrDefault(family, Set.of());
    }

    /**
     * 检查 EC 曲线名是否允许。
     * 随机源质量假设：只读查询，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：布尔值。
     * 曲线名大小写规范化：输入曲线名会被转为小写后查询。
     */
    public static boolean isCurveAllowed(String curveName) {
        if (curveName == null) {
            return false;
        }
        return ALLOWED_EC_CURVES.contains(curveName.toLowerCase());
    }

    /**
     * 规范化曲线名（转为小写）。
     * 随机源质量假设：字符串处理，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：返回字符串长度与输入相同。
     */
    public static String normalizeCurveName(String curveName) {
        return curveName == null ? null : curveName.toLowerCase();
    }
}
