package com.devtools.circuitbox;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public class CircuitBreaker {

    private final CircuitBreakerConfig config;
    private final AtomicReference<CircuitBreakerState> state;
    private final AtomicLong lastStateChangeTimestamp;
    private final AtomicInteger consecutiveFailures;
    private final AtomicInteger windowTotalRequests;
    private final AtomicInteger windowFailureRequests;
    private final AtomicInteger halfOpenPermittedUsed;

    public CircuitBreaker(CircuitBreakerConfig config) {
        this.config = config;
        this.state = new AtomicReference<>(CircuitBreakerState.CLOSED);
        this.lastStateChangeTimestamp = new AtomicLong(System.currentTimeMillis());
        this.consecutiveFailures = new AtomicInteger(0);
        this.windowTotalRequests = new AtomicInteger(0);
        this.windowFailureRequests = new AtomicInteger(0);
        this.halfOpenPermittedUsed = new AtomicInteger(0);
    }

    /**
     * 判断是否允许请求通过。
     * 并发下计数为近似值，最坏情况状态查找为 O(1)。
     * 半开阶段使用 CAS 确保只有配置数量的请求能通过，避免无界放行。
     * 每键独立熔断器，线程安全。
     * 
     * @return 是否允许通过
     */
    public boolean isPermitted() {
        CircuitBreakerState currentState = state.get();

        if (currentState == CircuitBreakerState.CLOSED) {
            return true;
        }

        if (currentState == CircuitBreakerState.OPEN) {
            long now = System.currentTimeMillis();
            long waitDuration = config.waitDurationInOpenStateMs();
            long elapsed = now - lastStateChangeTimestamp.get();

            if (elapsed >= waitDuration) {
                if (state.compareAndSet(CircuitBreakerState.OPEN, CircuitBreakerState.HALF_OPEN)) {
                    lastStateChangeTimestamp.set(now);
                    halfOpenPermittedUsed.set(0);
                }
            } else {
                return false;
            }
        }

        if (state.get() == CircuitBreakerState.HALF_OPEN) {
            int permitted = config.halfOpenPermittedCount();
            while (true) {
                int current = halfOpenPermittedUsed.get();
                if (current >= permitted) {
                    return false;
                }
                if (halfOpenPermittedUsed.compareAndSet(current, current + 1)) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * 记录成功调用并更新状态机。
     * 并发下计数为近似值，统计窗口为滑动窗口（总请求数固定大小）。
     * 状态迁移规则：
     * - CLOSED 态：成功后重置连续失败计数，窗口计数累加但不改变状态
     * - HALF_OPEN 态：所有半开许可的请求都成功则迁移到 CLOSED，重置所有统计
     * - OPEN 态：不应该收到成功调用，忽略
     * 每键独立熔断器，线程安全。
     */
    public void onSuccess() {
        CircuitBreakerState currentState = state.get();

        if (currentState == CircuitBreakerState.CLOSED) {
            consecutiveFailures.set(0);
            incrementWindowTotal();
            return;
        }

        if (currentState == CircuitBreakerState.HALF_OPEN) {
            int used = halfOpenPermittedUsed.decrementAndGet();
            if (used <= 0) {
                if (state.compareAndSet(CircuitBreakerState.HALF_OPEN, CircuitBreakerState.CLOSED)) {
                    lastStateChangeTimestamp.set(System.currentTimeMillis());
                    resetStats();
                }
            }
        }
    }

    /**
     * 记录失败调用并更新状态机。
     * 并发下计数为近似值，最坏情况状态查找为 O(1)。
     * 状态迁移规则：
     * - CLOSED 态：检查是否触发阈值，触发则迁移到 OPEN
     * - HALF_OPEN 态：任一失败立即迁移到 OPEN，重置半开计数
     * - OPEN 态：不应该收到失败调用，忽略
     * 每键独立熔断器，线程安全。
     */
    public void onFailure() {
        CircuitBreakerState currentState = state.get();

        if (currentState == CircuitBreakerState.CLOSED) {
            incrementWindowTotal();
            incrementWindowFailure();
            consecutiveFailures.incrementAndGet();

            if (shouldTransitionToOpen()) {
                if (state.compareAndSet(CircuitBreakerState.CLOSED, CircuitBreakerState.OPEN)) {
                    lastStateChangeTimestamp.set(System.currentTimeMillis());
                }
            }
            return;
        }

        if (currentState == CircuitBreakerState.HALF_OPEN) {
            if (state.compareAndSet(CircuitBreakerState.HALF_OPEN, CircuitBreakerState.OPEN)) {
                lastStateChangeTimestamp.set(System.currentTimeMillis());
                halfOpenPermittedUsed.set(0);
            }
        }
    }

    /**
     * 获取当前状态。
     * 并发下状态可能瞬时变化，返回值为快照。
     * 最坏情况状态查找为 O(1)。
     * 每键独立熔断器，线程安全。
     * 
     * @return 当前状态
     */
    public CircuitBreakerState getState() {
        return state.get();
    }

    /**
     * 获取当前配置。
     * 每键独立熔断器，配置不可变。
     * 
     * @return 配置
     */
    public CircuitBreakerConfig getConfig() {
        return config;
    }

    /**
     * 获取连续失败计数。
     * 并发下为近似值，用于调试和监控。
     * 
     * @return 连续失败次数
     */
    public int getConsecutiveFailures() {
        return consecutiveFailures.get();
    }

    /**
     * 获取当前窗口总请求数。
     * 并发下为近似值。
     * 
     * @return 窗口内总请求数
     */
    public int getWindowTotalRequests() {
        return windowTotalRequests.get();
    }

    /**
     * 获取当前窗口失败请求数。
     * 并发下为近似值。
     * 
     * @return 窗口内失败请求数
     */
    public int getWindowFailureRequests() {
        return windowFailureRequests.get();
    }

    /**
     * 强制重置熔断器到 CLOSED 态，重置所有统计。
     * 用于测试或手动干预。
     * 每键独立熔断器，线程安全。
     */
    public void reset() {
        state.set(CircuitBreakerState.CLOSED);
        lastStateChangeTimestamp.set(System.currentTimeMillis());
        resetStats();
    }

    private boolean shouldTransitionToOpen() {
        if (config.failureType() == FailureType.CONSECUTIVE_FAILURES) {
            return consecutiveFailures.get() >= config.consecutiveFailureThreshold();
        } else {
            int total = windowTotalRequests.get();
            if (total < config.windowSize()) {
                return false;
            }
            int failures = windowFailureRequests.get();
            double rate = (double) failures / total;
            return rate >= config.failureRateThreshold();
        }
    }

    private void incrementWindowTotal() {
        while (true) {
            int current = windowTotalRequests.get();
            int windowSize = config.windowSize();
            int newTotal;
            int newFailures;

            if (current >= windowSize) {
                newTotal = 1;
                newFailures = 0;
            } else {
                newTotal = current + 1;
                newFailures = windowFailureRequests.get();
            }

            if (windowTotalRequests.compareAndSet(current, newTotal)) {
                if (current >= windowSize) {
                    windowFailureRequests.set(newFailures);
                }
                break;
            }
        }
    }

    private void incrementWindowFailure() {
        windowFailureRequests.incrementAndGet();
    }

    private void resetStats() {
        consecutiveFailures.set(0);
        windowTotalRequests.set(0);
        windowFailureRequests.set(0);
        halfOpenPermittedUsed.set(0);
    }
}
