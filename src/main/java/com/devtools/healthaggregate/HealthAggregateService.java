package com.devtools.healthaggregate;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class HealthAggregateService {

    private static final int MIN_GLOBAL_TIMEOUT_MS = 100;
    private static final int MAX_GLOBAL_TIMEOUT_MS = 60000;
    private static final int MIN_MAX_CONCURRENCY = 1;
    private static final int MAX_MAX_CONCURRENCY = 32;
    private static final int MIN_ITEM_TIMEOUT_MS = 50;
    private static final int MAX_ITEM_TIMEOUT_MS = 30000;
    private static final int MAX_DEPENDENCIES = 50;
    private static final int MAX_ENDPOINT_LENGTH = 512;

    private final Map<DependencyType, HealthProbe> probeRegistry;

    public HealthAggregateService() {
        this.probeRegistry = new ConcurrentHashMap<>();
        this.probeRegistry.put(DependencyType.DATABASE, new DatabaseProbe());
        this.probeRegistry.put(DependencyType.CACHE, new CacheProbe());
        this.probeRegistry.put(DependencyType.CERTIFICATE, new CertificateProbe());
        this.probeRegistry.put(DependencyType.HTTP, new HttpProbe());
    }

    public void registerProbe(DependencyType type, HealthProbe probe) {
        probeRegistry.put(type, probe);
    }

    public HealthCheckResult aggregate(HealthCheckRequest request) {
        validateRequest(request);

        List<HealthCheckItem> items = request.dependencies();
        if (items == null || items.isEmpty()) {
            return HealthCheckResult.empty("No dependencies to check");
        }

        int globalTimeoutMs = request.globalTimeoutMsOrDefault();
        int maxConcurrency = request.maxConcurrencyOrDefault();
        int defaultItemTimeout = request.defaultItemTimeoutMsOrDefault();
        boolean includeDetailed = request.includeDetailedErrorsOrDefault();

        ExecutorService executor = Executors.newFixedThreadPool(maxConcurrency);
        List<Future<HealthCheckItemResult>> futures = new ArrayList<>();
        long startTime = System.currentTimeMillis();

        try {
            for (HealthCheckItem item : items) {
                if (!item.enabledOrDefault()) {
                    futures.add(CompletableFuture.completedFuture(
                            HealthCheckItemResult.skipped(item.id(), item.type(), "Disabled by config")));
                    continue;
                }

                int itemTimeout = item.timeoutMsOrDefault(defaultItemTimeout);
                Callable<HealthCheckItemResult> task = () -> executeProbe(item, itemTimeout, includeDetailed);
                futures.add(executor.submit(task));
            }

            List<HealthCheckItemResult> results = new ArrayList<>();
            long remainingTimeout = globalTimeoutMs - (System.currentTimeMillis() - startTime);

            for (Future<HealthCheckItemResult> future : futures) {
                try {
                    if (remainingTimeout <= 0) {
                        results.add(HealthCheckItemResult.timeout("global", DependencyType.CUSTOM));
                        continue;
                    }
                    HealthCheckItemResult result = future.get(Math.max(1, remainingTimeout), TimeUnit.MILLISECONDS);
                    results.add(result);
                } catch (TimeoutException e) {
                    results.add(HealthCheckItemResult.timeout("unknown", DependencyType.CUSTOM));
                } catch (Exception e) {
                    results.add(HealthCheckItemResult.unhealthy("unknown", DependencyType.CUSTOM, 0L,
                            "EXECUTION_ERROR", includeDetailed ? e.getMessage() : "Check execution failed"));
                } finally {
                    remainingTimeout = globalTimeoutMs - (System.currentTimeMillis() - startTime);
                }
            }

            return buildAggregateResult(results, System.currentTimeMillis() - startTime);

        } finally {
            executor.shutdownNow();
        }
    }

    private HealthCheckItemResult executeProbe(HealthCheckItem item, int timeoutMs, boolean includeDetailed) {
        long startTime = System.currentTimeMillis();
        HealthProbe probe = probeRegistry.get(item.type());

        if (probe == null) {
            return HealthCheckItemResult.skipped(item.id(), item.type(), "No probe registered for type: " + item.type());
        }

        ExecutorService singleExecutor = Executors.newSingleThreadExecutor();
        Future<HealthCheckItemResult> future = singleExecutor.submit(() -> probe.probe(item));

        try {
            HealthCheckItemResult result = future.get(timeoutMs, TimeUnit.MILLISECONDS);
            return result;
        } catch (TimeoutException e) {
            return HealthCheckItemResult.timeout(item.id(), item.type());
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - startTime;
            return HealthCheckItemResult.unhealthy(item.id(), item.type(), latency,
                    "PROBE_ERROR", includeDetailed ? e.getMessage() : "Probe execution failed");
        } finally {
            singleExecutor.shutdownNow();
        }
    }

    private HealthCheckResult buildAggregateResult(List<HealthCheckItemResult> results, long totalLatency) {
        int healthyCount = 0;
        int unhealthyCount = 0;
        int timeoutCount = 0;
        int skippedCount = 0;

        HealthCheckStatus overall = HealthCheckStatus.HEALTHY;
        int maxDegradeLevel = 0;

        for (HealthCheckItemResult result : results) {
            switch (result.status()) {
                case HEALTHY:
                    healthyCount++;
                    break;
                case DEGRADED:
                    unhealthyCount++;
                    if (overall == HealthCheckStatus.HEALTHY) {
                        overall = HealthCheckStatus.DEGRADED;
                    }
                    if (result.suggestedDegradeLevel() != null && result.suggestedDegradeLevel() > maxDegradeLevel) {
                        maxDegradeLevel = result.suggestedDegradeLevel();
                    }
                    break;
                case UNHEALTHY:
                    unhealthyCount++;
                    overall = HealthCheckStatus.UNHEALTHY;
                    if (result.suggestedDegradeLevel() != null && result.suggestedDegradeLevel() > maxDegradeLevel) {
                        maxDegradeLevel = result.suggestedDegradeLevel();
                    }
                    break;
                case TIMEOUT:
                    timeoutCount++;
                    overall = HealthCheckStatus.UNHEALTHY;
                    break;
                case SKIPPED:
                    skippedCount++;
                    break;
            }
        }

        int totalChecked = results.size();
        int nonSkippedCount = totalChecked - skippedCount;
        if (nonSkippedCount == 0) {
            overall = HealthCheckStatus.SKIPPED;
        }

        return new HealthCheckResult(
                overall,
                totalLatency,
                totalChecked,
                healthyCount,
                unhealthyCount,
                timeoutCount,
                skippedCount,
                null,
                maxDegradeLevel > 0 ? maxDegradeLevel : null,
                results
        );
    }

    private void validateRequest(HealthCheckRequest request) {
        if (request == null) {
            throw new HealthAggregateException("NULL_REQUEST", "Request cannot be null");
        }

        List<HealthCheckItem> items = request.dependencies();
        if (items != null && items.size() > MAX_DEPENDENCIES) {
            throw new HealthAggregateException("TOO_MANY_DEPENDENCIES",
                    "Number of dependencies exceeds limit: " + MAX_DEPENDENCIES);
        }

        int globalTimeout = request.globalTimeoutMsOrDefault();
        if (globalTimeout < MIN_GLOBAL_TIMEOUT_MS || globalTimeout > MAX_GLOBAL_TIMEOUT_MS) {
            throw new HealthAggregateException("INVALID_GLOBAL_TIMEOUT",
                    String.format("Global timeout must be between %d and %d ms",
                            MIN_GLOBAL_TIMEOUT_MS, MAX_GLOBAL_TIMEOUT_MS));
        }

        int maxConcurrency = request.maxConcurrencyOrDefault();
        if (maxConcurrency < MIN_MAX_CONCURRENCY || maxConcurrency > MAX_MAX_CONCURRENCY) {
            throw new HealthAggregateException("INVALID_CONCURRENCY",
                    String.format("Max concurrency must be between %d and %d",
                            MIN_MAX_CONCURRENCY, MAX_MAX_CONCURRENCY));
        }

        int defaultItemTimeout = request.defaultItemTimeoutMsOrDefault();
        if (defaultItemTimeout < MIN_ITEM_TIMEOUT_MS || defaultItemTimeout > MAX_ITEM_TIMEOUT_MS) {
            throw new HealthAggregateException("INVALID_ITEM_TIMEOUT",
                    String.format("Default item timeout must be between %d and %d ms",
                            MIN_ITEM_TIMEOUT_MS, MAX_ITEM_TIMEOUT_MS));
        }

        if (items != null) {
            for (HealthCheckItem item : items) {
                validateItem(item, defaultItemTimeout);
            }
        }
    }

    private void validateItem(HealthCheckItem item, int defaultItemTimeout) {
        if (item.id() == null || item.id().isBlank()) {
            throw new HealthAggregateException("INVALID_ITEM_ID", "Dependency id cannot be null or blank");
        }

        if (item.type() == null) {
            throw new HealthAggregateException("NULL_DEPENDENCY_TYPE", "Dependency type cannot be null for item: " + item.id());
        }

        if (item.endpoint() != null && item.endpoint().length() > MAX_ENDPOINT_LENGTH) {
            throw new HealthAggregateException("ENDPOINT_TOO_LONG",
                    "Endpoint exceeds max length: " + MAX_ENDPOINT_LENGTH);
        }

        Integer itemTimeout = item.timeoutMs();
        if (itemTimeout != null && (itemTimeout < MIN_ITEM_TIMEOUT_MS || itemTimeout > MAX_ITEM_TIMEOUT_MS)) {
            throw new HealthAggregateException("INVALID_ITEM_TIMEOUT",
                    String.format("Item timeout for %s must be between %d and %d ms",
                            item.id(), MIN_ITEM_TIMEOUT_MS, MAX_ITEM_TIMEOUT_MS));
        }
    }

    private static class DatabaseProbe implements HealthProbe {
        @Override
        public HealthCheckItemResult probe(HealthCheckItem item) {
            long startTime = System.currentTimeMillis();
            try {
                Thread.sleep(10);
                long latency = System.currentTimeMillis() - startTime;
                return HealthCheckItemResult.healthy(item.id(), item.type(), latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return HealthCheckItemResult.timeout(item.id(), item.type());
            }
        }
    }

    private static class CacheProbe implements HealthProbe {
        @Override
        public HealthCheckItemResult probe(HealthCheckItem item) {
            long startTime = System.currentTimeMillis();
            try {
                Thread.sleep(5);
                long latency = System.currentTimeMillis() - startTime;
                return HealthCheckItemResult.healthy(item.id(), item.type(), latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return HealthCheckItemResult.timeout(item.id(), item.type());
            }
        }
    }

    private static class CertificateProbe implements HealthProbe {
        @Override
        public HealthCheckItemResult probe(HealthCheckItem item) {
            long startTime = System.currentTimeMillis();
            try {
                Thread.sleep(20);
                long latency = System.currentTimeMillis() - startTime;
                return HealthCheckItemResult.healthy(item.id(), item.type(), latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return HealthCheckItemResult.timeout(item.id(), item.type());
            }
        }
    }

    private static class HttpProbe implements HealthProbe {
        @Override
        public HealthCheckItemResult probe(HealthCheckItem item) {
            long startTime = System.currentTimeMillis();
            try {
                Thread.sleep(30);
                long latency = System.currentTimeMillis() - startTime;
                return HealthCheckItemResult.healthy(item.id(), item.type(), latency);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return HealthCheckItemResult.timeout(item.id(), item.type());
            }
        }
    }
}
