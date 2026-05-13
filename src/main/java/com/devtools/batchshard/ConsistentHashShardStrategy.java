package com.devtools.batchshard;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConsistentHashShardStrategy implements ShardStrategy {

    private static final String ERROR_CODE_INTERNAL_ERROR = "INTERNAL_ERROR";

    public ConsistentHashShardStrategy() {
    }

    @Override
    public <T> List<BatchShard<T>> partition(List<BatchShardElement<T>> elements, int targetShardCount, String salt) {
        if (elements == null || elements.isEmpty()) {
            return List.of();
        }

        Map<String, List<BatchShardElement<T>>> bucketMap = new HashMap<>();

        for (BatchShardElement<T> element : elements) {
            String shardKey = element.shardKey();
            int shardIndex = computeShardIndex(shardKey, targetShardCount, salt);
            String bucketKey = String.valueOf(shardIndex);
            bucketMap.computeIfAbsent(bucketKey, k -> new ArrayList<>()).add(element);
        }

        List<BatchShard<T>> result = new ArrayList<>(targetShardCount);
        for (int i = 0; i < targetShardCount; i++) {
            String bucketKey = String.valueOf(i);
            List<BatchShardElement<T>> bucketElements = bucketMap.getOrDefault(bucketKey, List.of());
            result.add(new BatchShard<>(i, "shard_" + i, bucketElements));
        }

        return result;
    }

    private int computeShardIndex(String shardKey, int shardCount, String salt) {
        String combined = salt + ":" + shardKey;
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(combined.getBytes(StandardCharsets.UTF_8));
            int hash = 0;
            for (int i = 0; i < 4; i++) {
                hash = (hash << 8) | (digest[i] & 0xff);
            }
            return Math.abs(hash) % shardCount;
        } catch (NoSuchAlgorithmException e) {
            throw new BatchShardException(ERROR_CODE_INTERNAL_ERROR, "MD5 not available", e);
        }
    }
}
