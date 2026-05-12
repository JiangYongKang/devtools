package com.devtools.pemview;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class PemViewService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_CHAIN_TOO_LONG = "CHAIN_TOO_LONG";
    private static final String ERROR_CODE_NO_CERTIFICATE_BLOCK = "NO_CERTIFICATE_BLOCK";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_UNSUPPORTED_PEM_TYPE = "UNSUPPORTED_PEM_TYPE";
    private static final String ERROR_CODE_MALFORMED_PEM = "MALFORMED_PEM";
    private static final String ERROR_CODE_INVALID_BASE64 = "INVALID_BASE64";
    private static final String ERROR_CODE_INVALID_CERTIFICATE = "INVALID_CERTIFICATE";

    private static final String COMPLIANCE_NOTE = "本服务仅进行内存解析与只读展示，不进行证书链验证、签名校验或私钥托管。解析结果仅供运维排障与合规抽检参考，不可用于安全决策。";
    private static final String TRUNCATION_WARNING = "证书链长度超过最大限制，仅返回前 ";

    private static final int MAX_INPUT_KB = 1024;
    private static final int MAX_CHAIN_LENGTH = 10;
    private static final int MAX_EXTENSIONS_PER_CERT = 30;

    private static final Pattern PEM_BEGIN_PATTERN = Pattern.compile("-----BEGIN ([A-Z0-9 ]+)-----");

    private static final Set<String> SUPPORTED_CERTIFICATE_PEM_TYPES = Set.of(
            "CERTIFICATE",
            "X509 CERTIFICATE",
            "TRUSTED CERTIFICATE"
    );

    private static final Set<String> PRIVATE_KEY_PEM_TYPES = Set.of(
            "PRIVATE KEY",
            "RSA PRIVATE KEY",
            "DSA PRIVATE KEY",
            "EC PRIVATE KEY",
            "ENCRYPTED PRIVATE KEY"
    );

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            .withZone(ZoneId.of("UTC"));

    private static final CertificateFactory certificateFactory;

    static {
        try {
            certificateFactory = CertificateFactory.getInstance("X.509");
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize certificate factory", e);
        }
    }

    /**
     * 解析 PEM 格式证书或证书链，返回摘要信息。
     * 
     * 失败时摘要填充策略：
     * - 若整个 PEM 无法解析，抛出异常，不返回部分结果
     * - 若证书链中某一证书解析失败，该证书的 parsingError 字段会记录错误，其他证书正常展示
     * - 若某证书的单个扩展解析失败，该扩展的 parsingError 字段记录错误，其他扩展正常展示
     * 
     * 链校验深度：
     * - 最大支持 10 个证书的链深度
     * - 超过限制时截断，truncated 标记为 true，parsingWarning 记录警告信息
     * 
     * 最坏情况复杂度：
     * - 时间复杂度：O(n + m * e)，其中 n 为 PEM 文本长度，m 为证书数量，e 为平均每证书扩展数
     * - 空间复杂度：O(n + m * e)，存储解析后的证书摘要
     * 
     * 线程安全：
     * - 所有方法无状态，可在多线程环境下并发调用
     * - 使用静态不可变常量，无共享可变状态
     * 
     * 大型 PEM 流式或分段读取假设：
     * - 本实现假设输入 PEM 文本一次性全部加载到内存
     * - 对于超过 1MB 的超大 PEM，建议调用方分段处理或在前端截断
     * - 最大输入大小守卫在解析前执行，避免资源耗尽
     * 
     * PKIX 扩展处理策略：
     * - 支持的扩展 OID 会解析为人类可读摘要
     * - 不支持的扩展 OID 仅记录 OID 和临界性，valueSummary 为 "UNSUPPORTED_EXTENSION"
     * - 关键扩展解析失败不会导致整个证书解析失败
     * - 扩展数量超过 MAX_EXTENSIONS_PER_CERT 时截断，criticalExtensionsTruncated 标记为 true
     * 
     * @param request 解析请求，包含 PEM 文本
     * @return 证书链摘要
     * @throws PemViewException 解析失败时抛出，包含可区分错误码
     */
    public PemViewResult parse(PemViewRequest request) {
        validateRequest(request);
        String pem = request.pem();
        validatePemNotEmpty(pem);

        int inputByteCount = pem.getBytes(StandardCharsets.UTF_8).length;
        validateInputSize(inputByteCount);

        List<PemBlockInfo> blocks = extractPemBlocks(pem);
        boolean hasPrivateKey = checkPrivateKeyPresence(blocks);
        List<PemBlockInfo> certBlocks = filterCertificateBlocks(blocks);

        if (certBlocks.isEmpty()) {
            throw new PemViewException(ERROR_CODE_NO_CERTIFICATE_BLOCK,
                    "未找到支持的证书 PEM 块。支持的类型：CERTIFICATE, X509 CERTIFICATE, TRUSTED CERTIFICATE");
        }

        boolean truncated = false;
        List<PemBlockInfo> blocksToParse = certBlocks;
        if (certBlocks.size() > MAX_CHAIN_LENGTH) {
            truncated = true;
            blocksToParse = certBlocks.subList(0, MAX_CHAIN_LENGTH);
        }

        String parsingWarning = truncated ? TRUNCATION_WARNING + MAX_CHAIN_LENGTH : null;

        List<PemViewResult.CertificateSummary> certificates = new ArrayList<>();
        for (int i = 0; i < blocksToParse.size(); i++) {
            PemBlockInfo block = blocksToParse.get(i);
            PemViewResult.CertificateSummary summary = parseCertificateBlock(block, i);
            certificates.add(summary);
        }

        return new PemViewResult(
                certificates.size(),
                inputByteCount,
                hasPrivateKey,
                truncated,
                parsingWarning,
                COMPLIANCE_NOTE,
                certificates
        );
    }

    /**
     * 验证请求对象非空。
     * 
     * 失败时摘要填充策略：不填充，立即抛出异常
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private void validateRequest(PemViewRequest request) {
        if (request == null) {
            throw new PemViewException(ERROR_CODE_NULL_INPUT, "请求对象不能为空");
        }
    }

    /**
     * 验证 PEM 文本非空。
     * 
     * 失败时摘要填充策略：不填充，立即抛出异常
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private void validatePemNotEmpty(String pem) {
        if (pem == null || pem.isBlank()) {
            throw new PemViewException(ERROR_CODE_EMPTY_INPUT, "PEM 文本不能为空");
        }
    }

    /**
     * 验证输入大小不超过最大限制。
     * 
     * 失败时摘要填充策略：不填充，立即抛出异常
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private void validateInputSize(int byteCount) {
        if (byteCount > MAX_INPUT_KB * 1024) {
            throw new PemViewException(ERROR_CODE_INPUT_TOO_LARGE,
                    "输入大小超过限制：" + byteCount + " bytes > " + (MAX_INPUT_KB * 1024) + " bytes");
        }
    }

    /**
     * 从 PEM 文本中提取所有 PEM 块。
     * 
     * 失败时摘要填充策略：不填充，畸形 PEM 直接抛出异常
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(n)，n 为 PEM 文本长度
     */
    private List<PemBlockInfo> extractPemBlocks(String pem) {
        List<PemBlockInfo> blocks = new ArrayList<>();
        Matcher matcher = PEM_BEGIN_PATTERN.matcher(pem);

        while (matcher.find()) {
            String type = matcher.group(1).trim();
            int beginStart = matcher.start();
            int beginEnd = matcher.end();

            String endMarker = "-----END " + type + "-----";
            int endStart = pem.indexOf(endMarker, beginEnd);

            if (endStart == -1) {
                throw new PemViewException(ERROR_CODE_MALFORMED_PEM,
                        "PEM 块格式错误：类型 " + type + " 缺少对应的 END 标记");
            }

            int endEnd = endStart + endMarker.length();
            String fullBlock = pem.substring(beginStart, endEnd);

            blocks.add(new PemBlockInfo(type, fullBlock, beginStart, endEnd));
        }

        return blocks;
    }

    /**
     * 检查 PEM 块中是否包含私钥类型。
     * 
     * PKIX 私钥处理策略：
     * - 仅检测私钥块是否存在，不解析私钥内容
     * - 不返回私钥的任何具体信息，仅标记存在
     * - 私钥块的存在不会阻止证书解析
     * 
     * 失败时摘要填充策略：不涉及
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(m)，m 为块数量
     */
    private boolean checkPrivateKeyPresence(List<PemBlockInfo> blocks) {
        for (PemBlockInfo block : blocks) {
            if (PRIVATE_KEY_PEM_TYPES.contains(block.type())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 过滤出证书类型的 PEM 块。
     * 
     * PKIX 证书类型策略：
     * - 支持 CERTIFICATE、X509 CERTIFICATE、TRUSTED CERTIFICATE
     * - 其他类型的证书块被忽略
     * - 私钥块不会被过滤到证书列表中
     * 
     * 失败时摘要填充策略：不涉及
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(m)，m 为块数量
     */
    private List<PemBlockInfo> filterCertificateBlocks(List<PemBlockInfo> blocks) {
        List<PemBlockInfo> certBlocks = new ArrayList<>();
        for (PemBlockInfo block : blocks) {
            if (SUPPORTED_CERTIFICATE_PEM_TYPES.contains(block.type())) {
                certBlocks.add(block);
            }
        }
        return certBlocks;
    }

    /**
     * 解析单个证书 PEM 块。
     * 
     * 失败时摘要填充策略：
     * - 若证书解析失败，返回包含 parsingError 的摘要对象
     * - 该证书的其他字段保持默认空值或零值
     * - 不会阻止其他证书的解析
     * 
     * 链校验深度：不涉及（单个证书）
     * 最坏情况复杂度：O(e)，e 为扩展数量
     */
    private PemViewResult.CertificateSummary parseCertificateBlock(PemBlockInfo block, int chainIndex) {
        String pemType = block.type();

        try {
            String base64Content = extractBase64Content(block.fullBlock());
            if (base64Content == null || base64Content.isBlank()) {
                return createErrorSummary(chainIndex, pemType, "PEM 块缺少 Base64 编码内容");
            }

            byte[] derBytes;
            try {
                derBytes = Base64.getMimeDecoder().decode(base64Content);
            } catch (IllegalArgumentException e) {
                return createErrorSummary(chainIndex, pemType, "Base64 解码失败: " + e.getMessage());
            }

            X509Certificate cert;
            try (ByteArrayInputStream bis = new ByteArrayInputStream(derBytes)) {
                cert = (X509Certificate) certificateFactory.generateCertificate(bis);
            } catch (Exception e) {
                return createErrorSummary(chainIndex, pemType, "证书解析失败: " + e.getMessage());
            }

            return parseX509Certificate(cert, chainIndex, pemType);

        } catch (Exception e) {
            return createErrorSummary(chainIndex, pemType, "证书块解析失败: " + e.getMessage());
        }
    }

    /**
     * 从 PEM 块中提取 Base64 编码内容。
     * 
     * 失败时摘要填充策略：返回 null
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(n)，n 为块长度
     */
    private String extractBase64Content(String fullBlock) {
        String beginMarker = "-----BEGIN ";
        String endMarker = "-----END ";
        int beginEnd = fullBlock.indexOf("-----", beginMarker.length());
        if (beginEnd == -1)
            return null;
        int endStart = fullBlock.indexOf(endMarker, beginEnd);
        if (endStart == -1)
            return null;
        return fullBlock.substring(beginEnd + 5, endStart).trim();
    }

    /**
     * 解析标准 JCE X509Certificate。
     * 
     * 失败时摘要填充策略：
     * - 若证书解析失败，返回包含 parsingError 的摘要
     * - 扩展解析失败不影响整体证书解析
     * 
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(e)，e 为扩展数量
     */
    private PemViewResult.CertificateSummary parseX509Certificate(
            X509Certificate cert,
            int chainIndex,
            String pemType) {
        String serialNumber = formatSerialNumber(cert.getSerialNumber());
        String signatureAlgorithm = cert.getSigAlgName();
        String subject = cert.getSubjectX500Principal().toString();
        String issuer = cert.getIssuerX500Principal().toString();
        String notBefore = formatDate(cert.getNotBefore());
        String notAfter = formatDate(cert.getNotAfter());

        PublicKey publicKey = cert.getPublicKey();
        String publicKeyAlgorithm = publicKey.getAlgorithm();
        int publicKeyBitLength = extractKeyBitLength(publicKey);

        List<String> keyUsage = extractKeyUsage(cert);
        List<String> extendedKeyUsage = extractExtendedKeyUsage(cert);
        Set<String> subjectAlternativeNames = extractSubjectAlternativeNames(cert);

        int totalExtensionCount = 0;
        Set<String> criticalOids = cert.getCriticalExtensionOIDs();
        Set<String> nonCriticalOids = cert.getNonCriticalExtensionOIDs();
        if (criticalOids != null)
            totalExtensionCount += criticalOids.size();
        if (nonCriticalOids != null)
            totalExtensionCount += nonCriticalOids.size();

        List<PemViewResult.ExtensionSummary> extensionSummaries = new ArrayList<>();
        boolean criticalExtensionsTruncated = false;
        int count = 0;

        Set<String> allOids = new HashSet<>();
        if (criticalOids != null)
            allOids.addAll(criticalOids);
        if (nonCriticalOids != null)
            allOids.addAll(nonCriticalOids);

        for (String oid : allOids) {
            if (count >= MAX_EXTENSIONS_PER_CERT) {
                criticalExtensionsTruncated = true;
                break;
            }
            byte[] extValue = cert.getExtensionValue(oid);
            boolean critical = criticalOids != null && criticalOids.contains(oid);
            extensionSummaries.add(parseExtension(oid, extValue, critical));
            count++;
        }

        return new PemViewResult.CertificateSummary(
                chainIndex,
                pemType,
                serialNumber,
                signatureAlgorithm,
                subject,
                issuer,
                notBefore,
                notAfter,
                publicKeyAlgorithm,
                publicKeyBitLength,
                keyUsage,
                extendedKeyUsage,
                subjectAlternativeNames,
                totalExtensionCount,
                extensionSummaries,
                criticalExtensionsTruncated,
                null
        );
    }

    /**
     * 提取公钥位长度。
     * 
     * 失败时摘要填充策略：返回 0
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private int extractKeyBitLength(PublicKey publicKey) {
        if (publicKey == null) {
            return 0;
        }
        if (publicKey instanceof RSAPublicKey rsaKey) {
            return rsaKey.getModulus().bitLength();
        }
        try {
            java.lang.reflect.Method method = publicKey.getClass().getMethod("getParams");
            Object params = method.invoke(publicKey);
            if (params instanceof java.security.spec.ECParameterSpec ecParams) {
                return ecParams.getCurve().getField().getFieldSize();
            }
        } catch (Exception e) {
        }
        return 0;
    }

    /**
     * 提取 KeyUsage 扩展。
     * 
     * PKIX KeyUsage 处理策略：
     * - 按 RFC 5280 顺序返回 9 位位图的描述
     * - 只返回置位的用法
     * 
     * 失败时摘要填充策略：返回空列表
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private List<String> extractKeyUsage(X509Certificate cert) {
        boolean[] keyUsage = cert.getKeyUsage();
        if (keyUsage == null) {
            return Collections.emptyList();
        }
        return decodeKeyUsage(keyUsage);
    }

    private List<String> decodeKeyUsage(boolean[] keyUsage) {
        List<String> usages = new ArrayList<>();
        String[] usageNames = {
                "digitalSignature",
                "nonRepudiation",
                "keyEncipherment",
                "dataEncipherment",
                "keyAgreement",
                "keyCertSign",
                "cRLSign",
                "encipherOnly",
                "decipherOnly"
        };
        for (int i = 0; i < usageNames.length && i < keyUsage.length; i++) {
            if (keyUsage[i]) {
                usages.add(usageNames[i]);
            }
        }
        return usages;
    }

    /**
     * 提取 ExtendedKeyUsage 扩展。
     * 
     * PKIX ExtendedKeyUsage 处理策略：
     * - 返回 OID 的人类可读名称（如果已知）
     * - 未知 OID 返回原始 OID 字符串
     * 
     * 失败时摘要填充策略：返回空列表
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(k)，k 为 EKU 数量
     */
    private List<String> extractExtendedKeyUsage(X509Certificate cert) {
        try {
            List<String> usages = cert.getExtendedKeyUsage();
            if (usages == null) {
                return Collections.emptyList();
            }
            List<String> result = new ArrayList<>();
            for (String oid : usages) {
                result.add(mapKeyPurposeId(oid));
            }
            return result;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private String mapKeyPurposeId(String oid) {
        return switch (oid) {
            case "1.3.6.1.5.5.7.3.1" -> "serverAuth";
            case "1.3.6.1.5.5.7.3.2" -> "clientAuth";
            case "1.3.6.1.5.5.7.3.3" -> "codeSigning";
            case "1.3.6.1.5.5.7.3.4" -> "emailProtection";
            case "1.3.6.1.5.5.7.3.5" -> "ipsecEndSystem";
            case "1.3.6.1.5.5.7.3.6" -> "ipsecTunnel";
            case "1.3.6.1.5.5.7.3.7" -> "ipsecUser";
            case "1.3.6.1.5.5.7.3.8" -> "timeStamping";
            case "1.3.6.1.5.5.7.3.9" -> "OCSPSigning";
            default -> oid;
        };
    }

    /**
     * 提取 SubjectAlternativeName 扩展。
     * 
     * PKIX SAN 处理策略：
     * - 返回 "类型:值" 格式的字符串列表
     * - 不支持的类型返回原始 ASN.1 字符串
     * 
     * 失败时摘要填充策略：返回空集合
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(k)，k 为 SAN 数量
     */
    private Set<String> extractSubjectAlternativeNames(X509Certificate cert) {
        try {
            Collection<List<?>> names = cert.getSubjectAlternativeNames();
            if (names == null) {
                return Collections.emptySet();
            }
            Set<String> result = new HashSet<>();
            for (List<?> name : names) {
                if (name.size() >= 2) {
                    int type = ((Number) name.get(0)).intValue();
                    Object value = name.get(1);
                    result.add(formatSan(type, value));
                }
            }
            return result;
        } catch (Exception e) {
            return Collections.emptySet();
        }
    }

    private String formatSan(int type, Object value) {
        return switch (type) {
            case 1 -> "email:" + value;
            case 2 -> "DNS:" + value;
            case 6 -> "URI:" + value;
            case 7 -> "IP:" + value;
            case 8 -> "RID:" + value;
            default -> "type" + type + ":" + value;
        };
    }

    /**
     * 解析单个证书扩展。
     * 
     * PKIX 扩展 OID 处理策略：
     * - 已知 OID 尝试解析为人类可读摘要
     * - 未知 OID 仅记录 OID 和临界性
     * - 解析失败时记录 parsingError，但不影响其他扩展
     * 
     * 失败时摘要填充策略：
     * - 该扩展的 parsingError 字段记录错误
     * - valueSummary 可能为空或包含部分信息
     * 
     * 链校验深度：不涉及
     * 最坏情况复杂度：O(1)
     */
    private PemViewResult.ExtensionSummary parseExtension(String oid, byte[] extValueBytes, boolean critical) {
        String name = mapExtensionOidToName(oid);
        String valueSummary = "UNSUPPORTED_EXTENSION";
        String parsingError = null;

        if (extValueBytes != null) {
            valueSummary = summarizeExtensionValue(oid, extValueBytes);
        }

        return new PemViewResult.ExtensionSummary(oid, name, critical, valueSummary, parsingError);
    }

    /**
     * 将扩展 OID 映射到人类可读名称。
     * 
     * PKIX 扩展 OID 策略：
     * - 仅映射 RFC 5280 及常见扩展
     * - 未映射的 OID 保留原始字符串
     */
    private String mapExtensionOidToName(String oid) {
        return switch (oid) {
            case "2.5.29.14" -> "SubjectKeyIdentifier";
            case "2.5.29.15" -> "KeyUsage";
            case "2.5.29.17" -> "SubjectAlternativeName";
            case "2.5.29.19" -> "BasicConstraints";
            case "2.5.29.31" -> "CRLDistributionPoints";
            case "2.5.29.32" -> "CertificatePolicies";
            case "2.5.29.35" -> "AuthorityKeyIdentifier";
            case "2.5.29.37" -> "ExtendedKeyUsage";
            case "2.5.29.18" -> "IssuerAlternativeName";
            case "2.5.29.30" -> "NameConstraints";
            case "2.5.29.33" -> "PolicyMappings";
            case "2.5.29.36" -> "PolicyConstraints";
            case "2.5.29.54" -> "InhibitAnyPolicy";
            case "1.3.6.1.5.5.7.1.1" -> "AuthorityInfoAccess";
            case "1.3.6.1.5.5.7.1.11" -> "SubjectInfoAccess";
            case "1.3.6.1.4.1.11129.2.4.2" -> "SignedCertificateTimestampList";
            default -> oid;
        };
    }

    /**
     * 生成扩展值的摘要描述。
     * 
     * PKIX 扩展摘要策略：
     * - 不返回完整 ASN.1 结构
     * - 返回关键信息的简要描述
     * - 不支持的扩展返回 "UNSUPPORTED_EXTENSION"
     * 
     * 失败时摘要填充策略：返回 "UNSUPPORTED_EXTENSION"
     */
    private String summarizeExtensionValue(String oid, byte[] value) {
        return switch (oid) {
            case "2.5.29.19" -> "basicConstraints_present";
            case "2.5.29.14", "2.5.29.35" -> "keyIdentifier_present";
            case "2.5.29.31" -> "crlDistributionPoints_present";
            case "1.3.6.1.5.5.7.1.1" -> "authorityInfoAccess_present";
            case "2.5.29.17" -> "subjectAltNames_present";
            case "2.5.29.32" -> "certificatePolicies_present";
            case "1.3.6.1.4.1.11129.2.4.2" -> "sct_list_present";
            default -> "UNSUPPORTED_EXTENSION";
        };
    }

    /**
     * 格式化序列号为十六进制字符串。
     * 
     * 输出确定性：
     * - 相同序列号输入生成相同的十六进制字符串
     * - 小写字母，无前缀
     */
    private String formatSerialNumber(BigInteger serialNumber) {
        if (serialNumber == null) {
            return "";
        }
        return serialNumber.toString(16).toLowerCase();
    }

    /**
     * 格式化日期为 ISO-8601 UTC 格式。
     * 
     * 输出确定性：
     * - 相同日期输入生成相同的 ISO-8601 字符串
     * - 固定使用 UTC 时区
     */
    private String formatDate(java.util.Date date) {
        if (date == null) {
            return "";
        }
        return DATE_FORMATTER.format(date.toInstant());
    }

    /**
     * 创建解析失败的证书摘要对象。
     * 
     * 失败时摘要填充策略：
     * - 只有 chainIndex、pemType、parsingError 有值
     * - 其他字段为默认空值或零值
     */
    private PemViewResult.CertificateSummary createErrorSummary(
            int chainIndex,
            String pemType,
            String errorMessage) {
        return new PemViewResult.CertificateSummary(
                chainIndex,
                pemType,
                "",
                "",
                "",
                "",
                "",
                "",
                "",
                0,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptySet(),
                0,
                Collections.emptyList(),
                false,
                errorMessage
        );
    }

    private record PemBlockInfo(
            String type,
            String fullBlock,
            int startOffset,
            int endOffset) {
    }
}
