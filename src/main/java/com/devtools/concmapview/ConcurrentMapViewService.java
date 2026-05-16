package com.devtools.concmapview;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ConcurrentMapViewService {
    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_STRATEGY = "INVALID_STRATEGY";
    private static final String ERROR_CODE_MASK_REJECTED = "MASK_REJECTED";

    private static final int DEFAULT_MAX_ENTRIES = 1000;
    private static final int DEFAULT_MAX_VALUE_BYTES = 4096;
    private static final String FINGERPRINT_ALGORITHM = "SHA-256";

    private final AtomicLong versionCounter = new AtomicLong(0);
    private final AtomicReference<Map<String, String>> sharedMap = new AtomicReference<>(new ConcurrentHashMap<>());

    public ConcurrentMapViewService() {
    }

    public MapViewResponse.ViewData exportView(MapViewRequest request) {
        validateRequest(request);

        ViewStrategy strategy = parseStrategy(request.getStrategy());
        int maxEntries = request.getMaxEntries() != null ? request.getMaxEntries() : DEFAULT_MAX_ENTRIES;
        int maxValueBytes = request.getMaxValueBytes() != null ? request.getMaxValueBytes() : DEFAULT_MAX_VALUE_BYTES;

        FieldMaskingHook maskHook = createMaskHook(request.getMaskType());
        List<String> maskedFields = request.getMaskedFields() != null ? request.getMaskedFields() : Collections.emptyList();

        Map<String, String> source = request.getSourceMap() != null ? request.getSourceMap() : sharedMap.get();

        return switch (strategy) {
            case READ_ONLY_SAFE_VIEW -> createReadOnlySafeView(source, maskHook, maskedFields, maxEntries, maxValueBytes);
            case LAZY_DEFENSIVE_COPY -> createLazyDefensiveCopy(source, maskHook, maskedFields, maxEntries, maxValueBytes);
            case VERSIONED_SNAPSHOT -> createVersionedSnapshot(source, maskHook, maskedFields, maxEntries, maxValueBytes);
        };
    }

    private void validateRequest(MapViewRequest request) {
        if (request == null) {
            throw new ConcurrentMapViewException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.getStrategy() == null || request.getStrategy().trim().isEmpty()) {
            throw new ConcurrentMapViewException(ERROR_CODE_NULL_INPUT, "Strategy cannot be null or empty");
        }
    }

    private ViewStrategy parseStrategy(String strategyStr) {
        try {
            return ViewStrategy.valueOf(strategyStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ConcurrentMapViewException(ERROR_CODE_INVALID_STRATEGY,
                    "Invalid strategy: " + strategyStr + ". Valid values: " + Arrays.toString(ViewStrategy.values()));
        }
    }

    private FieldMaskingHook createMaskHook(String maskType) {
        if (maskType == null) {
            return FieldMaskingHook.noOp();
        }
        return switch (maskType.toUpperCase()) {
            case "DEFAULT" -> FieldMaskingHook.defaultMask();
            case "PARTIAL" -> FieldMaskingHook.partialMask(3);
            case "NONE" -> FieldMaskingHook.noOp();
            default -> throw new ConcurrentMapViewException(ERROR_CODE_MASK_REJECTED,
                    "Invalid mask type: " + maskType);
        };
    }

    private MapViewResponse.ViewData createReadOnlySafeView(Map<String, String> source,
                                                              FieldMaskingHook maskHook,
                                                              List<String> maskedFields,
                                                              int maxEntries,
                                                              int maxValueBytes) {
        Map<String, String> result = new LinkedHashMap<>();
        int interruptCount = 0;
        int truncatedCount = 0;
        int totalEntries = source.size();

        Iterator<Map.Entry<String, String>> iterator = source.entrySet().iterator();
        while (iterator.hasNext()) {
            if (result.size() >= maxEntries) {
                truncatedCount = totalEntries - maxEntries;
                break;
            }
            try {
                Map.Entry<String, String> entry = iterator.next();
                String key = entry.getKey();
                String value = entry.getValue();

                if (value != null && value.getBytes(StandardCharsets.UTF_8).length > maxValueBytes) {
                    truncatedCount++;
                    continue;
                }

                if (maskedFields.contains(key)) {
                    value = maskHook.mask(key, value);
                }

                result.put(key, value);
            } catch (ConcurrentModificationException e) {
                interruptCount++;
                break;
            }
        }

        MapViewResponse.ViewData viewData = new MapViewResponse.ViewData();
        viewData.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        viewData.setResultMap(Collections.unmodifiableMap(result));
        viewData.setFingerprint(computeFingerprint(result));
        viewData.setFingerprintAlgorithm(FINGERPRINT_ALGORITHM);
        viewData.setTotalEntries(totalEntries);
        viewData.setTruncatedEntries(truncatedCount);
        viewData.setIterationInterruptCount(interruptCount);
        viewData.setConsistencyLevel("WEAK");
        viewData.setEmpty(result.isEmpty());
        return viewData;
    }

    private MapViewResponse.ViewData createLazyDefensiveCopy(Map<String, String> source,
                                                               FieldMaskingHook maskHook,
                                                               List<String> maskedFields,
                                                               int maxEntries,
                                                               int maxValueBytes) {
        Map<String, String> snapshot;
        int interruptCount = 0;

        try {
            snapshot = new LinkedHashMap<>(source);
        } catch (ConcurrentModificationException e) {
            interruptCount++;
            snapshot = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : source.entrySet()) {
                if (snapshot.size() >= maxEntries) break;
                snapshot.put(entry.getKey(), entry.getValue());
            }
        }

        Map<String, String> result = new LinkedHashMap<>();
        int truncatedCount = 0;
        int totalEntries = snapshot.size();

        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            if (result.size() >= maxEntries) {
                truncatedCount = totalEntries - result.size();
                break;
            }
            String key = entry.getKey();
            String value = entry.getValue();

            if (value != null && value.getBytes(StandardCharsets.UTF_8).length > maxValueBytes) {
                truncatedCount++;
                continue;
            }

            if (maskedFields.contains(key)) {
                value = maskHook.mask(key, value);
            }

            result.put(key, value);
        }

        MapViewResponse.ViewData viewData = new MapViewResponse.ViewData();
        viewData.setStrategy(ViewStrategy.LAZY_DEFENSIVE_COPY.name());
        viewData.setResultMap(result);
        viewData.setFingerprint(computeFingerprint(result));
        viewData.setFingerprintAlgorithm(FINGERPRINT_ALGORITHM);
        viewData.setTotalEntries(totalEntries);
        viewData.setTruncatedEntries(truncatedCount);
        viewData.setIterationInterruptCount(interruptCount);
        viewData.setConsistencyLevel("EVENTUAL");
        viewData.setEmpty(result.isEmpty());
        return viewData;
    }

    private MapViewResponse.ViewData createVersionedSnapshot(Map<String, String> source,
                                                              FieldMaskingHook maskHook,
                                                              List<String> maskedFields,
                                                              int maxEntries,
                                                              int maxValueBytes) {
        long version = versionCounter.incrementAndGet();
        Map<String, String> snapshot = new LinkedHashMap<>(source);

        Map<String, String> result = new LinkedHashMap<>();
        int truncatedCount = 0;
        int totalEntries = snapshot.size();

        for (Map.Entry<String, String> entry : snapshot.entrySet()) {
            if (result.size() >= maxEntries) {
                truncatedCount = totalEntries - result.size();
                break;
            }
            String key = entry.getKey();
            String value = entry.getValue();

            if (value != null && value.getBytes(StandardCharsets.UTF_8).length > maxValueBytes) {
                truncatedCount++;
                continue;
            }

            if (maskedFields.contains(key)) {
                value = maskHook.mask(key, value);
            }

            result.put(key, value);
        }

        MapViewResponse.ViewData viewData = new MapViewResponse.ViewData();
        viewData.setStrategy(ViewStrategy.VERSIONED_SNAPSHOT.name());
        viewData.setResultMap(result);
        viewData.setFingerprint(computeFingerprint(result));
        viewData.setFingerprintAlgorithm(FINGERPRINT_ALGORITHM);
        viewData.setTotalEntries(totalEntries);
        viewData.setTruncatedEntries(truncatedCount);
        viewData.setIterationInterruptCount(0);
        viewData.setConsistencyLevel("STRONG");
        viewData.setSnapshotVersion(version);
        viewData.setEmpty(result.isEmpty());
        return viewData;
    }

    private String computeFingerprint(Map<String, String> map) {
        if (map.isEmpty()) {
            return "0";
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(FINGERPRINT_ALGORITHM);
            for (Map.Entry<String, String> entry : map.entrySet()) {
                digest.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
                if (entry.getValue() != null) {
                    digest.update(entry.getValue().getBytes(StandardCharsets.UTF_8));
                }
            }
            byte[] hashBytes = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new ConcurrentMapViewException("INTERNAL_ERROR", "Fingerprint algorithm not available", e);
        }
    }

    public void updateSharedMap(String key, String value) {
        sharedMap.get().put(key, value);
        versionCounter.incrementAndGet();
    }

    public void clearSharedMap() {
        sharedMap.get().clear();
        versionCounter.incrementAndGet();
    }

    public Map<String, String> getSharedMap() {
        return Collections.unmodifiableMap(sharedMap.get());
    }

    public static int getDefaultMaxEntries() {
        return DEFAULT_MAX_ENTRIES;
    }

    public static int getDefaultMaxValueBytes() {
        return DEFAULT_MAX_VALUE_BYTES;
    }

    public static String getFingerprintAlgorithm() {
        return FINGERPRINT_ALGORITHM;
    }
}
