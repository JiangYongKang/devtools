package com.devtools.circuitbox;

import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

@Service
public class CircuitBreakerService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_KEY = "INVALID_KEY";

    private final ConcurrentHashMap<String, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    public static void validateConfig(CircuitBreakerConfig config) {
        if (config.key() == null || config.key().isBlank()) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Key cannot be null or blank");
        }
        if (config.key().length() > 255) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY,
                    "Key length exceeds maximum (255): " + config.key().length());
        }
        if (config.failureType() == null) {
            throw new CircuitBreakerException(ERROR_CODE_NULL_INPUT, "Failure type cannot be null");
        }
        if (config.windowSize() == null || config.windowSize() < 1) {
            throw new CircuitBreakerException("INVALID_WINDOW_SIZE",
                    "Window size must be at least 1: " + config.windowSize());
        }
        if (config.windowSize() > 1000) {
            throw new CircuitBreakerException("INVALID_WINDOW_SIZE",
                    "Window size exceeds maximum (1000): " + config.windowSize());
        }
        if (config.halfOpenPermittedCount() == null || config.halfOpenPermittedCount() < 1) {
            throw new CircuitBreakerException("INVALID_HALF_OPEN_COUNT",
                    "Half open permitted count must be at least 1: " + config.halfOpenPermittedCount());
        }
        if (config.halfOpenPermittedCount() > 100) {
            throw new CircuitBreakerException("INVALID_HALF_OPEN_COUNT",
                    "Half open permitted count exceeds maximum (100): " + config.halfOpenPermittedCount());
        }
        if (config.waitDurationInOpenStateMs() == null || config.waitDurationInOpenStateMs() < 1) {
            throw new CircuitBreakerException("INVALID_WAIT_DURATION",
                    "Wait duration in open state must be at least 1ms: " + config.waitDurationInOpenStateMs());
        }
        if (config.waitDurationInOpenStateMs() > 3_600_000L) {
            throw new CircuitBreakerException("INVALID_WAIT_DURATION",
                    "Wait duration in open state exceeds maximum (3600000ms): " + config.waitDurationInOpenStateMs());
        }

        if (config.failureType() == FailureType.FAILURE_RATE) {
            if (config.failureRateThreshold() == null) {
                throw new CircuitBreakerException(ERROR_CODE_NULL_INPUT,
                        "Failure rate threshold cannot be null when using FAILURE_RATE");
            }
            if (config.failureRateThreshold() <= 0.0 || config.failureRateThreshold() > 1.0) {
                throw new CircuitBreakerException("INVALID_FAILURE_RATE",
                        "Failure rate threshold must be between 0.0 (exclusive) and 1.0 (inclusive): "
                                + config.failureRateThreshold());
            }
        } else if (config.failureType() == FailureType.CONSECUTIVE_FAILURES) {
            if (config.consecutiveFailureThreshold() == null || config.consecutiveFailureThreshold() < 1) {
                throw new CircuitBreakerException("INVALID_CONSECUTIVE_THRESHOLD",
                        "Consecutive failure threshold must be at least 1: " + config.consecutiveFailureThreshold());
            }
            if (config.consecutiveFailureThreshold() > 1000) {
                throw new CircuitBreakerException("INVALID_CONSECUTIVE_THRESHOLD",
                        "Consecutive failure threshold exceeds maximum (1000): " + config.consecutiveFailureThreshold());
            }
        }
    }

    /**
     * 创建或获取熔断器。
     * 每键独立熔断器，使用 ConcurrentHashMap 保证线程安全。
     * 并发下计数为近似值，最坏情况状态查找为 O(1)。
     * 
     * @param config 熔断器配置
     * @return 熔断器结果
     */
    public CircuitBreakerResult getOrCreate(CircuitBreakerConfig config) {
        if (config == null) {
            throw new CircuitBreakerException(ERROR_CODE_NULL_INPUT, "Config cannot be null");
        }

        validateConfig(config);

        String key = config.key();
        CircuitBreaker breaker = circuitBreakers.computeIfAbsent(key, k -> new CircuitBreaker(config));
        return buildResult(breaker, false, false, false);
    }

    /**
     * 尝试获取请求许可。
     * 每键独立熔断器，线程安全。
     * 并发下计数为近似值，最坏情况状态查找为 O(1)。
     * 
     * @param key 熔断器标识
     * @return 熔断器结果
     */
    public CircuitBreakerResult acquire(String key) {
        if (key == null || key.isBlank()) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Key cannot be null or blank");
        }

        CircuitBreaker breaker = circuitBreakers.get(key);
        if (breaker == null) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Circuit breaker not found for key: " + key);
        }

        boolean permitted = breaker.isPermitted();
        return buildResult(breaker, permitted, false, false);
    }

    /**
     * 记录成功调用。
     * 每键独立熔断器，线程安全。
     * 状态迁移规则：
     * - CLOSED：成功后重置连续失败计数
     * - HALF_OPEN：所有半开许可的请求都成功则迁移到 CLOSED
     * 并发下计数为近似值。
     * 
     * @param key 熔断器标识
     * @return 熔断器结果
     */
    public CircuitBreakerResult recordSuccess(String key) {
        if (key == null || key.isBlank()) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Key cannot be null or blank");
        }

        CircuitBreaker breaker = circuitBreakers.get(key);
        if (breaker == null) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Circuit breaker not found for key: " + key);
        }

        CircuitBreakerState beforeState = breaker.getState();
        breaker.onSuccess();
        CircuitBreakerState afterState = breaker.getState();

        boolean stateChanged = beforeState != afterState;
        return buildResult(breaker, true, true, stateChanged);
    }

    /**
     * 记录失败调用。
     * 每键独立熔断器，线程安全。
     * 状态迁移规则：
     * - CLOSED：检查是否触发阈值，触发则迁移到 OPEN
     * - HALF_OPEN：任一失败立即迁移到 OPEN
     * 并发下计数为近似值，最坏情况状态查找为 O(1)。
     * 
     * @param key 熔断器标识
     * @return 熔断器结果
     */
    public CircuitBreakerResult recordFailure(String key) {
        if (key == null || key.isBlank()) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Key cannot be null or blank");
        }

        CircuitBreaker breaker = circuitBreakers.get(key);
        if (breaker == null) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Circuit breaker not found for key: " + key);
        }

        CircuitBreakerState beforeState = breaker.getState();
        breaker.onFailure();
        CircuitBreakerState afterState = breaker.getState();

        boolean stateChanged = beforeState != afterState;
        return buildResult(breaker, true, false, stateChanged);
    }

    /**
     * 重置熔断器到 CLOSED 态。
     * 每键独立熔断器，线程安全。
     * 
     * @param key 熔断器标识
     * @return 熔断器结果
     */
    public CircuitBreakerResult reset(String key) {
        if (key == null || key.isBlank()) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Key cannot be null or blank");
        }

        CircuitBreaker breaker = circuitBreakers.get(key);
        if (breaker == null) {
            throw new CircuitBreakerException(ERROR_CODE_INVALID_KEY, "Circuit breaker not found for key: " + key);
        }

        breaker.reset();
        return buildResult(breaker, true, false, true);
    }

    private CircuitBreakerResult buildResult(CircuitBreaker breaker, boolean permitted,
            boolean isSuccess, boolean stateChanged) {
        CircuitBreakerConfig config = breaker.getConfig();
        return new CircuitBreakerResult(
                config.key(),
                config.failureType(),
                breaker.getState(),
                permitted,
                isSuccess,
                stateChanged,
                breaker.getConsecutiveFailures(),
                breaker.getWindowTotalRequests(),
                breaker.getWindowFailureRequests()
        );
    }
}
