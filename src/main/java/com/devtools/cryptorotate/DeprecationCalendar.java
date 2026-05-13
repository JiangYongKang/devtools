package com.devtools.cryptorotate;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 算法弃用日历。
 * 线程安全：此类为只读快照，通过不可变 Map 实现，线程安全。
 * 弃用日历快照：所有弃用信息在类加载时构建，运行时只读。
 * 曲线名大小写规范化：EC 曲线名查询前进行小写规范化。
 */
public final class DeprecationCalendar {

    private static final Map<String, AlgorithmDeprecationInfo> DEPRECATION_MAP;

    static {
        Map<String, AlgorithmDeprecationInfo> map = new HashMap<>();

        map.put("AES", new AlgorithmDeprecationInfo(
                AlgorithmFamily.AES, null, DeprecationLevel.NONE,
                null, null, "NIST 推荐算法，无弃用计划"
        ));

        map.put("DEPRECATED_3DES", new AlgorithmDeprecationInfo(
                AlgorithmFamily.DEPRECATED_3DES, null, DeprecationLevel.CRITICAL,
                LocalDate.of(2023, 1, 1), LocalDate.of(2025, 1, 1),
                "NIST SP 800-131A Rev. 2 已弃用，2025 年后禁止使用"
        ));

        map.put("RSA_1024", new AlgorithmDeprecationInfo(
                AlgorithmFamily.RSA, 1024, DeprecationLevel.CRITICAL,
                LocalDate.of(2013, 1, 1), LocalDate.of(2023, 1, 1),
                "RSA-1024 已被 NIST 弃用，最小推荐 2048"
        ));

        map.put("RSA_2048", new AlgorithmDeprecationInfo(
                AlgorithmFamily.RSA, 2048, DeprecationLevel.WARNING,
                null, LocalDate.of(2030, 1, 1),
                "RSA-2048 短期可用，建议 2030 年前迁移至 RSA-3072+ 或 ECDSA"
        ));

        map.put("RSA_3072", new AlgorithmDeprecationInfo(
                AlgorithmFamily.RSA, 3072, DeprecationLevel.NONE,
                null, null, "NIST 推荐，安全强度约 128 位"
        ));

        map.put("RSA_4096", new AlgorithmDeprecationInfo(
                AlgorithmFamily.RSA, 4096, DeprecationLevel.NONE,
                null, null, "高安全强度，约 192 位"
        ));

        map.put("ECDSA_secp192r1", new AlgorithmDeprecationInfo(
                AlgorithmFamily.ECDSA, null, DeprecationLevel.WARNING,
                LocalDate.of(2020, 1, 1), LocalDate.of(2025, 1, 1),
                "P-192 安全强度不足，建议迁移至 P-256+"
        ));

        map.put("ECDSA_secp224r1", new AlgorithmDeprecationInfo(
                AlgorithmFamily.ECDSA, null, DeprecationLevel.WARNING,
                LocalDate.of(2020, 1, 1), LocalDate.of(2025, 1, 1),
                "P-224 安全强度不足，建议迁移至 P-256+"
        ));

        map.put("ECDSA_secp256r1", new AlgorithmDeprecationInfo(
                AlgorithmFamily.ECDSA, null, DeprecationLevel.NONE,
                null, null, "NIST P-256，推荐曲线，约 128 位安全强度"
        ));

        map.put("ECDSA_secp384r1", new AlgorithmDeprecationInfo(
                AlgorithmFamily.ECDSA, null, DeprecationLevel.NONE,
                null, null, "NIST P-384，约 192 位安全强度"
        ));

        map.put("ECDSA_secp521r1", new AlgorithmDeprecationInfo(
                AlgorithmFamily.ECDSA, null, DeprecationLevel.NONE,
                null, null, "NIST P-521，约 256 位安全强度"
        ));

        map.put("EDDSA", new AlgorithmDeprecationInfo(
                AlgorithmFamily.EDDSA, null, DeprecationLevel.NONE,
                null, null, "Ed25519/Ed448，现代椭圆曲线算法"
        ));

        DEPRECATION_MAP = Collections.unmodifiableMap(map);
    }

    private DeprecationCalendar() {}

    /**
     * 获取算法弃用信息。
     * 随机源质量假设：仅查询只读 Map，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：返回对象约 300 字节。
     *
     * @param family 算法族
     * @param keySize 密钥长度（RSA/AES 用），可为 null
     * @param curveName 曲线名（ECDSA 用），可为 null
     * @return 弃用信息，若无特定记录返回默认信息
     */
    public static AlgorithmDeprecationInfo getDeprecationInfo(
            AlgorithmFamily family, Integer keySize, String curveName) {

        String key;
        if (family == AlgorithmFamily.ECDSA && curveName != null) {
            key = family.name() + "_" + curveName.toLowerCase();
        } else if (family == AlgorithmFamily.RSA && keySize != null) {
            key = family.name() + "_" + keySize;
        } else if (family == AlgorithmFamily.AES && keySize != null) {
            key = "AES";
        } else {
            key = family.name();
        }

        AlgorithmDeprecationInfo info = DEPRECATION_MAP.get(key);
        if (info != null) {
            return info;
        }

        return new AlgorithmDeprecationInfo(
                family, keySize, DeprecationLevel.WARNING,
                null, null, "未在弃用日历中找到，建议人工确认"
        );
    }

    /**
     * 算法弃用信息记录。
     * 线程安全：record 不可变，线程安全。
     */
    public record AlgorithmDeprecationInfo(
            AlgorithmFamily family,
            Integer keySize,
            DeprecationLevel level,
            LocalDate deprecationDate,
            LocalDate sunsettedDate,
            String description
    ) {
        /**
         * 计算轮换建议天数。
         * 随机源质量假设：基于日期计算，无随机源依赖。
         * 敏感缓冲区清零义务：无。
         * 最坏情况编码输出长度上界：整数。
         */
        public Integer getRecommendedRotationDays() {
            if (level == DeprecationLevel.NONE) {
                if (family == AlgorithmFamily.AES) {
                    return 365;
                } else if (family == AlgorithmFamily.RSA && (keySize == null || keySize >= 3072)) {
                    return 730;
                } else if (family == AlgorithmFamily.ECDSA || family == AlgorithmFamily.EDDSA) {
                    return 730;
                }
                return 365;
            } else if (level == DeprecationLevel.WARNING) {
                return 90;
            } else {
                return 30;
            }
        }
    }
}
