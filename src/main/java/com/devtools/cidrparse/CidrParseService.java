package com.devtools.cidrparse;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class CidrParseService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_CIDR = "EMPTY_CIDR";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_FORMAT";
    private static final String ERROR_CODE_INVALID_ADDRESS_OCTET = "INVALID_ADDRESS_OCTET";
    private static final String ERROR_CODE_INVALID_PREFIX = "INVALID_PREFIX";
    private static final String ERROR_CODE_HOST_BITS_NON_ZERO = "HOST_BITS_NON_ZERO";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_ENUMERATE_TOO_LARGE = "ENUMERATE_TOO_LARGE";

    private static final int MIN_PREFIX = 0;
    private static final int MAX_PREFIX = 32;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_ENUMERATE_COUNT = 65536;
    private static final int MAX_ENUMERATE_PREFIX = 16;
    private static final long UNSIGNED_INT_MASK = 0xFFFFFFFFL;

    /**
     * 解析单个CIDR。
     * 主机位检查：若主机位非零且不是/32，抛出 HOST_BITS_NON_ZERO。
     * 总数计算溢出守卫：IPv4 最大总数为 2^32=4294967296，用 long 存储可容纳，无溢出风险。
     * 最坏情况复杂度：O(1) 单次解析；若请求枚举且前缀<=16，O(2^(32-prefix)) 生成列表，但受 MAX_ENUMERATE_COUNT 守卫。
     * 线程安全：无状态服务，线程安全。
     * 与任务024语义差异：本服务强制要求网络地址形式（主机位为零），而非像024那样可接受任意主机地址推算。
     */
    public CidrParseResult parse(CidrParseRequest request) {
        if (request == null) {
            throw new CidrParseException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.cidr() == null) {
            throw new CidrParseException(ERROR_CODE_NULL_INPUT, "CIDR cannot be null", "cidr");
        }
        if (request.cidr().isBlank()) {
            throw new CidrParseException(ERROR_CODE_EMPTY_CIDR, "CIDR cannot be blank", "cidr");
        }

        String cidr = request.cidr().trim();
        int slashIndex = cidr.indexOf('/');
        if (slashIndex < 0) {
            throw new CidrParseException(ERROR_CODE_INVALID_FORMAT,
                    "CIDR must contain '/' separator", "format");
        }

        String addressPart = cidr.substring(0, slashIndex).trim();
        String prefixPart = cidr.substring(slashIndex + 1).trim();

        if (addressPart.isEmpty()) {
            throw new CidrParseException(ERROR_CODE_INVALID_FORMAT,
                    "Address part cannot be empty", "address");
        }
        if (prefixPart.isEmpty()) {
            throw new CidrParseException(ERROR_CODE_INVALID_FORMAT,
                    "Prefix part cannot be empty", "prefix");
        }

        int addressInt = parseIpAddress(addressPart);
        int prefix = parsePrefix(prefixPart);

        int netmaskInt = prefixToNetmask(prefix);
        int wildcardInt = ~netmaskInt;
        int networkInt = addressInt & netmaskInt;

        boolean hostBitsNonZero = (addressInt & wildcardInt) != 0;
        if (hostBitsNonZero && prefix < MAX_PREFIX) {
            throw new CidrParseException(ERROR_CODE_HOST_BITS_NON_ZERO,
                    "Host bits must be zero for prefix " + prefix + ". " +
                    "Normalized network address: " + intToIp(networkInt) + "/" + prefix,
                    "address");
        }

        int broadcastInt = networkInt | wildcardInt;
        int firstUsableInt;
        int lastUsableInt;
        long totalAddresses;
        long usableHostCount;
        boolean isSingleHost = (prefix == MAX_PREFIX);
        boolean isNetworkAddress = true;

        if (isSingleHost) {
            totalAddresses = 1L;
            usableHostCount = 1L;
            firstUsableInt = networkInt;
            lastUsableInt = networkInt;
        } else if (prefix == MAX_PREFIX - 1) {
            totalAddresses = 2L;
            usableHostCount = 2L;
            firstUsableInt = networkInt;
            lastUsableInt = broadcastInt;
        } else if (prefix == MIN_PREFIX) {
            totalAddresses = 1L << MAX_PREFIX;
            usableHostCount = totalAddresses - 2;
            firstUsableInt = networkInt + 1;
            lastUsableInt = broadcastInt - 1;
        } else {
            int hostBits = MAX_PREFIX - prefix;
            if (hostBits >= 32) {
                totalAddresses = UNSIGNED_INT_MASK + 1;
            } else {
                totalAddresses = 1L << hostBits;
            }
            usableHostCount = totalAddresses - 2;
            firstUsableInt = networkInt + 1;
            lastUsableInt = broadcastInt - 1;
        }

        String networkAddress = intToIp(networkInt);
        String broadcastAddress = intToIp(broadcastInt);
        String firstUsableHost = intToIp(firstUsableInt);
        String lastUsableHost = intToIp(lastUsableInt);
        String netmask = intToIp(netmaskInt);
        String wildcardMask = intToIp(wildcardInt);
        String normalizedCidr = networkAddress + "/" + prefix;

        List<String> enumeratedRange = null;
        if (Boolean.TRUE.equals(request.enumerateRange())) {
            enumeratedRange = buildEnumeratedRange(networkInt, broadcastInt, prefix);
        }

        return new CidrParseResult(
                request.cidr(),
                networkAddress,
                broadcastAddress,
                firstUsableHost,
                lastUsableHost,
                netmask,
                wildcardMask,
                prefix,
                totalAddresses,
                usableHostCount,
                isSingleHost,
                isNetworkAddress,
                normalizedCidr,
                enumeratedRange
        );
    }

    /**
     * 批量解析CIDR。
     * 主机位检查：委托 parse() 方法。
     * 总数计算溢出守卫：委托 parse() 方法。
     * 最坏情况复杂度：O(N) 其中 N 为批次数；每项复杂度同单次解析。
     * 线程安全：无状态服务，线程安全。
     * 与任务024语义差异：本服务保持输入顺序，批量处理策略（failFast/failAll）与024类似。
     */
    public CidrBatchParseResult batchParse(CidrBatchParseRequest request) {
        if (request == null || request.items() == null) {
            throw new CidrParseException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<CidrParseRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new CidrParseException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")");
        }

        boolean failFast = Boolean.TRUE.equals(request.failFast());
        List<CidrBatchParseResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            CidrParseRequest item = items.get(i);
            try {
                CidrParseResult result = parse(item);
                results.add(new CidrBatchParseResult.BatchResultItem(i, true, result, null, null, null));
                successCount++;
            } catch (CidrParseException e) {
                results.add(new CidrBatchParseResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage(), e.getComponent()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new CidrBatchParseResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    /**
     * 解析IP地址。
     * 主机位检查：不涉及主机位。
     * 总数计算溢出守卫：不涉及总数。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private int parseIpAddress(String address) {
        String[] octets = address.split("\\.", -1);
        if (octets.length != 4) {
            throw new CidrParseException(ERROR_CODE_INVALID_FORMAT,
                    "Address must have exactly 4 octets, got " + octets.length, "address");
        }

        int result = 0;
        for (int i = 0; i < 4; i++) {
            String octetStr = octets[i];
            if (octetStr.isEmpty()) {
                throw new CidrParseException(ERROR_CODE_INVALID_ADDRESS_OCTET,
                        "Octet " + (i + 1) + " cannot be empty", "octet" + (i + 1));
            }

            int octet;
            try {
                if (octetStr.length() > 1 && octetStr.charAt(0) == '0') {
                    if (octetStr.length() > 3) {
                        throw new CidrParseException(ERROR_CODE_INVALID_ADDRESS_OCTET,
                                "Octet " + (i + 1) + " has invalid leading zeros: " + octetStr, "octet" + (i + 1));
                    }
                    for (char c : octetStr.toCharArray()) {
                        if (c < '0' || c > '9') {
                            throw new CidrParseException(ERROR_CODE_INVALID_ADDRESS_OCTET,
                                    "Octet " + (i + 1) + " has invalid character: " + octetStr, "octet" + (i + 1));
                        }
                    }
                }
                octet = Integer.parseInt(octetStr);
            } catch (NumberFormatException e) {
                throw new CidrParseException(ERROR_CODE_INVALID_ADDRESS_OCTET,
                        "Octet " + (i + 1) + " is not a valid integer: " + octetStr, "octet" + (i + 1));
            }

            if (octet < 0 || octet > 255) {
                throw new CidrParseException(ERROR_CODE_INVALID_ADDRESS_OCTET,
                        "Octet " + (i + 1) + " must be 0-255, got " + octet, "octet" + (i + 1));
            }

            result = (result << 8) | octet;
        }
        return result;
    }

    /**
     * 解析前缀长度。
     * 主机位检查：不涉及主机位。
     * 总数计算溢出守卫：不涉及总数。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private int parsePrefix(String prefixStr) {
        int prefix;
        try {
            prefix = Integer.parseInt(prefixStr);
        } catch (NumberFormatException e) {
            throw new CidrParseException(ERROR_CODE_INVALID_PREFIX,
                    "Prefix is not a valid integer: " + prefixStr, "prefix");
        }

        if (prefix < MIN_PREFIX || prefix > MAX_PREFIX) {
            throw new CidrParseException(ERROR_CODE_INVALID_PREFIX,
                    "Prefix must be " + MIN_PREFIX + "-" + MAX_PREFIX + ", got " + prefix, "prefix");
        }
        return prefix;
    }

    /**
     * 前缀转子网掩码。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private int prefixToNetmask(int prefix) {
        if (prefix == 0) {
            return 0;
        }
        return (int) (0xFFFFFFFFL << (MAX_PREFIX - prefix));
    }

    /**
     * int 转 IP 地址字符串。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private String intToIp(int ipInt) {
        return ((ipInt >> 24) & 0xFF) + "." +
               ((ipInt >> 16) & 0xFF) + "." +
               ((ipInt >> 8) & 0xFF) + "." +
               (ipInt & 0xFF);
    }

    /**
     * 构建可枚举范围列表。
     * 主机位检查：不涉及。
     * 总数计算溢出守卫：先检查前缀和总数，不超过 MAX_ENUMERATE_COUNT。
     * 最坏情况复杂度：O(2^(32-prefix))，但受 MAX_ENUMERATE_COUNT 守卫限制为 O(65536)。
     * 线程安全：无状态，线程安全。
     */
    private List<String> buildEnumeratedRange(int networkInt, int broadcastInt, int prefix) {
        if (prefix < MAX_ENUMERATE_PREFIX) {
            throw new CidrParseException(ERROR_CODE_ENUMERATE_TOO_LARGE,
                    "Enumeration is only allowed for prefix >= " + MAX_ENUMERATE_PREFIX +
                    ". Got prefix " + prefix + " which would generate too many addresses.");
        }

        long start = networkInt & UNSIGNED_INT_MASK;
        long end = broadcastInt & UNSIGNED_INT_MASK;
        long count = end - start + 1;

        if (count > MAX_ENUMERATE_COUNT) {
            throw new CidrParseException(ERROR_CODE_ENUMERATE_TOO_LARGE,
                    "Enumeration would generate " + count + " addresses, " +
                    "exceeding limit of " + MAX_ENUMERATE_COUNT);
        }

        List<String> result = new ArrayList<>((int) count);
        for (long addr = start; addr <= end; addr++) {
            result.add(longToIp(addr));
        }
        return result;
    }

    /**
     * long 转 IP 地址字符串（用于枚举时无符号处理）。
     * 最坏情况复杂度：O(1)。
     * 线程安全：无状态，线程安全。
     */
    private String longToIp(long ipLong) {
        return ((ipLong >> 24) & 0xFF) + "." +
               ((ipLong >> 16) & 0xFF) + "." +
               ((ipLong >> 8) & 0xFF) + "." +
               (ipLong & 0xFF);
    }

    public static int getMinPrefix() {
        return MIN_PREFIX;
    }

    public static int getMaxPrefix() {
        return MAX_PREFIX;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxEnumerateCount() {
        return MAX_ENUMERATE_COUNT;
    }

    public static int getMaxEnumeratePrefix() {
        return MAX_ENUMERATE_PREFIX;
    }
}
