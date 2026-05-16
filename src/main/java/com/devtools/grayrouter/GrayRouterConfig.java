package com.devtools.grayrouter;

import java.util.List;
import java.util.Map;

public record GrayRouterConfig(
        String routeKey,
        String namespace,
        String version,
        String salt,
        Map<String, Integer> targetPercentages,
        List<String> whitelist,
        List<String> blacklist,
        String defaultTarget
) {
    public GrayRouterConfig {
        if (routeKey == null || routeKey.isBlank()) {
            throw new GrayRouterException("INVALID_CONFIG", "routeKey cannot be blank");
        }
        if (targetPercentages == null || targetPercentages.isEmpty()) {
            throw new GrayRouterException("INVALID_CONFIG", "targetPercentages cannot be empty");
        }
        int totalPercentage = targetPercentages.values().stream().mapToInt(Integer::intValue).sum();
        if (totalPercentage != 10000) {
            throw new GrayRouterException("INVALID_PERCENTAGE",
                    "Total percentage must be exactly 10000 (0.01% precision), got: " + totalPercentage);
        }
        for (Map.Entry<String, Integer> entry : targetPercentages.entrySet()) {
            if (entry.getValue() < 0) {
                throw new GrayRouterException("INVALID_PERCENTAGE",
                        "Percentage cannot be negative for target: " + entry.getKey());
            }
        }
    }
}
