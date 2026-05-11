package com.devtools.ipv4net;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class Ipv4NetService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_IP = "INVALID_IP";
    private static final String ERROR_CODE_INVALID_NETMASK = "INVALID_NETMASK";
    private static final String ERROR_CODE_INVALID_PREFIX = "INVALID_PREFIX";
    private static final String ERROR_CODE_MASK_AND_PREFIX_CONFLICT = "MASK_AND_PREFIX_CONFLICT";
    private static final String ERROR_CODE_NO_MASK_PROVIDED = "NO_MASK_PROVIDED";
    private static final String ERROR_CODE_NON_CONTINUOUS_NETMASK = "NON_CONTINUOUS_NETMASK";
    private static final String ERROR_CODE_HOST_BITS_ALL_ZERO = "HOST_BITS_ALL_ZERO";
    private static final String ERROR_CODE_HOST_BITS_ALL_ONE = "HOST_BITS_ALL_ONE";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_INPUT_TOO_LONG = "INPUT_TOO_LONG";

    private static final int MIN_PREFIX_LENGTH = 0;
    private static final int MAX_PREFIX_LENGTH = 32;
    private static final int MAX_SINGLE_INPUT_LENGTH = 64;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_BATCH_PRODUCT = 10000;

    private static final long NETWORK_10 = 0x0A000000L;
    private static final long NETWORK_172 = 0xAC100000L;
    private static final long NETWORK_192 = 0xC0A80000L;
    private static final long NETWORK_LOOPBACK = 0x7F000000L;
    private static final long NETWORK_LINK_LOCAL = 0xA9FE0000L;
    private static final long NETWORK_MULTICAST = 0xE0000000L;
    private static final long NETWORK_RESERVED = 0xF0000000L;

    /**
     * 计算IPv4网段信息。
     * 掩码合法性检查顺序：先验证是否提供掩码，再验证前缀长度范围，最后验证点分掩码格式与连续性。
     * 广播地址不变量：网络地址 | (~掩码) & 0xFFFFFFFFL；网络地址不变量：IP地址 & 掩码。
     * 本方法无状态，线程安全。
     */
    public Ipv4NetResult calculate(Ipv4NetRequest request) {
        validateRequestNotNull(request);
        validateInputLength(request.ipAddress(), "IP address");

        String ipStr = request.ipAddress().trim();
        if (ipStr.isEmpty()) {
            throw new Ipv4NetException(ERROR_CODE_EMPTY_INPUT, "IP address cannot be empty");
        }

        long ip = parseIpAddress(ipStr);
        long netmask;
        Integer prefix = request.prefixLength();
        String netmaskStr = request.netmask();

        if (prefix != null && (netmaskStr != null && !netmaskStr.trim().isEmpty())) {
            throw new Ipv4NetException(ERROR_CODE_MASK_AND_PREFIX_CONFLICT,
                    "Cannot provide both prefixLength and netmask");
        }

        if (prefix != null) {
            validatePrefixLength(prefix);
            netmask = prefixToNetmask(prefix);
        } else if (netmaskStr != null && !netmaskStr.trim().isEmpty()) {
            validateInputLength(netmaskStr, "Netmask");
            String trimmedMask = netmaskStr.trim();
            if (!isValidNetmaskFormat(trimmedMask)) {
                throw new Ipv4NetException(ERROR_CODE_INVALID_NETMASK,
                        "Invalid netmask format: " + trimmedMask);
            }
            long parsedMask = parseIpAddressInternal(trimmedMask);
            if (!isContinuousNetmask(parsedMask)) {
                throw new Ipv4NetException(ERROR_CODE_NON_CONTINUOUS_NETMASK,
                        "Non-continuous netmask is not allowed: " + trimmedMask);
            }
            netmask = parsedMask;
            prefix = netmaskToPrefix(netmask);
        } else {
            throw new Ipv4NetException(ERROR_CODE_NO_MASK_PROVIDED,
                    "Must provide either prefixLength or netmask");
        }

        long networkAddress = ip & netmask;
        long broadcastAddress = networkAddress | (~netmask & 0xFFFFFFFFL);
        int hostBits = 32 - prefix;
        long totalHosts = (hostBits == 32) ? 1L : (1L << hostBits);
        long usableHosts;
        String firstUsable;
        String lastUsable;

        if (prefix >= 31) {
            usableHosts = (prefix == 32) ? 1L : 2L;
            firstUsable = longToIp(networkAddress);
            lastUsable = longToIp(broadcastAddress);
        } else {
            usableHosts = totalHosts - 2;
            firstUsable = longToIp(networkAddress + 1);
            lastUsable = longToIp(broadcastAddress - 1);
        }

        if (hostBits > 0 && ip == networkAddress && prefix < 31) {
            throw new Ipv4NetException(ERROR_CODE_HOST_BITS_ALL_ZERO,
                    "Host bits are all zero (network address). Input: " + ipStr + "/" + prefix);
        }
        if (hostBits > 0 && ip == broadcastAddress && prefix < 31) {
            throw new Ipv4NetException(ERROR_CODE_HOST_BITS_ALL_ONE,
                    "Host bits are all one (broadcast address). Input: " + ipStr + "/" + prefix);
        }

        String netmaskString = longToIp(netmask);
        String ipClass = determineIpClass(ip);

        return new Ipv4NetResult(
                ipStr,
                netmaskString,
                prefix,
                longToIp(networkAddress),
                longToIp(broadcastAddress),
                firstUsable,
                lastUsable,
                totalHosts,
                usableHosts,
                longToIp(networkAddress) + "/" + prefix,
                ipClass,
                isPrivateNetwork(ip),
                isLoopback(ip),
                isLinkLocal(ip),
                isMulticast(ip),
                isReserved(ip)
        );
    }

    /**
     * 批量计算IPv4网段信息。
     * 批量短路失败时（failFast=true）保持输入顺序，失败项之后的项不处理但仍保留在结果列表中。
     * 本方法无状态，线程安全。
     */
    public Ipv4NetBatchResult batchCalculate(Ipv4NetBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new Ipv4NetException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<Ipv4NetRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new Ipv4NetException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")");
        }

        int totalLength = 0;
        for (Ipv4NetRequest item : items) {
            if (item != null) {
                if (item.ipAddress() != null) {
                    totalLength += item.ipAddress().length();
                }
                if (item.netmask() != null) {
                    totalLength += item.netmask().length();
                }
            }
        }

        if (totalLength > MAX_BATCH_PRODUCT) {
            throw new Ipv4NetException(ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total input length (" + totalLength + ") exceeds batch limit (" + MAX_BATCH_PRODUCT + ")");
        }

        boolean failFast = Boolean.TRUE.equals(request.failFast());
        List<Ipv4NetBatchResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;
        boolean stopped = false;

        for (int i = 0; i < batchSize; i++) {
            if (stopped) {
                results.add(new Ipv4NetBatchResult.BatchResultItem(i, false, null,
                        "BATCH_STOPPED", "Processing stopped due to prior failure"));
                continue;
            }

            Ipv4NetRequest item = items.get(i);
            try {
                Ipv4NetResult result = calculate(item);
                results.add(new Ipv4NetBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (Ipv4NetException e) {
                results.add(new Ipv4NetBatchResult.BatchResultItem(i, false, null,
                        e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    stopped = true;
                }
            }
        }

        return new Ipv4NetBatchResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    private void validateRequestNotNull(Ipv4NetRequest request) {
        if (request == null) {
            throw new Ipv4NetException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.ipAddress() == null) {
            throw new Ipv4NetException(ERROR_CODE_NULL_INPUT, "IP address cannot be null");
        }
    }

    private void validateInputLength(String input, String fieldName) {
        if (input != null && input.length() > MAX_SINGLE_INPUT_LENGTH) {
            throw new Ipv4NetException(ERROR_CODE_INPUT_TOO_LONG,
                    fieldName + " length (" + input.length() + ") exceeds limit (" + MAX_SINGLE_INPUT_LENGTH + ")");
        }
    }

    private void validatePrefixLength(int prefix) {
        if (prefix < MIN_PREFIX_LENGTH || prefix > MAX_PREFIX_LENGTH) {
            throw new Ipv4NetException(ERROR_CODE_INVALID_PREFIX,
                    "Invalid prefix length: " + prefix + ". Must be between 0 and 32");
        }
    }

    private long parseIpAddress(String ipStr) {
        try {
            return parseIpAddressInternal(ipStr);
        } catch (NumberFormatException e) {
            throw new Ipv4NetException(ERROR_CODE_INVALID_IP,
                    "Invalid IPv4 address: " + truncateForError(ipStr), e);
        }
    }

    private long parseIpAddressInternal(String ipStr) {
        String[] parts = ipStr.split("\\.");
        if (parts.length != 4) {
            throw new NumberFormatException();
        }

        long result = 0;
        for (int i = 0; i < 4; i++) {
            int octet = Integer.parseInt(parts[i]);
            if (octet < 0 || octet > 255) {
                throw new NumberFormatException();
            }
            result = (result << 8) | octet;
        }
        return result & 0xFFFFFFFFL;
    }

    private boolean isValidNetmaskFormat(String maskStr) {
        try {
            parseIpAddressInternal(maskStr);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean isContinuousNetmask(long mask) {
        if (mask == 0) return true;
        long inverted = ~mask & 0xFFFFFFFFL;
        return (inverted & (inverted + 1)) == 0;
    }

    private long prefixToNetmask(int prefix) {
        if (prefix == 0) return 0L;
        return (~0L << (32 - prefix)) & 0xFFFFFFFFL;
    }

    private int netmaskToPrefix(long netmask) {
        if (netmask == 0) return 0;
        return 32 - Long.numberOfTrailingZeros(netmask);
    }

    private String longToIp(long ip) {
        return ((ip >> 24) & 0xFF) + "." +
                ((ip >> 16) & 0xFF) + "." +
                ((ip >> 8) & 0xFF) + "." +
                (ip & 0xFF);
    }

    private String determineIpClass(long ip) {
        long firstOctet = (ip >> 24) & 0xFF;
        if (firstOctet < 128) return "A";
        if (firstOctet < 192) return "B";
        if (firstOctet < 224) return "C";
        if (firstOctet < 240) return "D";
        return "E";
    }

    /**
     * 判断是否为私网地址。
     * 与 RFC 1918 定义的保留地址块对齐：10.0.0.0/8、172.16.0.0/12、192.168.0.0/16。
     * 特殊用途块降级策略：仅作标识用途，不影响网络计算逻辑。
     */
    private boolean isPrivateNetwork(long ip) {
        return (ip & 0xFF000000L) == NETWORK_10 ||
                (ip & 0xFFF00000L) == NETWORK_172 ||
                (ip & 0xFFFF0000L) == NETWORK_192;
    }

    private boolean isLoopback(long ip) {
        return (ip & 0xFF000000L) == NETWORK_LOOPBACK;
    }

    private boolean isLinkLocal(long ip) {
        return (ip & 0xFFFF0000L) == NETWORK_LINK_LOCAL;
    }

    private boolean isMulticast(long ip) {
        return (ip & 0xF0000000L) == NETWORK_MULTICAST;
    }

    private boolean isReserved(long ip) {
        return (ip & 0xF0000000L) == NETWORK_RESERVED;
    }

    private String truncateForError(String value) {
        if (value == null) return "null";
        if (value.length() <= 50) return value;
        return value.substring(0, 50) + "...(truncated)";
    }

    public static int getMinPrefixLength() {
        return MIN_PREFIX_LENGTH;
    }

    public static int getMaxPrefixLength() {
        return MAX_PREFIX_LENGTH;
    }

    public static int getMaxSingleInputLength() {
        return MAX_SINGLE_INPUT_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxBatchProduct() {
        return MAX_BATCH_PRODUCT;
    }
}
