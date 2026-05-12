package com.devtools.symcrypt;

import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
public class SymCryptService {

    private static final int MAX_PLAINTEXT_BYTES = 1024;
    private static final int MAX_CIPHERTEXT_BYTES = 2048;

    private static final String ERROR_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_INVALID_ALGORITHM = "INVALID_ALGORITHM";
    private static final String ERROR_INVALID_PADDING = "INVALID_PADDING";
    private static final String ERROR_INVALID_ENCODING = "INVALID_ENCODING";
    private static final String ERROR_INVALID_KEY_LENGTH = "INVALID_KEY_LENGTH";
    private static final String ERROR_INVALID_IV_LENGTH = "INVALID_IV_LENGTH";
    private static final String ERROR_INVALID_HEX = "INVALID_HEX";
    private static final String ERROR_INVALID_BASE64 = "INVALID_BASE64";
    private static final String ERROR_DECRYPT_FAILED = "DECRYPT_FAILED";

    /**
     * 加密方法。
     *
     * <p>IV 要求：
     * <ul>
     *   <li>AES-CBC：必须提供 16 字节 IV</li>
     *   <li>AES-ECB：忽略 IV，可传 null</li>
     *   <li>DES-CBC：必须提供 8 字节 IV</li>
     *   <li>DES-ECB：忽略 IV</li>
     *   <li>DESede-CBC：必须提供 8 字节 IV</li>
     *   <li>DESede-ECB：忽略 IV</li>
     * </ul>
     *
     * <p>认证模式：本服务不支持 GCM 等带认证的模式，仅支持 CBC/ECB。
     *
     * <p>失败是否恒定时间：否，参数校验失败立即返回；密码学操作失败由 JCA 决定。
     *
     * <p>最坏情况复杂度：O(n)，n 为明文长度，主要为字节拷贝与变换。
     *
     * <p>线程安全：方法无状态，线程安全。
     *
     * <p>引擎实例复用：每次调用新建 Cipher 实例，不复用。
     *
     * @param request 加密请求
     * @return 加密结果
     * @throws SymCryptException 校验失败或加密失败
     */
    public SymCryptResult encrypt(SymCryptEncryptRequest request) {
        if (request == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Request cannot be null");
        }
        if (request.plaintext() == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Plaintext cannot be null");
        }
        if (request.keyHex() == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Key cannot be null");
        }
        if (request.plaintext().isEmpty()) {
            throw new SymCryptException(ERROR_EMPTY_INPUT, "Plaintext cannot be empty");
        }

        SymCryptAlgorithm algorithm = request.algorithm() != null ? request.algorithm() : SymCryptAlgorithm.AES;
        SymCryptMode mode = request.mode() != null ? request.mode() : SymCryptMode.CBC;
        SymCryptPadding padding = request.padding() != null ? request.padding() : SymCryptPadding.PKCS5;
        SymCryptEncoding encoding = request.encoding() != null ? request.encoding() : SymCryptEncoding.Base64;

        byte[] keyBytes = parseHex(request.keyHex(), "Key");
        validateKeyLength(algorithm, keyBytes.length);

        byte[] ivBytes = null;
        if (mode == SymCryptMode.CBC) {
            if (request.ivHex() == null) {
                throw new SymCryptException(ERROR_NULL_INPUT, "IV is required for CBC mode");
            }
            ivBytes = parseHex(request.ivHex(), "IV");
            validateIvLength(algorithm, ivBytes.length);
        }

        byte[] plaintextBytes = request.plaintext().getBytes(StandardCharsets.UTF_8);
        if (plaintextBytes.length > MAX_PLAINTEXT_BYTES) {
            throw new SymCryptException(ERROR_INPUT_TOO_LARGE,
                    "Plaintext exceeds limit: " + MAX_PLAINTEXT_BYTES + " bytes");
        }

        if (padding == SymCryptPadding.NoPadding && plaintextBytes.length % getBlockSize(algorithm) != 0) {
            throw new SymCryptException(ERROR_INVALID_PADDING,
                    "NoPadding requires plaintext length to be multiple of block size (" + getBlockSize(algorithm) + ")");
        }

        String transformation = buildTransformation(algorithm, mode, padding);

        try {
            Cipher cipher = Cipher.getInstance(transformation);
            SecretKeySpec keySpec = new SecretKeySpec(keyBytes, algorithm.name());

            if (mode == SymCryptMode.CBC) {
                IvParameterSpec ivSpec = new IvParameterSpec(ivBytes);
                cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec);
            } else {
                cipher.init(Cipher.ENCRYPT_MODE, keySpec);
            }

            byte[] ciphertextBytes = cipher.doFinal(plaintextBytes);
            String output = encodeBytes(ciphertextBytes, encoding);

            return new SymCryptResult(
                    output,
                    algorithm,
                    mode,
                    padding,
                    encoding,
                    plaintextBytes.length,
                    ciphertextBytes.length
            );
        } catch (Exception e) {
            throw new SymCryptException("ENCRYPT_FAILED", "Encryption failed: " + e.getMessage(), e);
        }
    }

    /**
     * 解密方法。
     *
     * <p>IV 要求：与加密时使用的 IV 完全相同。
     *
     * <p>认证模式：本服务不支持 GCM 等带认证的模式。
     *
     * <p>失败是否恒定时间：否，参数校验失败立即返回；解密填充失败由 JCA 决定。
     *
     * <p>最坏情况复杂度：O(n)，n 为密文长度。
     *
     * <p>线程安全：方法无状态，线程安全。
     *
     * <p>引擎实例复用：每次调用新建 Cipher 实例，不复用。
     *
     * @param request 解密请求
     * @return 解密结果
     * @throws SymCryptException 校验失败或解密失败
     */
    public SymCryptResult decrypt(SymCryptDecryptRequest request) {
        if (request == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Request cannot be null");
        }
        if (request.ciphertext() == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Ciphertext cannot be null");
        }
        if (request.keyHex() == null) {
            throw new SymCryptException(ERROR_NULL_INPUT, "Key cannot be null");
        }
        if (request.ciphertext().isEmpty()) {
            throw new SymCryptException(ERROR_EMPTY_INPUT, "Ciphertext cannot be empty");
        }

        SymCryptAlgorithm algorithm = request.algorithm() != null ? request.algorithm() : SymCryptAlgorithm.AES;
        SymCryptMode mode = request.mode() != null ? request.mode() : SymCryptMode.CBC;
        SymCryptPadding padding = request.padding() != null ? request.padding() : SymCryptPadding.PKCS5;
        SymCryptEncoding encoding = request.encoding() != null ? request.encoding() : SymCryptEncoding.Base64;

        byte[] keyBytes = parseHex(request.keyHex(), "Key");
        validateKeyLength(algorithm, keyBytes.length);

        byte[] ivBytes = null;
        if (mode == SymCryptMode.CBC) {
            if (request.ivHex() == null) {
                throw new SymCryptException(ERROR_NULL_INPUT, "IV is required for CBC mode");
            }
            ivBytes = parseHex(request.ivHex(), "IV");
            validateIvLength(algorithm, ivBytes.length);
        }

        byte[] ciphertextBytes = decodeString(request.ciphertext(), encoding);
        if (ciphertextBytes.length > MAX_CIPHERTEXT_BYTES) {
            throw new SymCryptException(ERROR_INPUT_TOO_LARGE,
                    "Ciphertext exceeds limit: " + MAX_CIPHERTEXT_BYTES + " bytes");
        }

        if (padding == SymCryptPadding.NoPadding && ciphertextBytes.length % getBlockSize(algorithm) != 0) {
            throw new SymCryptException(ERROR_INVALID_PADDING,
                    "NoPadding requires ciphertext length to be multiple of block size (" + getBlockSize(algorithm) + ")");
        }

        String transformation = buildTransformation(algorithm, mode, padding);

        try {
            Cipher cipher = Cipher.getInstance(transformation);
            SecretKeySpec keySpec = new SecretKeySpec(keyBytes, algorithm.name());

            if (mode == SymCryptMode.CBC) {
                IvParameterSpec ivSpec = new IvParameterSpec(ivBytes);
                cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec);
            } else {
                cipher.init(Cipher.DECRYPT_MODE, keySpec);
            }

            byte[] plaintextBytes = cipher.doFinal(ciphertextBytes);
            String output = new String(plaintextBytes, StandardCharsets.UTF_8);

            return new SymCryptResult(
                    output,
                    algorithm,
                    mode,
                    padding,
                    encoding,
                    ciphertextBytes.length,
                    plaintextBytes.length
            );
        } catch (javax.crypto.BadPaddingException e) {
            throw new SymCryptException(ERROR_DECRYPT_FAILED,
                    "Decryption failed: invalid padding or incorrect key/IV", e);
        } catch (Exception e) {
            throw new SymCryptException(ERROR_DECRYPT_FAILED,
                    "Decryption failed: " + e.getMessage(), e);
        }
    }

    /**
     * 解析十六进制字符串为字节数组。
     *
     * @param hex 十六进制字符串
     * @param fieldName 字段名，用于错误信息
     * @return 字节数组
     * @throws SymCryptException 解析失败
     */
    private byte[] parseHex(String hex, String fieldName) {
        if (hex.length() % 2 != 0) {
            throw new SymCryptException(ERROR_INVALID_HEX, fieldName + " must have even length");
        }
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < hex.length(); i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new SymCryptException(ERROR_INVALID_HEX, fieldName + " contains invalid hex characters");
            }
            bytes[i / 2] = (byte) ((hi << 4) | lo);
        }
        return bytes;
    }

    /**
     * 校验密钥长度。
     *
     * @param algorithm 算法
     * @param keyLength 密钥字节长度
     * @throws SymCryptException 长度非法
     */
    private void validateKeyLength(SymCryptAlgorithm algorithm, int keyLength) {
        switch (algorithm) {
            case AES:
                if (keyLength != 16 && keyLength != 24 && keyLength != 32) {
                    throw new SymCryptException(ERROR_INVALID_KEY_LENGTH,
                            "AES key must be 16/24/32 bytes, got " + keyLength);
                }
                break;
            case DES:
                if (keyLength != 8) {
                    throw new SymCryptException(ERROR_INVALID_KEY_LENGTH,
                            "DES key must be 8 bytes, got " + keyLength);
                }
                break;
            case DESede:
                if (keyLength != 16 && keyLength != 24) {
                    throw new SymCryptException(ERROR_INVALID_KEY_LENGTH,
                            "DESede key must be 16/24 bytes, got " + keyLength);
                }
                break;
            default:
                throw new SymCryptException(ERROR_INVALID_ALGORITHM,
                        "Unsupported algorithm: " + algorithm);
        }
    }

    /**
     * 校验 IV 长度。
     *
     * @param algorithm 算法
     * @param ivLength IV 字节长度
     * @throws SymCryptException 长度非法
     */
    private void validateIvLength(SymCryptAlgorithm algorithm, int ivLength) {
        int blockSize = getBlockSize(algorithm);
        if (ivLength != blockSize) {
            throw new SymCryptException(ERROR_INVALID_IV_LENGTH,
                    "IV must be " + blockSize + " bytes for " + algorithm + ", got " + ivLength);
        }
    }

    /**
     * 获取算法的块大小。
     *
     * @param algorithm 算法
     * @return 块大小（字节）
     */
    private int getBlockSize(SymCryptAlgorithm algorithm) {
        return switch (algorithm) {
            case AES -> 16;
            case DES, DESede -> 8;
        };
    }

    /**
     * 构建 JCA 转换字符串。
     *
     * @param algorithm 算法
     * @param mode 模式
     * @param padding 填充
     * @return 转换字符串，如 "AES/CBC/PKCS5Padding"
     */
    private String buildTransformation(SymCryptAlgorithm algorithm, SymCryptMode mode, SymCryptPadding padding) {
        String algoName = algorithm.name();
        String modeName = mode.name();
        String paddingName = padding == SymCryptPadding.PKCS5 ? "PKCS5Padding" : "NoPadding";
        return algoName + "/" + modeName + "/" + paddingName;
    }

    /**
     * 按编码输出字节数组。
     *
     * @param bytes 原始字节
     * @param encoding 编码类型
     * @return 编码后的字符串
     */
    private String encodeBytes(byte[] bytes, SymCryptEncoding encoding) {
        switch (encoding) {
            case Base64:
                return Base64.getEncoder().encodeToString(bytes);
            case Hex:
                return bytesToHex(bytes);
            default:
                throw new SymCryptException(ERROR_INVALID_ENCODING,
                        "Unsupported encoding: " + encoding);
        }
    }

    /**
     * 按编码解码字符串为字节数组。
     *
     * @param encoded 编码后的字符串
     * @param encoding 编码类型
     * @return 原始字节
     * @throws SymCryptException 解码失败
     */
    private byte[] decodeString(String encoded, SymCryptEncoding encoding) {
        switch (encoding) {
            case Base64:
                try {
                    return Base64.getDecoder().decode(encoded);
                } catch (IllegalArgumentException e) {
                    throw new SymCryptException(ERROR_INVALID_BASE64, "Invalid Base64 input");
                }
            case Hex:
                return parseHex(encoded, "Ciphertext");
            default:
                throw new SymCryptException(ERROR_INVALID_ENCODING,
                        "Unsupported encoding: " + encoding);
        }
    }

    /**
     * 字节数组转十六进制字符串（小写）。
     *
     * @param bytes 字节数组
     * @return 十六进制字符串
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    public static int getMaxPlaintextBytes() {
        return MAX_PLAINTEXT_BYTES;
    }

    public static int getMaxCiphertextBytes() {
        return MAX_CIPHERTEXT_BYTES;
    }
}
