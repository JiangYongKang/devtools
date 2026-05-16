package com.devtools.logringbuffer;

import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

/**
 * Spring 门面类，封装核心 LogRingBufferService 的生命周期。
 * 内存屏障：依赖 Spring 单例语义安全发布。
 * 伪共享：无额外共享状态。
 * 竞争上界：委托给底层服务。
 */
@Service
public class LogRingBufferFacade {

    private final LogRingBufferConfig defaultConfig;
    private volatile LogRingBufferService service;

    /**
     * 构造函数，使用默认配置。
     * 内存屏障：final 字段安全发布。
     * 伪共享：无。
     * 竞争上界：无并发。
     */
    public LogRingBufferFacade() {
        this.defaultConfig = LogRingBufferConfig.builder().build();
    }

    /**
     * 初始化服务实例。
     * 内存屏障：volatile 写保证下游可见。
     * 伪共享：无。
     * 竞争上界：Spring 单线程初始化。
     */
    @PostConstruct
    public void init() {
        this.service = new LogRingBufferService(defaultConfig);
    }

    /**
     * 非阻塞写入。
     * 内存屏障：委托给底层服务的 CAS 语义。
     * 伪共享：委托给底层服务。
     * 竞争上界：与底层服务相同，O(N) 次 CAS。
     */
    public WriteResult writeNonBlocking(LogEntry entry) {
        return service.writeNonBlocking(entry);
    }

    /**
     * 带超时阻塞写入。
     * 内存屏障：委托给底层服务。
     * 伪共享：委托给底层服务。
     * 竞争上界：受超时限制。
     */
    public WriteResult writeBlockingWithTimeout(LogEntry entry, long timeoutMs) {
        return service.writeBlockingWithTimeout(entry, timeoutMs);
    }

    /**
     * 取快照。
     * 内存屏障：委托给底层服务。
     * 伪共享：委托给底层服务。
     * 竞争上界：弱一致 O(1)，强一致 O(N)。
     */
    public SnapshotResult takeSnapshot(ConsistencyLevel level) {
        return service.takeSnapshot(level);
    }

    /**
     * 获取指标。
     * 内存屏障：原子读取。
     * 伪共享：读取缓存行。
     * 竞争上界：无写入。
     */
    public BufferMetrics getMetrics() {
        return service.getMetrics();
    }

    /**
     * 获取默认配置。
     * 内存屏障：final 字段安全发布。
     * 伪共享：无。
     * 竞争上界：无。
     */
    public LogRingBufferConfig getDefaultConfig() {
        return defaultConfig;
    }

    /**
     * 获取底层服务（供测试用）。
     * 内存屏障：volatile 读。
     * 伪共享：无。
     * 竞争上界：无。
     */
    public LogRingBufferService getUnderlyingService() {
        return service;
    }
}
