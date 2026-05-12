package com.devtools.featflag;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class FeatFlagService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_PERCENTAGE = "INVALID_PERCENTAGE";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_BATCH_SIZE_EXCEEDED = "BATCH_SIZE_EXCEEDED";
    private static final String ERROR_CODE_INVALID_CONFIG = "INVALID_CONFIG";
    private static final String ERROR_CODE_VERSION_CONFLICT = "VERSION_CONFLICT";
    private static final String ERROR_CODE_REMOTE_UNAVAILABLE = "REMOTE_UNAVAILABLE";
    private static final String ERROR_CODE_UNKNOWN_KEY = "UNKNOWN_KEY";

    private static final int MAX_KEY_LENGTH = 256;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int BUCKET_COUNT = 10000;

    private final AtomicReference<Map<String, FlagSnapshot>> localSnapshots;
    private final RemoteFlagProvider remoteProvider;

    public FeatFlagService() {
        this.localSnapshots = new AtomicReference<>(new ConcurrentHashMap<>());
        this.remoteProvider = null;
    }

    public FeatFlagService(RemoteFlagProvider remoteProvider) {
        this.localSnapshots = new AtomicReference<>(new ConcurrentHashMap<>());
        this.remoteProvider = remoteProvider;
    }

    public void loadLocalSnapshot(FlagSnapshot snapshot) {
        if (snapshot == null) {
            throw new FeatFlagException(ERROR_CODE_NULL_INPUT, "snapshot cannot be null");
        }
        String key = buildSnapshotKey(snapshot.namespace(), snapshot.version());
        Map<String, FlagSnapshot> current = new ConcurrentHashMap<>(localSnapshots.get());
        current.put(key, snapshot);
        localSnapshots.set(Collections.unmodifiableMap(current));
    }

    public EvalResult evaluate(List<EvalItem> items, boolean allowRemoteMerge) {
        if (items == null) {
            throw new FeatFlagException(ERROR_CODE_NULL_INPUT, "items cannot be null");
        }
        if (items.size() > MAX_BATCH_SIZE) {
            throw new FeatFlagException(ERROR_CODE_BATCH_SIZE_EXCEEDED,
                    "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }

        List<EvalResultItem> results = new ArrayList<>(items.size());
        int successCount = 0;
        int errorCount = 0;

        for (EvalItem item : items) {
            EvalResultItem result = evaluateSingle(item, allowRemoteMerge);
            results.add(result);
            if (result.errorCode() == null) {
                successCount++;
            } else {
                errorCount++;
            }
        }

        return new EvalResult(
                errorCount == 0,
                items.size(),
                successCount,
                errorCount,
                results
        );
    }

    private EvalResultItem evaluateSingle(EvalItem item, boolean allowRemoteMerge) {
        String flagKey = item.flagKey();
        String hashKey = item.hashKey();
        String namespace = item.namespace();
        String localVersion = item.localVersion();
        String remoteVersion = item.remoteVersion();

        if (flagKey.length() > MAX_KEY_LENGTH) {
            return EvalResultItem.error(flagKey, ERROR_CODE_KEY_TOO_LONG,
                    "Key exceeds maximum length of " + MAX_KEY_LENGTH);
        }
        if (hashKey.length() > MAX_KEY_LENGTH) {
            return EvalResultItem.error(flagKey, ERROR_CODE_KEY_TOO_LONG,
                    "Hash key exceeds maximum length of " + MAX_KEY_LENGTH);
        }

        FlagSnapshot localSnapshot = findLocalSnapshot(namespace, localVersion);

        if (localSnapshot == null) {
            return EvalResultItem.error(flagKey, ERROR_CODE_UNKNOWN_KEY,
                    "No local snapshot found for namespace=" + namespace + ", version=" + localVersion);
        }

        FlagConfig localConfig = localSnapshot.flags().get(flagKey);
        if (localConfig == null) {
            return EvalResultItem.error(flagKey, ERROR_CODE_UNKNOWN_KEY,
                    "Flag key not found in local snapshot: " + flagKey);
        }

        if (!allowRemoteMerge || remoteVersion == null) {
            return evaluateWithConfig(localConfig, flagKey, hashKey, "LOCAL", localSnapshot.version());
        }

        FlagSnapshot remoteSnapshot = null;
        boolean remoteUnavailable = false;

        if (remoteProvider != null && remoteProvider.isAvailable()) {
            try {
                Optional<FlagSnapshot> optional = remoteProvider.fetchSnapshot(namespace, remoteVersion);
                if (optional.isPresent()) {
                    remoteSnapshot = optional.get();
                }
            } catch (Exception e) {
                remoteUnavailable = true;
            }
        } else if (remoteProvider != null) {
            remoteUnavailable = true;
        }

        if (remoteSnapshot == null) {
            EvalResultItem localResult = evaluateWithConfig(localConfig, flagKey, hashKey, "LOCAL", localSnapshot.version());
            return EvalResultItem.conflict(
                    localResult.flagKey(),
                    localResult.enabled(),
                    "LOCAL",
                    localSnapshot.version(),
                    remoteUnavailable,
                    remoteUnavailable ? ERROR_CODE_REMOTE_UNAVAILABLE : null,
                    remoteUnavailable ? "Remote snapshot not available, using local only" : null
            );
        }

        FlagConfig remoteConfig = remoteSnapshot.flags().get(flagKey);

        if (remoteConfig == null) {
            EvalResultItem localResult = evaluateWithConfig(localConfig, flagKey, hashKey, "LOCAL", localSnapshot.version());
            return EvalResultItem.conflict(
                    localResult.flagKey(),
                    localResult.enabled(),
                    "LOCAL",
                    localSnapshot.version(),
                    false,
                    ERROR_CODE_VERSION_CONFLICT,
                    "Flag not found in remote snapshot, using local"
            );
        }

        FlagConfig mergedConfig = mergeConfigs(localConfig, remoteConfig);
        String source = "MERGED";
        String resultVersion = remoteSnapshot.version();

        return evaluateWithConfig(mergedConfig, flagKey, hashKey, source, resultVersion);
    }

    private FlagConfig mergeConfigs(FlagConfig local, FlagConfig remote) {
        if (remote.type() != local.type()) {
            throw new FeatFlagException(ERROR_CODE_VERSION_CONFLICT,
                    "Config type mismatch between local and remote");
        }
        return remote;
    }

    private FlagSnapshot findLocalSnapshot(String namespace, String version) {
        if (namespace == null || version == null) {
            return null;
        }
        String key = buildSnapshotKey(namespace, version);
        return localSnapshots.get().get(key);
    }

    private String buildSnapshotKey(String namespace, String version) {
        return (namespace == null ? "default" : namespace) + ":" + (version == null ? "latest" : version);
    }

    private EvalResultItem evaluateWithConfig(FlagConfig config, String flagKey, String hashKey,
                                              String source, String version) {
        Integer percentage = config.rolloutPercentage();
        String salt = config.salt();

        int bucket = computeBucket(hashKey, flagKey, salt, BUCKET_COUNT);
        int bucketUpper = (percentage == null) ? BUCKET_COUNT : (percentage * BUCKET_COUNT / 100);

        boolean enabled;
        if (percentage == null) {
            enabled = config.defaultValue();
        } else {
            if (percentage < 0 || percentage > 100) {
                throw new FeatFlagException(ERROR_CODE_INVALID_PERCENTAGE,
                        "Rollout percentage must be between 0 and 100: " + percentage);
            }
            enabled = bucket < bucketUpper;
        }

        if (config.type() == FlagConfig.FlagType.VARIANT && enabled) {
            String variantKey = selectVariant(config.variantWeights(), hashKey, flagKey, salt);
            Object payload = config.variantPayloads() != null ? config.variantPayloads().get(variantKey) : null;
            return EvalResultItem.variant(flagKey, true, variantKey, payload, source, version);
        }

        return EvalResultItem.success(flagKey, enabled, source, version);
    }

    private int computeBucket(String hashKey, String flagKey, String salt, int bucketCount) {
        String combined = (salt != null ? salt : "") + ":" + flagKey + ":" + hashKey;
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(combined.getBytes(StandardCharsets.UTF_8));
            int hash = 0;
            for (int i = 0; i < 4; i++) {
                hash = (hash << 8) | (digest[i] & 0xff);
            }
            return Math.abs(hash) % bucketCount;
        } catch (NoSuchAlgorithmException e) {
            throw new FeatFlagException("INTERNAL_ERROR", "MD5 not available", e);
        }
    }

    private String selectVariant(Map<String, Integer> weights, String hashKey, String flagKey, String salt) {
        int totalWeight = 0;
        for (Integer w : weights.values()) {
            if (w == null || w < 0) {
                throw new FeatFlagException(ERROR_CODE_INVALID_CONFIG, "Invalid variant weight");
            }
            totalWeight += w;
        }
        if (totalWeight == 0) {
            throw new FeatFlagException(ERROR_CODE_INVALID_CONFIG, "Total variant weight is zero");
        }

        int bucket = computeBucket(hashKey, flagKey, salt, totalWeight);
        int cumulative = 0;
        for (Map.Entry<String, Integer> entry : weights.entrySet()) {
            cumulative += entry.getValue();
            if (bucket < cumulative) {
                return entry.getKey();
            }
        }
        return weights.keySet().iterator().next();
    }

    public static int getMaxKeyLength() {
        return MAX_KEY_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }
}
