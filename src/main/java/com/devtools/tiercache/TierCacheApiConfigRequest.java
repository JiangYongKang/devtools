package com.devtools.tiercache;

import java.util.List;

public record TierCacheApiConfigRequest(
        String namespace,
        String capacityPolicy,
        List<TierCacheApiLevelConfig> levels
) {

    public TierCacheConfig toServiceConfig() {
        CapacityPolicy policy = CapacityPolicy.valueOf(capacityPolicy.trim().toUpperCase());
        List<TierLevelConfig> levelConfigs = levels.stream()
                .map(level -> new TierLevelConfig(level.ttlMillis(), level.capacity()))
                .toList();
        return new TierCacheConfig(namespace, policy, levelConfigs);
    }
}
