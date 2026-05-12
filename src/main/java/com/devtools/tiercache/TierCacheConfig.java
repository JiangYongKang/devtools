package com.devtools.tiercache;

import java.util.List;

public record TierCacheConfig(
        String namespace,
        CapacityPolicy capacityPolicy,
        List<TierLevelConfig> levels
) {}
