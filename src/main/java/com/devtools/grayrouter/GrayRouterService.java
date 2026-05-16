package com.devtools.grayrouter;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class GrayRouterService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_UNKNOWN_ROUTE = "UNKNOWN_ROUTE";

    private static final int MAX_STICKY_KEY_LENGTH = 256;
    private static final int MAX_ROUTE_KEY_LENGTH = 128;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int BUCKET_COUNT = 10000;
    private static final int MAX_WHITELIST_SIZE = 1000;
    private static final String HASH_ALGORITHM = "MD5";

    private final AtomicReference<Map<String, GrayRouterSnapshot>> snapshots;

    public GrayRouterService() {
        this.snapshots = new AtomicReference<>(new ConcurrentHashMap<>());
    }

    public void loadSnapshot(GrayRouterSnapshot snapshot) {
        if (snapshot == null) {
            throw new GrayRouterException(ERROR_CODE_NULL_INPUT, "snapshot cannot be null");
        }
        String key = buildSnapshotKey(snapshot.namespace(), snapshot.version());
        Map<String, GrayRouterSnapshot> current = new ConcurrentHashMap<>(snapshots.get());
        current.put(key, snapshot);
        snapshots.set(Collections.unmodifiableMap(current));
    }

    public BatchRouteResult batchRoute(List<RouteRequest> requests) {
        if (requests == null) {
            throw new GrayRouterException(ERROR_CODE_NULL_INPUT, "requests cannot be null");
        }
        if (requests.size() > MAX_BATCH_SIZE) {
            throw new GrayRouterException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }
        if (requests.isEmpty()) {
            return new BatchRouteResult(true, 0, 0, 0, List.of());
        }

        List<RouteResult> results = new ArrayList<>(requests.size());
        int successCount = 0;
        int errorCount = 0;

        for (RouteRequest request : requests) {
            RouteResult result = routeSingle(request);
            results.add(result);
            if (result.errorCode() == null) {
                successCount++;
            } else {
                errorCount++;
            }
        }

        return new BatchRouteResult(
                errorCount == 0,
                requests.size(),
                successCount,
                errorCount,
                results
        );
    }

    private RouteResult routeSingle(RouteRequest request) {
        String routeKey = request.routeKey();
        String stickyKey = request.stickyKey();
        String namespace = request.namespace();
        String version = request.version();

        if (stickyKey == null || stickyKey.isBlank()) {
            return RouteResult.empty(routeKey, stickyKey);
        }

        if (stickyKey.length() > MAX_STICKY_KEY_LENGTH) {
            return RouteResult.error(routeKey, stickyKey, ERROR_CODE_KEY_TOO_LONG,
                    "Sticky key exceeds maximum length of " + MAX_STICKY_KEY_LENGTH);
        }
        if (routeKey.length() > MAX_ROUTE_KEY_LENGTH) {
            return RouteResult.error(routeKey, stickyKey, ERROR_CODE_KEY_TOO_LONG,
                    "Route key exceeds maximum length of " + MAX_ROUTE_KEY_LENGTH);
        }

        GrayRouterSnapshot snapshot = findSnapshot(namespace, version);
        if (snapshot == null) {
            return RouteResult.error(routeKey, stickyKey, ERROR_CODE_UNKNOWN_ROUTE,
                    "No snapshot found for namespace=" + namespace + ", version=" + version);
        }

        GrayRouterConfig config = snapshot.routes().get(routeKey);
        if (config == null) {
            return RouteResult.error(routeKey, stickyKey, ERROR_CODE_UNKNOWN_ROUTE,
                    "Route key not found in snapshot: " + routeKey);
        }

        return routeWithConfig(config, routeKey, stickyKey);
    }

    private RouteResult routeWithConfig(GrayRouterConfig config, String routeKey, String stickyKey) {
        String salt = config.salt() != null ? config.salt() : "";
        String saltVersion = config.version();

        List<String> whitelist = config.whitelist() != null ? config.whitelist() : List.of();
        boolean whitelistTruncated = whitelist.size() > MAX_WHITELIST_SIZE;
        if (whitelistTruncated) {
            whitelist = whitelist.subList(0, MAX_WHITELIST_SIZE);
        }

        if (whitelist.contains(stickyKey)) {
            String target = config.defaultTarget() != null ? config.defaultTarget()
                    : config.targetPercentages().keySet().iterator().next();
            return RouteResult.success(routeKey, stickyKey, target,
                    "WHITELIST_MATCH", saltVersion, whitelistTruncated, -1);
        }

        List<String> blacklist = config.blacklist() != null ? config.blacklist() : List.of();
        if (blacklist.contains(stickyKey)) {
            String target = config.defaultTarget() != null ? config.defaultTarget()
                    : config.targetPercentages().keySet().iterator().next();
            return RouteResult.success(routeKey, stickyKey, target,
                    "BLACKLIST_MATCH", saltVersion, whitelistTruncated, -1);
        }

        int bucket = computeBucket(stickyKey, routeKey, salt);

        String target = selectTargetByBucket(config.targetPercentages(), bucket);

        return RouteResult.success(routeKey, stickyKey, target,
                "PERCENTAGE_BUCKET", saltVersion, whitelistTruncated, bucket);
    }

    private int computeBucket(String stickyKey, String routeKey, String salt) {
        String combined = salt + ":" + routeKey + ":" + stickyKey;
        try {
            MessageDigest md = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] digest = md.digest(combined.getBytes(StandardCharsets.UTF_8));
            int hash = 0;
            for (int i = 0; i < 4; i++) {
                hash = (hash << 8) | (digest[i] & 0xff);
            }
            return Math.abs(hash) % BUCKET_COUNT;
        } catch (NoSuchAlgorithmException e) {
            throw new GrayRouterException("INTERNAL_ERROR", HASH_ALGORITHM + " not available", e);
        }
    }

    private String selectTargetByBucket(Map<String, Integer> targetPercentages, int bucket) {
        int cumulative = 0;
        for (Map.Entry<String, Integer> entry : targetPercentages.entrySet()) {
            cumulative += entry.getValue();
            if (bucket < cumulative) {
                return entry.getKey();
            }
        }
        return targetPercentages.keySet().iterator().next();
    }

    private GrayRouterSnapshot findSnapshot(String namespace, String version) {
        if (namespace == null || version == null) {
            return null;
        }
        String key = buildSnapshotKey(namespace, version);
        return snapshots.get().get(key);
    }

    private String buildSnapshotKey(String namespace, String version) {
        return (namespace == null ? "default" : namespace) + ":" + (version == null ? "latest" : version);
    }

    public static int getMaxStickyKeyLength() {
        return MAX_STICKY_KEY_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxWhitelistSize() {
        return MAX_WHITELIST_SIZE;
    }

    public static int getBucketCount() {
        return BUCKET_COUNT;
    }

    public static String getHashAlgorithm() {
        return HASH_ALGORITHM;
    }
}
