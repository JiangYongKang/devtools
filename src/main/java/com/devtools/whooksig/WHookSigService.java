package com.devtools.whooksig;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WHookSigService {

    private final Map<String, WHookSigConfig> configs = new ConcurrentHashMap<>();
    private final Map<String, Clock> clocks = new ConcurrentHashMap<>();

    /**
     * 注册配置（默认使用系统时钟）。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：不持有原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：使用 ConcurrentHashMap，线程安全。
     */
    public void registerConfig(String configId, WHookSigConfig config) {
        registerConfig(configId, config, Clock.systemUTC());
    }

    /**
     * 注册配置（支持注入时钟用于测试）。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：不持有原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：使用 ConcurrentHashMap，线程安全。
     */
    public void registerConfig(String configId, WHookSigConfig config, Clock clock) {
        if (configId == null || configId.isBlank()) {
            throw new WHookSigException("NULL_INPUT", "configId cannot be null or blank");
        }
        if (config == null) {
            throw new WHookSigException("NULL_INPUT", "config cannot be null");
        }
        configs.put(configId, config);
        if (clock != null) {
            clocks.put(configId, clock);
        } else {
            clocks.remove(configId);
        }
    }

    /**
     * 验证回调签名。
     * 常量时间比对义务：委托给 WHookSigCoreVerifier，使用 MessageDigest.isEqual。
     * 原始体引用生命周期：原始体在结果中返回，调用方负责生命周期。
     * 最坏情况规范化扫描时间上界：委托给核心验证器，O(n)。
     * 线程安全：无状态服务，线程安全。
     * 密钥轮换契约：支持多版本密钥，按配置顺序尝试，支持双活验证。
     */
    public WHookSigVerificationResult verify(
            String configId,
            Map<String, String> headers,
            byte[] rawBody
    ) {
        if (configId == null || configId.isBlank()) {
            return WHookSigVerificationResult.failure("NULL_INPUT", "configId cannot be null or blank");
        }

        WHookSigConfig config = configs.get(configId);
        if (config == null) {
            return WHookSigVerificationResult.failure("CONFIG_NOT_FOUND", "Config not found: " + configId);
        }

        Clock clock = clocks.getOrDefault(configId, Clock.systemUTC());
        WHookSigCoreVerifier verifier = new WHookSigCoreVerifier(config, clock);

        String requestedKeyVersion = headers != null ? headers.get(WHookSigConfig.KEY_VERSION_HEADER) : null;

        return verifier.verify(
                headers != null ? headers : new HashMap<>(),
                rawBody,
                requestedKeyVersion != null ? () -> requestedKeyVersion : null
        );
    }

    /**
     * 获取已注册的配置 ID 列表。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：返回副本，线程安全。
     */
    public java.util.Set<String> getConfigIds() {
        return java.util.Collections.unmodifiableSet(configs.keySet());
    }

    /**
     * 注销配置。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：使用 ConcurrentHashMap，线程安全。
     */
    public boolean unregisterConfig(String configId) {
        if (configId == null || configId.isBlank()) {
            return false;
        }
        boolean removed = configs.remove(configId) != null;
        clocks.remove(configId);
        return removed;
    }
}
