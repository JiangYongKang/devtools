package com.devtools.cryptorotate;

import org.springframework.stereotype.Service;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.time.LocalDate;
import java.util.*;

/**
 * 核心服务：密钥生成与轮换提示。
 * 线程安全：服务无状态，通过传入的 RandomSourceProvider 控制随机源；
 *   弃用日历为只读快照，读取路径线程安全。
 * 弃用日历快照：所有弃用信息来自 DeprecationCalendar 只读快照，
 *   适配层不复制第二套日历。
 * 曲线名大小写规范化：ECDSA 曲线名在参数校验时规范化为小写。
 */
@Service
public class CryptoRotateService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_FAMILY = "INVALID_FAMILY";
    private static final String ERROR_CODE_INVALID_KEY_SIZE = "INVALID_KEY_SIZE";
    private static final String ERROR_CODE_INVALID_CURVE = "INVALID_CURVE";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_PEM_SIZE_EXCEEDED = "PEM_SIZE_EXCEEDED";
    private static final String ERROR_CODE_KEY_ID_DUPLICATE = "KEY_ID_DUPLICATE";
    private static final String ERROR_CODE_RANDOM_FAILURE = "RANDOM_FAILURE";
    private static final String ERROR_CODE_KEY_GEN_FAILURE = "KEY_GEN_FAILURE";

    private static final int MAX_BATCH_SIZE = 10;
    private static final int MAX_TOTAL_PEM_SIZE = 32 * 1024;
    private static final String TEMPLATE_VERSION_DEFAULT = "v1.0";

    private final RandomSourceProvider randomSourceProvider;
    private final SecureMemoryEraser memoryEraser;

    /**
     * 默认构造方法（生产用）。
     * 随机源质量假设：使用系统默认 SecureRandom，熵源质量取决于操作系统。
     * 敏感缓冲区清零义务：使用默认 SecureMemoryEraser，实际在 JVM 中尽力清零。
     * 最坏情况编码输出长度上界：单个 RSA-4096 密钥对 PEM 约 3KB。
     */
    public CryptoRotateService() {
        this(null, null);
    }

    /**
     * 带依赖注入的构造方法（测试用）。
     * 随机源质量假设：若提供 RandomSourceProvider，使用其提供的 SecureRandom；
     *   测试中可用确定性随机源。
     * 敏感缓冲区清零义务：若提供 SecureMemoryEraser，使用其实现；
     *   测试中可验证清零调用。
     * 最坏情况编码输出长度上界：与默认构造相同。
     */
    public CryptoRotateService(RandomSourceProvider randomSourceProvider,
                               SecureMemoryEraser memoryEraser) {
        this.randomSourceProvider = randomSourceProvider;
        this.memoryEraser = memoryEraser;
    }

    /**
     * 批量生成密钥。
     * 随机源质量假设：依赖 SecureRandom 的质量；测试中可注入确定性源。
     * 敏感缓冲区清零义务：生成过程中产生的中间敏感缓冲区会尽力清零。
     * 最坏情况编码输出长度上界：MAX_BATCH_SIZE * 4KB = 40KB（但受 MAX_TOTAL_PEM_SIZE 限制为 32KB）。
     *
     * @param request 批量请求
     * @return 批量结果
     */
    public BatchKeyResult generateKeys(BatchKeyRequest request) {
        if (request == null) {
            throw new CryptoRotateException(ERROR_CODE_NULL_INPUT, "request cannot be null");
        }
        if (request.requests() == null || request.requests().isEmpty()) {
            throw new CryptoRotateException(ERROR_CODE_NULL_INPUT, "requests list cannot be empty");
        }
        if (request.requests().size() > MAX_BATCH_SIZE) {
            throw new CryptoRotateException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        validateKeyIds(request.requests());

        SecureRandom secureRandom = getSecureRandom();

        List<KeyResult> results = new ArrayList<>(request.requests().size());
        int successCount = 0;
        int errorCount = 0;
        int totalPemSize = 0;

        for (KeyRequest item : request.requests()) {
            try {
                validateRequest(item);

                KeyResult result = generateSingleKey(item, secureRandom);

                int itemSize = estimatePemSize(result);
                if (totalPemSize + itemSize > MAX_TOTAL_PEM_SIZE) {
                    results.add(KeyResult.error(item.keyId(), item.family(),
                            ERROR_CODE_PEM_SIZE_EXCEEDED,
                            "Total PEM size exceeds maximum of " + MAX_TOTAL_PEM_SIZE));
                    errorCount++;
                    continue;
                }
                totalPemSize += itemSize;

                results.add(result);
                successCount++;
            } catch (CryptoRotateException e) {
                results.add(KeyResult.error(item.keyId(), item.family(),
                        e.getErrorCode(), e.getMessage()));
                errorCount++;
            } catch (Exception e) {
                results.add(KeyResult.error(item.keyId(), item.family(),
                        ERROR_CODE_KEY_GEN_FAILURE,
                        "Key generation failed: " + e.getMessage()));
                errorCount++;
            }
        }

        String templateVersion = request.templateVersion() != null
                ? request.templateVersion() : TEMPLATE_VERSION_DEFAULT;
        String batchDigest = computeBatchDigest(templateVersion, results);

        return new BatchKeyResult(
                errorCount == 0,
                request.requests().size(),
                successCount,
                errorCount,
                templateVersion,
                batchDigest,
                results
        );
    }

    /**
     * 获取轮换提示。
     * 随机源质量假设：仅读弃用日历，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：约 500 字节。
     */
    public RotationHintResult getRotationHint(RotationHintRequest request) {
        if (request == null || request.family() == null) {
            throw new CryptoRotateException(ERROR_CODE_NULL_INPUT, "family is required");
        }

        DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo =
                DeprecationCalendar.getDeprecationInfo(
                        request.family(),
                        request.keySize(),
                        request.curveName()
                );

        LocalDate creationDate = request.creationDate() != null
                ? request.creationDate() : LocalDate.now();

        Integer rotationDays = deprecationInfo.getRecommendedRotationDays();
        LocalDate recommendedRotateBy = creationDate.plusDays(rotationDays);

        LocalDate estimatedExpiry = deprecationInfo.sunsettedDate();
        if (estimatedExpiry == null) {
            estimatedExpiry = recommendedRotateBy;
        }

        boolean imminent = deprecationInfo.level() == DeprecationLevel.CRITICAL
                || (deprecationInfo.sunsettedDate() != null
                && LocalDate.now().plusDays(90).isAfter(deprecationInfo.sunsettedDate()));

        return new RotationHintResult(
                request.family(),
                request.keySize(),
                request.curveName(),
                deprecationInfo.level(),
                deprecationInfo.description(),
                rotationDays,
                recommendedRotateBy,
                estimatedExpiry,
                imminent
        );
    }

    /**
     * 生成单个密钥。
     * 随机源质量假设：依赖传入的 SecureRandom。
     * 敏感缓冲区清零义务：调用方确保中间缓冲区清零。
     * 最坏情况编码输出长度上界：取决于密钥类型和大小。
     */
    private KeyResult generateSingleKey(KeyRequest request, SecureRandom secureRandom) {
        AlgorithmFamily family = request.family();
        KeyFormat format = request.format() != null ? request.format() : KeyFormat.PEM;
        String keyId = request.keyId() != null ? request.keyId() : generateKeyId();

        DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo =
                DeprecationCalendar.getDeprecationInfo(family, request.keySize(), request.curveName());

        try {
            if (family.isSymmetric()) {
                return generateSymmetricKey(request, format, keyId, secureRandom, deprecationInfo);
            } else {
                return generateAsymmetricKeyPair(request, format, keyId, secureRandom, deprecationInfo);
            }
        } catch (NoSuchAlgorithmException | InvalidAlgorithmParameterException e) {
            throw new CryptoRotateException(ERROR_CODE_KEY_GEN_FAILURE,
                    "Algorithm not available: " + e.getMessage(), e);
        }
    }

    private KeyResult generateSymmetricKey(KeyRequest request, KeyFormat format, String keyId,
                                           SecureRandom secureRandom,
                                           DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo)
            throws NoSuchAlgorithmException {

        AlgorithmFamily family = request.family();
        int keySize = request.keySize() != null ? request.keySize() : 256;

        KeyGenerator keyGen;
        if (family == AlgorithmFamily.AES) {
            keyGen = KeyGenerator.getInstance("AES");
        } else if (family == AlgorithmFamily.DEPRECATED_3DES) {
            keyGen = KeyGenerator.getInstance("DESede");
        } else {
            throw new CryptoRotateException(ERROR_CODE_INVALID_FAMILY,
                    "Unsupported symmetric algorithm: " + family);
        }

        keyGen.init(keySize, secureRandom);
        SecretKey secretKey = keyGen.generateKey();

        String parameterDigest = computeParameterDigest(family.name(), keySize, null,
                request.templateVersion() != null ? request.templateVersion() : TEMPLATE_VERSION_DEFAULT);

        String keyMaterial;
        if (format == KeyFormat.RAW_BASE64 || format == KeyFormat.DER_BASE64) {
            keyMaterial = Base64.getEncoder().encodeToString(secretKey.getEncoded());
        } else {
            keyMaterial = formatAsPem("SYMMETRIC KEY", secretKey.getEncoded());
        }

        eraseSensitiveBuffer(secretKey.getEncoded());

        return KeyResult.successSymmetric(
                keyId, family, keySize, format,
                parameterDigest, keyMaterial, deprecationInfo
        );
    }

    private KeyResult generateAsymmetricKeyPair(KeyRequest request, KeyFormat format, String keyId,
                                                SecureRandom secureRandom,
                                                DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo)
            throws NoSuchAlgorithmException, InvalidAlgorithmParameterException {

        AlgorithmFamily family = request.family();
        KeyPairGenerator keyPairGen;
        PublicKey publicKey;
        PrivateKey privateKey;
        Integer keySize = request.keySize();
        String curveName = request.curveName();

        if (family == AlgorithmFamily.RSA) {
            int rsaKeySize = keySize != null ? keySize : 2048;
            keyPairGen = KeyPairGenerator.getInstance("RSA");
            keyPairGen.initialize(rsaKeySize, secureRandom);
            KeyPair pair = keyPairGen.generateKeyPair();
            publicKey = pair.getPublic();
            privateKey = pair.getPrivate();
        } else if (family == AlgorithmFamily.ECDSA) {
            String curve = curveName != null ? curveName.toLowerCase() : "secp256r1";
            keyPairGen = KeyPairGenerator.getInstance("EC");
            keyPairGen.initialize(new ECGenParameterSpec(curve), secureRandom);
            KeyPair pair = keyPairGen.generateKeyPair();
            publicKey = pair.getPublic();
            privateKey = pair.getPrivate();
        } else if (family == AlgorithmFamily.EDDSA) {
            keyPairGen = KeyPairGenerator.getInstance("Ed25519");
            keyPairGen.initialize(255, secureRandom);
            KeyPair pair = keyPairGen.generateKeyPair();
            publicKey = pair.getPublic();
            privateKey = pair.getPrivate();
            keySize = 255;
        } else {
            throw new CryptoRotateException(ERROR_CODE_INVALID_FAMILY,
                    "Unsupported asymmetric algorithm: " + family);
        }

        String publicKeyFingerprint = computeFingerprint(publicKey.getEncoded());
        String parameterDigest = computeParameterDigest(
                family.name(), keySize, curveName,
                request.templateVersion() != null ? request.templateVersion() : TEMPLATE_VERSION_DEFAULT
        );

        String pubMaterial;
        String privMaterial;

        if (format == KeyFormat.DER_BASE64) {
            pubMaterial = Base64.getEncoder().encodeToString(publicKey.getEncoded());
            privMaterial = Base64.getEncoder().encodeToString(privateKey.getEncoded());
        } else {
            pubMaterial = formatAsPem("PUBLIC KEY", publicKey.getEncoded());
            privMaterial = formatAsPem("PRIVATE KEY", privateKey.getEncoded());
        }

        eraseSensitiveBuffer(privateKey.getEncoded());

        return KeyResult.successAsymmetric(
                keyId, family, keySize, curveName, format,
                publicKeyFingerprint, parameterDigest,
                pubMaterial, privMaterial, deprecationInfo
        );
    }

    private void validateRequest(KeyRequest request) {
        AlgorithmFamily family = request.family();
        if (family == null) {
            throw new CryptoRotateException(ERROR_CODE_INVALID_FAMILY, "family is required");
        }

        if (family == AlgorithmFamily.AES || family == AlgorithmFamily.DEPRECATED_3DES) {
            Integer keySize = request.keySize();
            if (keySize == null) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_KEY_SIZE,
                        "keySize is required for " + family);
            }
            if (!MinLengthCurve.isKeySizeAllowed(family, keySize)) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_KEY_SIZE,
                        "Invalid keySize " + keySize + " for " + family +
                                "; allowed: " + MinLengthCurve.getAllowedKeySizes(family));
            }
        }

        if (family == AlgorithmFamily.RSA) {
            Integer keySize = request.keySize();
            if (keySize == null) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_KEY_SIZE,
                        "keySize is required for RSA");
            }
            if (!MinLengthCurve.isKeySizeAllowed(family, keySize)) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_KEY_SIZE,
                        "Invalid keySize " + keySize + " for RSA; allowed: " +
                                MinLengthCurve.getAllowedKeySizes(family));
            }
        }

        if (family == AlgorithmFamily.ECDSA) {
            String curveName = request.curveName();
            if (curveName == null) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_CURVE,
                        "curveName is required for ECDSA");
            }
            if (!MinLengthCurve.isCurveAllowed(curveName)) {
                throw new CryptoRotateException(ERROR_CODE_INVALID_CURVE,
                        "Invalid curve: " + curveName);
            }
        }

        KeyFormat format = request.format();
        if (format != null) {
            if (family.isSymmetric() && format == KeyFormat.PEM) {
                // PEM 对于对称密钥使用自定义头部
            }
        }
    }

    private void validateKeyIds(List<KeyRequest> requests) {
        Set<String> seen = new HashSet<>();
        for (KeyRequest req : requests) {
            if (req.keyId() != null) {
                if (seen.contains(req.keyId())) {
                    throw new CryptoRotateException(ERROR_CODE_KEY_ID_DUPLICATE,
                            "Duplicate keyId: " + req.keyId());
                }
                seen.add(req.keyId());
            }
        }
    }

    private SecureRandom getSecureRandom() {
        if (randomSourceProvider != null) {
            try {
                return randomSourceProvider.getSecureRandom();
            } catch (Exception e) {
                throw new CryptoRotateException(ERROR_CODE_RANDOM_FAILURE,
                        "Random source failure: " + e.getMessage(), e);
            }
        }
        try {
            return SecureRandom.getInstanceStrong();
        } catch (NoSuchAlgorithmException e) {
            return new SecureRandom();
        }
    }

    private void eraseSensitiveBuffer(byte[] buffer) {
        if (memoryEraser != null) {
            memoryEraser.erase(buffer);
        } else {
            Arrays.fill(buffer, (byte) 0);
        }
    }

    private String formatAsPem(String label, byte[] data) {
        String base64 = Base64.getEncoder().encodeToString(data);
        StringBuilder pem = new StringBuilder();
        pem.append("-----BEGIN ").append(label).append("-----\n");
        for (int i = 0; i < base64.length(); i += 64) {
            int end = Math.min(i + 64, base64.length());
            pem.append(base64, i, end).append("\n");
        }
        pem.append("-----END ").append(label).append("-----\n");
        return pem.toString();
    }

    private int estimatePemSize(KeyResult result) {
        if (!result.success()) {
            return 0;
        }
        int size = 0;
        if (result.publicKeyMaterial() != null) {
            size += result.publicKeyMaterial().length();
        }
        if (result.privateKeyMaterial() != null) {
            size += result.privateKeyMaterial().length();
        }
        return size;
    }

    private String computeFingerprint(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(data);
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new CryptoRotateException("INTERNAL_ERROR", "SHA-256 not available", e);
        }
    }

    private String computeParameterDigest(String family, Integer keySize, String curve, String templateVersion) {
        StringBuilder sb = new StringBuilder();
        sb.append(templateVersion).append("|");
        sb.append(family).append("|");
        if (keySize != null) {
            sb.append(keySize);
        }
        sb.append("|");
        if (curve != null) {
            sb.append(curve.toLowerCase());
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new CryptoRotateException("INTERNAL_ERROR", "SHA-256 not available", e);
        }
    }

    private String computeBatchDigest(String templateVersion, List<KeyResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append(templateVersion).append("|");
        for (KeyResult r : results) {
            sb.append(r.keyId()).append("|");
            if (r.parameterDigest() != null) {
                sb.append(r.parameterDigest());
            }
            if (r.publicKeyFingerprint() != null) {
                sb.append("|").append(r.publicKeyFingerprint());
            }
            sb.append(";");
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new CryptoRotateException("INTERNAL_ERROR", "SHA-256 not available", e);
        }
    }

    private String generateKeyId() {
        SecureRandom sr = getSecureRandom();
        byte[] bytes = new byte[8];
        sr.nextBytes(bytes);
        StringBuilder sb = new StringBuilder("key-");
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxTotalPemSize() {
        return MAX_TOTAL_PEM_SIZE;
    }

    /**
     * 随机源提供者接口（用于测试注入）。
     * 线程安全：实现需保证线程安全。
     */
    public interface RandomSourceProvider {
        SecureRandom getSecureRandom();
    }

    /**
     * 安全内存擦除接口（用于测试验证）。
     * 线程安全：实现需保证线程安全。
     */
    public interface SecureMemoryEraser {
        void erase(byte[] buffer);
    }
}
