package com.devtools.ipv6addr;

import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

@Service
public class Ipv6ParseService {

    public static final int MAX_PREFIX_LENGTH = 128;
    public static final int MIN_PREFIX_LENGTH = 0;
    public static final int MAX_BATCH_SIZE = 100;
    public static final int MAX_ENUMERATE_PREFIX = 112;
    public static final int MAX_ENUMERATE_COUNT = 65536;

    private static final BigInteger MAX_UINT128 = new BigInteger("340282366920938463463374607431768211455");

    public Ipv6ParseResult parse(String address, boolean enumerateRange, boolean allowZoneId,
                                   boolean allowIpv4Mapped, boolean allowLinkLocal, boolean allowUniqueLocal) {
        if (address == null) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.NULL_INPUT, "Input is null", null);
        }
        if (address.isBlank()) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.EMPTY_ADDRESS, "Address is empty", null);
        }

        String originalAddress = address.trim();
        String zoneId = null;

        int zoneIdx = originalAddress.indexOf('%');
        if (zoneIdx != -1) {
            if (!allowZoneId) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.ZONE_ID_NOT_ALLOWED,
                        "Zone ID is not allowed", "zone_id");
            }
            zoneId = originalAddress.substring(zoneIdx);
            address = originalAddress.substring(0, zoneIdx);
        }

        int prefixIdx = address.indexOf('/');
        int prefix = MAX_PREFIX_LENGTH;
        String addressPart = address;
        if (prefixIdx != -1) {
            addressPart = address.substring(0, prefixIdx);
            String prefixStr = address.substring(prefixIdx + 1);
            try {
                prefix = Integer.parseInt(prefixStr);
                if (prefix < MIN_PREFIX_LENGTH || prefix > MAX_PREFIX_LENGTH) {
                    throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_PREFIX,
                            "Prefix must be 0-128, got " + prefix, "prefix");
                }
            } catch (NumberFormatException e) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_PREFIX,
                        "Invalid prefix format: " + prefixStr, "prefix");
            }
        }

        int[] groups = parseAddress(addressPart);

        boolean isIpv4Mapped = isIpv4MappedAddress(groups);
        boolean isLinkLocal = isLinkLocalAddress(groups);
        boolean isUniqueLocal = isUniqueLocalAddress(groups);

        if (isIpv4Mapped && !allowIpv4Mapped) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.IPV4_MAPPED_NOT_ALLOWED,
                    "IPv4-mapped address is not allowed", "address");
        }
        if (isLinkLocal && !allowLinkLocal) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.LINK_LOCAL_NOT_ALLOWED,
                    "Link-local address is not allowed", "address");
        }
        if (isUniqueLocal && !allowUniqueLocal) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.UNIQUE_LOCAL_NOT_ALLOWED,
                    "Unique-local address is not allowed", "address");
        }

        BigInteger addressNum = groupsToBigInteger(groups);
        BigInteger networkMask = prefixToBigInteger(prefix);
        BigInteger hostMask = networkMask.xor(MAX_UINT128);

        BigInteger networkAddressNum = addressNum.and(networkMask);
        BigInteger broadcastAddressNum = addressNum.or(hostMask);

        boolean isNetworkAddressForm = addressNum.equals(networkAddressNum);
        boolean isSingleHost = (prefix == MAX_PREFIX_LENGTH);

        BigInteger totalAddressesBig = hostMask.add(BigInteger.ONE);
        long totalAddresses;
        if (totalAddressesBig.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
            totalAddresses = Long.MAX_VALUE;
        } else {
            totalAddresses = totalAddressesBig.longValue();
        }

        List<String> enumeratedRange = null;
        if (enumerateRange) {
            if (prefix < MAX_ENUMERATE_PREFIX) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.ENUMERATE_TOO_LARGE,
                        "Enumeration is only allowed for prefix >= " + MAX_ENUMERATE_PREFIX +
                                ". Got prefix " + prefix + " which would generate too many addresses.", null);
            }
            if (totalAddressesBig.compareTo(BigInteger.valueOf(MAX_ENUMERATE_COUNT)) > 0) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.ENUMERATE_TOO_LARGE,
                        "Enumeration would generate " + totalAddressesBig + " addresses, which exceeds limit of " +
                                MAX_ENUMERATE_COUNT, null);
            }
            enumeratedRange = new ArrayList<>();
            BigInteger current = networkAddressNum;
            for (long i = 0; i < totalAddresses; i++) {
                enumeratedRange.add(compressAddress(bigIntegerToGroups(current)));
                current = current.add(BigInteger.ONE);
            }
        }

        String compressedAddress = compressAddress(groups);
        String expandedAddress = expandAddress(groups);
        String normalizedAddress = compressedAddress;

        if (zoneId != null) {
            compressedAddress += zoneId;
            expandedAddress += zoneId;
            normalizedAddress += zoneId;
        }

        if (prefix != MAX_PREFIX_LENGTH) {
            compressedAddress += "/" + prefix;
            expandedAddress += "/" + prefix;
            normalizedAddress += "/" + prefix;
        }

        String networkAddressStr = compressAddress(bigIntegerToGroups(networkAddressNum));
        String broadcastAddressStr = compressAddress(bigIntegerToGroups(broadcastAddressNum));

        String ipv4Representation = null;
        if (isIpv4Mapped) {
            int ipv4High = groups[6];
            int ipv4Low = groups[7];
            ipv4Representation = String.format("%d.%d.%d.%d",
                    (ipv4High >> 8) & 0xFF, ipv4High & 0xFF,
                    (ipv4Low >> 8) & 0xFF, ipv4Low & 0xFF);
        }

        return new Ipv6ParseResult(
                originalAddress,
                normalizedAddress,
                compressedAddress,
                expandedAddress,
                networkAddressStr,
                broadcastAddressStr,
                prefix,
                isIpv4Mapped,
                isLinkLocal,
                isUniqueLocal,
                isSingleHost,
                isNetworkAddressForm,
                totalAddresses,
                ipv4Representation,
                enumeratedRange
        );
    }

    private int[] parseAddress(String address) {
        String lower = address.toLowerCase();
        if (lower.indexOf('.') != -1) {
            return parseIpv4MappedAddress(lower);
        }

        boolean hasDoubleColon = lower.contains("::");
        int doubleColonCount = 0;
        int doubleColonPos = lower.indexOf("::");
        int idx = doubleColonPos;
        while (idx != -1) {
            doubleColonCount++;
            idx = lower.indexOf("::", idx + 2);
        }

        if (doubleColonCount > 1) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.MULTIPLE_DOUBLE_COLONS,
                    "Multiple :: in address", "format");
        }

        int[] groups = new int[8];

        if (!hasDoubleColon) {
            String[] parts = lower.split(":");
            if (parts.length != 8) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_FORMAT,
                        "Expected 8 groups, got " + parts.length, "format");
            }
            for (int i = 0; i < 8; i++) {
                groups[i] = parseGroup(parts[i], i);
            }
            return groups;
        }

        String leftPart = lower.substring(0, doubleColonPos);
        String rightPart = lower.substring(doubleColonPos + 2);

        String[] leftParts = leftPart.isEmpty() ? new String[0] : leftPart.split(":");
        String[] rightParts = rightPart.isEmpty() ? new String[0] : rightPart.split(":");

        int leftCount = leftParts.length;
        int rightCount = rightParts.length;
        int missingGroups = 8 - leftCount - rightCount;

        if (missingGroups < 0) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.TOO_MANY_GROUPS,
                    "Too many groups in address", "format");
        }

        for (int i = 0; i < leftCount; i++) {
            groups[i] = parseGroup(leftParts[i], i);
        }

        for (int i = leftCount; i < leftCount + missingGroups; i++) {
            groups[i] = 0;
        }

        for (int i = 0; i < rightCount; i++) {
            groups[leftCount + missingGroups + i] = parseGroup(rightParts[i], leftCount + missingGroups + i);
        }

        return groups;
    }

    private int parseGroup(String part, int index) {
        if (part.isEmpty()) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_FORMAT,
                    "Empty group in address", "group" + index);
        }
        if (part.length() > 4) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_GROUP_VALUE,
                    "Group value too long: " + part, "group" + index);
        }
        try {
            int value = Integer.parseInt(part, 16);
            if (value < 0 || value > 0xFFFF) {
                throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_GROUP_VALUE,
                        "Group value out of range: " + part, "group" + index);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_GROUP_VALUE,
                    "Invalid group value: " + part, "group" + index);
        }
    }

    private int[] parseIpv4MappedAddress(String address) {
        int[] groups = new int[8];

        int doubleColonPos = address.indexOf("::");
        if (doubleColonPos >= 0) {
            String leftPart = address.substring(0, doubleColonPos);
            String rightPart = address.substring(doubleColonPos + 2);

            String[] leftParts = leftPart.isEmpty() ? new String[0] : leftPart.split(":");
            String[] rightFullParts = rightPart.split(":");
            String[] rightParts;
            int ipv4Idx = -1;
            for (int i = 0; i < rightFullParts.length; i++) {
                if (rightFullParts[i].contains(".")) {
                    ipv4Idx = i;
                    break;
                }
            }

            if (ipv4Idx >= 0) {
                rightParts = new String[ipv4Idx];
                System.arraycopy(rightFullParts, 0, rightParts, 0, ipv4Idx);
            } else {
                rightParts = new String[rightFullParts.length - 1];
                System.arraycopy(rightFullParts, 0, rightParts, 0, rightFullParts.length - 1);
            }

            int leftCount = leftParts.length;
            int rightCount = rightParts.length;
            int missingGroups = 6 - leftCount - rightCount;

            for (int i = 0; i < leftCount; i++) {
                groups[i] = Integer.parseInt(leftParts[i], 16);
            }
            for (int i = leftCount; i < leftCount + missingGroups; i++) {
                groups[i] = 0;
            }
            for (int i = 0; i < rightCount; i++) {
                groups[leftCount + missingGroups + i] = Integer.parseInt(rightParts[i], 16);
            }
        } else {
            String[] parts = address.split(":");
            for (int i = 0; i < 6; i++) {
                groups[i] = Integer.parseInt(parts[i], 16);
            }
        }

        int lastColonPos = address.lastIndexOf(':');
        String ipv4Part = address.substring(lastColonPos + 1);
        String[] octets = ipv4Part.split("\\.");
        if (octets.length != 4) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_FORMAT,
                    "Invalid IPv4 format in IPv4-mapped address", "ipv4");
        }

        try {
            int o1 = Integer.parseInt(octets[0]);
            int o2 = Integer.parseInt(octets[1]);
            int o3 = Integer.parseInt(octets[2]);
            int o4 = Integer.parseInt(octets[3]);
            groups[6] = (o1 << 8) | o2;
            groups[7] = (o3 << 8) | o4;
        } catch (NumberFormatException e) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.INVALID_GROUP_VALUE,
                    "Invalid IPv4 octet", "ipv4");
        }

        return groups;
    }

    private String compressAddress(int[] groups) {
        int bestRunStart = -1;
        int bestRunLength = 0;
        int currentRunStart = -1;
        int currentRunLength = 0;

        for (int i = 0; i < 8; i++) {
            if (groups[i] == 0) {
                if (currentRunStart == -1) {
                    currentRunStart = i;
                    currentRunLength = 1;
                } else {
                    currentRunLength++;
                }
                if (currentRunLength > bestRunLength) {
                    bestRunStart = currentRunStart;
                    bestRunLength = currentRunLength;
                }
            } else {
                currentRunStart = -1;
                currentRunLength = 0;
            }
        }

        if (bestRunLength < 2) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i > 0) sb.append(':');
                sb.append(Integer.toHexString(groups[i]));
            }
            return sb.toString();
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i == bestRunStart) {
                if (sb.length() == 0) {
                    sb.append("::");
                } else {
                    sb.append(":");
                }
                i += bestRunLength - 1;
            } else {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != ':') {
                    sb.append(':');
                }
                sb.append(Integer.toHexString(groups[i]));
            }
        }
        return sb.toString();
    }

    private String expandAddress(int[] groups) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (i > 0) sb.append(':');
            sb.append(String.format("%04x", groups[i]));
        }
        return sb.toString();
    }

    private BigInteger groupsToBigInteger(int[] groups) {
        BigInteger result = BigInteger.ZERO;
        for (int i = 0; i < 8; i++) {
            result = result.shiftLeft(16).add(BigInteger.valueOf(groups[i]));
        }
        return result;
    }

    private int[] bigIntegerToGroups(BigInteger num) {
        int[] groups = new int[8];
        for (int i = 7; i >= 0; i--) {
            groups[i] = num.and(BigInteger.valueOf(0xFFFF)).intValue();
            num = num.shiftRight(16);
        }
        return groups;
    }

    private BigInteger prefixToBigInteger(int prefix) {
        if (prefix == 0) return BigInteger.ZERO;
        if (prefix == 128) return MAX_UINT128;
        return BigInteger.ONE.shiftLeft(prefix).subtract(BigInteger.ONE).shiftLeft(128 - prefix);
    }

    private boolean isIpv4MappedAddress(int[] groups) {
        return groups[0] == 0 && groups[1] == 0 && groups[2] == 0 &&
                groups[3] == 0 && groups[4] == 0 && groups[5] == 0xFFFF;
    }

    private boolean isLinkLocalAddress(int[] groups) {
        return (groups[0] & 0xFFC0) == 0xFE80;
    }

    private boolean isUniqueLocalAddress(int[] groups) {
        return (groups[0] & 0xFE00) == 0xFC00;
    }

    public boolean contains(String networkAddress, String testAddress) {
        Ipv6ParseResult network = parse(networkAddress, false, true, true, true, true);
        Ipv6ParseResult test = parse(testAddress, false, true, true, true, true);

        BigInteger networkNum = groupsToBigInteger(parseAddress(networkAddress.split("/")[0]));
        BigInteger testNum = groupsToBigInteger(parseAddress(testAddress.split("/")[0]));

        BigInteger mask = prefixToBigInteger(network.prefixLength());
        return networkNum.and(mask).equals(testNum.and(mask));
    }

    public Ipv6BatchParseResult batchParse(Ipv6BatchParseRequest request) {
        if (request.items() == null || request.items().isEmpty()) {
            return new Ipv6BatchParseResult(true, 0, 0, 0, List.of());
        }

        if (request.items().size() > MAX_BATCH_SIZE) {
            throw new Ipv6ParseException(Ipv6ParseException.ErrorCode.BATCH_TOO_LARGE,
                    "Batch size (" + request.items().size() + ") exceeds limit (" + MAX_BATCH_SIZE + ")", null);
        }

        List<Ipv6BatchParseResult.BatchItemResult> results = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < request.items().size(); i++) {
            Ipv6ParseRequest item = request.items().get(i);
            try {
                Ipv6ParseResult result = parse(
                        item.address(),
                        item.enumerateRange() != null && item.enumerateRange(),
                        request.allowZoneId(),
                        request.allowIpv4Mapped(),
                        request.allowLinkLocal(),
                        request.allowUniqueLocal()
                );
                results.add(new Ipv6BatchParseResult.BatchItemResult(
                        i, true, result, null, null, null
                ));
                successCount++;
            } catch (Ipv6ParseException e) {
                results.add(new Ipv6BatchParseResult.BatchItemResult(
                        i, false, null, e.getErrorCode().name(), e.getMessage(), e.getErrorComponent()
                ));
                failureCount++;
                if (request.failFast() != null && request.failFast()) {
                    for (int j = i + 1; j < request.items().size(); j++) {
                        results.add(new Ipv6BatchParseResult.BatchItemResult(
                                j, false, null, "SKIPPED", "Skipped due to failFast=true", null
                        ));
                        failureCount++;
                    }
                    break;
                }
            }
        }

        return new Ipv6BatchParseResult(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                results
        );
    }
}
