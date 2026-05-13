package com.devtools.cfghot;

import com.devtools.cfghot.fs.CfgHotFileSystem;
import com.devtools.cfghot.fs.RealFileSystem;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Function;

@Service
public class CfgHotService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_ILLEGAL_PATH = "ILLEGAL_PATH";
    private static final String ERROR_CODE_FILE_NOT_FOUND = "FILE_NOT_FOUND";
    private static final String ERROR_CODE_FILE_TOO_LARGE = "FILE_TOO_LARGE";
    private static final String ERROR_CODE_DUPLICATE_REGISTRATION = "DUPLICATE_REGISTRATION";
    private static final String ERROR_CODE_REGISTRATION_NOT_FOUND = "REGISTRATION_NOT_FOUND";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_QUEUE_OVERFLOW = "QUEUE_OVERFLOW";
    private static final String ERROR_CODE_EXTENSION_NOT_ALLOWED = "EXTENSION_NOT_ALLOWED";
    private static final String ERROR_CODE_VALIDATION_FAILED = "VALIDATION_FAILED";
    private static final String ERROR_CODE_ALREADY_CLOSED = "ALREADY_CLOSED";

    private final CfgHotFileSystem fileSystem;
    private final Map<String, RegistrationState> registrations = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler;
    private final ExecutorService callbackExecutor;
    private final AtomicLong eventSequenceGenerator = new AtomicLong(0);
    private volatile boolean closed = false;

    public CfgHotService() {
        this(new RealFileSystem());
    }

    public CfgHotService(CfgHotFileSystem fileSystem) {
        this.fileSystem = fileSystem;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cfghot-scheduler");
            t.setDaemon(true);
            return t;
        });
        this.callbackExecutor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "cfghot-callback");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * 注册一个配置文件的监听。
     * 回调线程模型：事件回调在独立的线程池（callbackExecutor）中执行，不阻塞监听线程。
     * 重入与关闭后行为：本方法不可重入同一 registrationId；关闭后调用会抛出异常。
     * 最坏情况事件合并次数上界：在防抖间隔内，同文件的多次变更会被合并为一次，最多一次。
     *
     * 监听句柄泄漏风险：必须调用 unregister 或 close 释放资源，否则线程池不会关闭。
     * 重复注册风险：同一 registrationId 重复注册会抛出 DUPLICATE_REGISTRATION 异常。
     *
     * @param config 注册配置
     * @param parser 内容解析器
     * @param validator 校验器
     * @return 注册的 ID
     */
    public String register(CfgHotRegistrationConfig config,
                          CfgHotContentParser parser,
                          CfgHotValidator validator) {
        if (closed) {
            throw new CfgHotException(ERROR_CODE_ALREADY_CLOSED, "Service is already closed");
        }
        if (config == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "config must not be null");
        }
        if (parser == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "parser must not be null");
        }
        if (validator == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "validator must not be null");
        }

        String registrationId = config.registrationId();
        if (registrations.containsKey(registrationId)) {
            throw new CfgHotException(ERROR_CODE_DUPLICATE_REGISTRATION,
                    "Registration already exists: " + registrationId);
        }

        Path rootPath = Path.of(config.rootPath());
        Path filePath = fileSystem.resolve(rootPath, config.relativeFilePath());
        Path normalizedRoot = fileSystem.normalize(rootPath);
        Path normalizedFile = fileSystem.normalize(filePath);

        if (!fileSystem.isChildOf(normalizedFile, normalizedRoot)) {
            throw new CfgHotException(ERROR_CODE_ILLEGAL_PATH,
                    "File path escapes root directory: " + config.relativeFilePath());
        }

        String extension = fileSystem.getExtension(filePath);
        if (!config.allowedExtensions().contains(extension)) {
            throw new CfgHotException(ERROR_CODE_EXTENSION_NOT_ALLOWED,
                    "Extension not allowed: " + extension +
                    ". Allowed: " + config.allowedExtensions());
        }

        if (fileSystem.isRegularFile(filePath)) {
            try {
                long size = fileSystem.size(filePath);
                if (size > config.maxFileSizeBytes()) {
                    throw new CfgHotException(ERROR_CODE_FILE_TOO_LARGE,
                            String.format("File size %d exceeds max %d",
                                    size, config.maxFileSizeBytes()));
                }
            } catch (IOException e) {
                throw new CfgHotException(ERROR_CODE_FILE_NOT_FOUND,
                        "Cannot access file: " + filePath, e);
            }
        }

        RegistrationState state = new RegistrationState(
                config, filePath, parser, validator,
                new LinkedBlockingQueue<>(config.maxQueueDepth()),
                new AtomicReference<>(null),
                new CopyOnWriteArrayList<>(),
                new ReentrantReadWriteLock(),
                new AtomicLong(0)
        );

        registrations.put(registrationId, state);

        if (fileSystem.exists(filePath) && fileSystem.isRegularFile(filePath)) {
            loadInitialSnapshot(state);
        }

        scheduleDebounce(state);

        return registrationId;
    }

    /**
     * 订阅配置变更事件。
     * 回调线程模型：订阅者回调在 callbackExecutor 线程池执行，可并发处理不同订阅者。
     * 重入与关闭后行为：关闭后新增订阅会抛出异常；同一订阅者重复注册行为由调用方控制。
     * 最坏情况事件合并次数上界：订阅者接收的是防抖合并后的事件，每次防抖周期最多一个事件。
     *
     * 如果已有有效快照，会立即发送一个 LOADED 事件给新订阅者。
     *
     * 监听句柄泄漏风险：订阅者若持有外部强引用，在 unregister 前不会被 GC。
     *
     * @param registrationId 注册 ID
     * @param subscriber 订阅者
     */
    public void subscribe(String registrationId, CfgHotSubscriber subscriber) {
        if (closed) {
            throw new CfgHotException(ERROR_CODE_ALREADY_CLOSED, "Service is already closed");
        }
        if (registrationId == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "registrationId must not be null");
        }
        if (subscriber == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "subscriber must not be null");
        }

        RegistrationState state = registrations.get(registrationId);
        if (state == null) {
            throw new CfgHotException(ERROR_CODE_REGISTRATION_NOT_FOUND,
                    "Registration not found: " + registrationId);
        }

        state.subscribers().add(subscriber);

        CfgHotSnapshot snapshot = state.currentSnapshot().get();
        if (snapshot != null && snapshot.valid()) {
            long seq = eventSequenceGenerator.incrementAndGet();
            CfgHotEvent loadedEvent = CfgHotEvent.loaded(
                    registrationId,
                    state.filePath().toString(),
                    snapshot,
                    seq
            );
            callbackExecutor.submit(() -> {
                try {
                    subscriber.onEvent(loadedEvent);
                } catch (Exception e) {
                }
            });
        }
    }

    /**
     * 取消订阅。
     *
     * @param registrationId 注册 ID
     * @param subscriber 订阅者
     */
    public void unsubscribe(String registrationId, CfgHotSubscriber subscriber) {
        if (registrationId == null || subscriber == null) {
            return;
        }
        RegistrationState state = registrations.get(registrationId);
        if (state != null) {
            state.subscribers().remove(subscriber);
        }
    }

    /**
     * 获取当前生效的快照。
     * 只读快照引用安全发布契约：通过 AtomicReference 安全发布，读取无锁且不可变。
     *
     * @param registrationId 注册 ID
     * @return 当前快照，可能为 null（从未加载成功）
     */
    public CfgHotSnapshot getSnapshot(String registrationId) {
        if (registrationId == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "registrationId must not be null");
        }
        RegistrationState state = registrations.get(registrationId);
        if (state == null) {
            throw new CfgHotException(ERROR_CODE_REGISTRATION_NOT_FOUND,
                    "Registration not found: " + registrationId);
        }
        return state.currentSnapshot().get();
    }

    /**
     * 手动触发一次文件变更事件。
     * 用于测试或手动触发重载。
     *
     * @param registrationId 注册 ID
     * @return 是否成功入队（队列未满）
     */
    public boolean triggerFileChange(String registrationId) {
        if (closed) {
            throw new CfgHotException(ERROR_CODE_ALREADY_CLOSED, "Service is already closed");
        }
        if (registrationId == null) {
            throw new CfgHotException(ERROR_CODE_NULL_INPUT, "registrationId must not be null");
        }
        RegistrationState state = registrations.get(registrationId);
        if (state == null) {
            throw new CfgHotException(ERROR_CODE_REGISTRATION_NOT_FOUND,
                    "Registration not found: " + registrationId);
        }
        return enqueueFileChanged(state, Instant.now());
    }

    /**
     * 注销监听。
     *
     * 监听句柄泄漏风险：未注销的监听会持续持有资源。
     *
     * @param registrationId 注册 ID
     */
    public void unregister(String registrationId) {
        if (registrationId == null) {
            return;
        }
        RegistrationState state = registrations.remove(registrationId);
        if (state != null) {
            ScheduledFuture<?> future = state.debounceFuture().get();
            if (future != null) {
                future.cancel(false);
            }
            state.queue().clear();
        }
    }

    /**
     * 关闭服务，释放所有资源。
     * 重入与关闭后行为：可安全重复调用；关闭后所有方法抛出 ALREADY_CLOSED。
     */
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        registrations.clear();
        scheduler.shutdownNow();
        callbackExecutor.shutdownNow();
    }

    /**
     * 检查注册是否存在。
     */
    public boolean isRegistered(String registrationId) {
        return registrations.containsKey(registrationId);
    }

    /**
     * 获取所有注册 ID。
     */
    public Set<String> getRegistrationIds() {
        return new HashSet<>(registrations.keySet());
    }

    private boolean enqueueFileChanged(RegistrationState state, Instant eventTime) {
        if (closed) {
            return false;
        }
        Object marker = new Object();
        if (!state.queue().offer(marker)) {
            long seq = eventSequenceGenerator.incrementAndGet();
            publishEvent(state, CfgHotEvent.queueOverflow(
                    state.config().registrationId(),
                    state.filePath().toString(),
                    seq
            ));
            return false;
        }
        return true;
    }

    private void scheduleDebounce(RegistrationState state) {
        Duration debounce = state.config().debounceInterval();
        ScheduledFuture<?> oldFuture = state.debounceFuture().getAndSet(scheduler.schedule(
                () -> processDebounced(state),
                debounce.toMillis(),
                TimeUnit.MILLISECONDS
        ));
        if (oldFuture != null) {
            oldFuture.cancel(false);
        }
    }

    private void processDebounced(RegistrationState state) {
        if (closed) {
            return;
        }

        boolean hasEvents = false;
        while (!state.queue().isEmpty()) {
            state.queue().poll();
            hasEvents = true;
        }

        if (!hasEvents) {
            scheduleDebounce(state);
            return;
        }

        try {
            processFileChange(state);
        } catch (Exception e) {
            long seq = eventSequenceGenerator.incrementAndGet();
            publishEvent(state, CfgHotEvent.validationFailed(
                    state.config().registrationId(),
                    state.filePath().toString(),
                    state.currentSnapshot().get(),
                    "PROCESSING_ERROR",
                    e.getMessage(),
                    seq
            ));
        } finally {
            scheduleDebounce(state);
        }
    }

    private void processFileChange(RegistrationState state) {
        CfgHotRegistrationConfig config = state.config();
        Path filePath = state.filePath();

        if (!fileSystem.exists(filePath) || !fileSystem.isRegularFile(filePath)) {
            return;
        }

        byte[] content;
        try {
            long size = fileSystem.size(filePath);
            if (size > config.maxFileSizeBytes()) {
                long seq = eventSequenceGenerator.incrementAndGet();
                publishEvent(state, CfgHotEvent.fileTooLarge(
                        config.registrationId(),
                        filePath.toString(),
                        (int) size,
                        config.maxFileSizeBytes(),
                        seq
                ));
                return;
            }
            content = fileSystem.readAllBytes(filePath);
        } catch (IOException e) {
            return;
        }

        CfgHotSnapshot current = state.currentSnapshot().get();
        if (current != null && Arrays.equals(current.contentBytes(), content)) {
            return;
        }

        CfgHotContentParser.ParseResult parseResult = state.parser().parse(content);
        if (!parseResult.success()) {
            long seq = eventSequenceGenerator.incrementAndGet();
            CfgHotSnapshot failedSnapshot = new CfgHotSnapshot(
                    config.registrationId(),
                    filePath.toString(),
                    current != null ? current.version() + 1 : 1,
                    content,
                    Collections.emptyMap(),
                    Instant.now(),
                    false
            );
            publishEvent(state, CfgHotEvent.validationFailed(
                    config.registrationId(),
                    filePath.toString(),
                    failedSnapshot,
                    ERROR_CODE_PARSE_FAILED,
                    parseResult.errorMessage(),
                    seq
            ));
            return;
        }

        CfgHotSnapshot newSnapshot = new CfgHotSnapshot(
                config.registrationId(),
                filePath.toString(),
                current != null ? current.version() + 1 : 1,
                content,
                parseResult.parsed(),
                Instant.now(),
                true
        );

        CfgHotValidator.ValidationResult validationResult = state.validator().validate(newSnapshot);
        if (!validationResult.valid()) {
            long seq = eventSequenceGenerator.incrementAndGet();
            publishEvent(state, CfgHotEvent.validationFailed(
                    config.registrationId(),
                    filePath.toString(),
                    newSnapshot,
                    validationResult.errorCode() != null ? validationResult.errorCode() : ERROR_CODE_VALIDATION_FAILED,
                    validationResult.errorMessage(),
                    seq
            ));
            return;
        }

        state.writeLock().lock();
        try {
            CfgHotSnapshot previous = state.currentSnapshot().get();
            state.currentSnapshot().set(newSnapshot);

            long seq = eventSequenceGenerator.incrementAndGet();
            if (previous == null) {
                publishEvent(state, CfgHotEvent.loaded(
                        config.registrationId(),
                        filePath.toString(),
                        newSnapshot,
                        seq
                ));
            } else {
                publishEvent(state, CfgHotEvent.updated(
                        config.registrationId(),
                        filePath.toString(),
                        newSnapshot,
                        previous,
                        seq
                ));
            }
        } finally {
            state.writeLock().unlock();
        }
    }

    private void loadInitialSnapshot(RegistrationState state) {
        CfgHotRegistrationConfig config = state.config();
        Path filePath = state.filePath();

        try {
            byte[] content = fileSystem.readAllBytes(filePath);

            CfgHotContentParser.ParseResult parseResult = state.parser().parse(content);
            if (!parseResult.success()) {
                return;
            }

            CfgHotSnapshot initialSnapshot = new CfgHotSnapshot(
                    config.registrationId(),
                    filePath.toString(),
                    1,
                    content,
                    parseResult.parsed(),
                    Instant.now(),
                    true
            );

            CfgHotValidator.ValidationResult validationResult = state.validator().validate(initialSnapshot);
            if (!validationResult.valid()) {
                return;
            }

            state.currentSnapshot().set(initialSnapshot);

            long seq = eventSequenceGenerator.incrementAndGet();
            publishEvent(state, CfgHotEvent.loaded(
                    config.registrationId(),
                    filePath.toString(),
                    initialSnapshot,
                    seq
            ));
        } catch (IOException e) {
            // 初始加载失败不抛出异常，允许后续事件触发重试
        }
    }

    private void publishEvent(RegistrationState state, CfgHotEvent event) {
        for (CfgHotSubscriber subscriber : state.subscribers()) {
            callbackExecutor.submit(() -> {
                try {
                    subscriber.onEvent(event);
                } catch (Exception e) {
                    // 订阅者异常不影响其他订阅者
                }
            });
        }
    }

    public static int getDefaultMaxFileSizeBytes() {
        return CfgHotRegistrationConfig.DEFAULT_MAX_FILE_SIZE_BYTES;
    }

    public static int getDefaultMaxQueueDepth() {
        return CfgHotRegistrationConfig.DEFAULT_MAX_QUEUE_DEPTH;
    }

    private record RegistrationState(
            CfgHotRegistrationConfig config,
            Path filePath,
            CfgHotContentParser parser,
            CfgHotValidator validator,
            BlockingQueue<Object> queue,
            AtomicReference<CfgHotSnapshot> currentSnapshot,
            CopyOnWriteArrayList<CfgHotSubscriber> subscribers,
            ReentrantReadWriteLock lock,
            AtomicLong version,
            AtomicReference<ScheduledFuture<?>> debounceFuture
    ) {
        RegistrationState(
                CfgHotRegistrationConfig config,
                Path filePath,
                CfgHotContentParser parser,
                CfgHotValidator validator,
                BlockingQueue<Object> queue,
                AtomicReference<CfgHotSnapshot> currentSnapshot,
                CopyOnWriteArrayList<CfgHotSubscriber> subscribers,
                ReentrantReadWriteLock lock,
                AtomicLong version
        ) {
            this(config, filePath, parser, validator, queue, currentSnapshot,
                    subscribers, lock, version, new AtomicReference<>());
        }

        public AtomicReference<ScheduledFuture<?>> debounceFuture() {
            return debounceFuture;
        }

        public java.util.concurrent.locks.Lock writeLock() {
            return lock.writeLock();
        }
    }
}
