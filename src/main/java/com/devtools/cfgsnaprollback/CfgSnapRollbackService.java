package com.devtools.cfgsnaprollback;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Service
public class CfgSnapRollbackService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_SNAPSHOT_NOT_FOUND = "SNAPSHOT_NOT_FOUND";
    private static final String ERROR_CODE_EMPTY_HISTORY = "EMPTY_HISTORY";
    private static final String ERROR_CODE_VERSION_CONFLICT = "VERSION_CONFLICT";
    private static final String ERROR_CODE_VALIDATION_FAILED = "VALIDATION_FAILED";
    private static final String ERROR_CODE_TOO_MANY_ENTRIES = "TOO_MANY_ENTRIES";
    private static final String ERROR_CODE_VALUE_TOO_LARGE = "VALUE_TOO_LARGE";
    private static final String ERROR_CODE_INVALID_FORMAT_VERSION = "INVALID_FORMAT_VERSION";
    private static final String ERROR_CODE_DUPLICATE_SNAPSHOT_ID = "DUPLICATE_SNAPSHOT_ID";
    private static final String ERROR_CODE_CYCLE_DETECTED = "CYCLE_DETECTED";

    public static final int MAX_HISTORY_DEPTH = 50;
    private static final String MASK_PATTERN = "******";

    private final AtomicReference<CfgSnapshot> currentSnapshot;
    private final LinkedList<CfgSnapshot> historyStack;
    private final ReentrantReadWriteLock lock;
    private final AtomicLong versionGenerator;
    private final CfgValidator defaultValidator;

    public CfgSnapRollbackService() {
        this.currentSnapshot = new AtomicReference<>(null);
        this.historyStack = new LinkedList<>();
        this.lock = new ReentrantReadWriteLock();
        this.versionGenerator = new AtomicLong(1);
        this.defaultValidator = new DefaultValidator();
    }

    /**
     * 获取当前生效的快照。
     * 读写锁可见性：使用读锁，读取路径无锁（通过AtomicReference的volatile语义保证可见性）。
     * 最坏情况执行时间：O(1)，直接返回引用。
     *
     * @return 当前快照，可能为 null（从未提交）
     */
    public CfgSnapshot getCurrentSnapshot() {
        return currentSnapshot.get();
    }

    /**
     * 获取历史快照栈（不包含当前快照）。
     * 读写锁可见性：使用读锁复制栈内容。
     * 最坏情况执行时间：O(n)，n 为历史栈深度（最大 50）。
     *
     * @return 历史快照列表，从新到旧排序
     */
    public List<CfgSnapshot> getHistory() {
        lock.readLock().lock();
        try {
            return new ArrayList<>(historyStack);
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * 预检快照：执行格式校验、体量校验和业务校验，但不切换。
     * 读写锁可见性：只读操作，仅在临时对象上执行校验。
     * 校验器重入性：无状态，可重入，线程安全。
     * 最坏情况执行时间：O(m)，m 为条目数（最大 1000）。
     *
     * @param entries 配置条目映射
     * @param label 标签（用于 GitOps 对齐）
     * @return 预检结果
     */
    public ValidationResult precommit(Map<String, String> entries, String label) {
        if (entries == null) {
            return ValidationResult.failure(ERROR_CODE_NULL_INPUT, "entries must not be null");
        }

        if (entries.size() > CfgSnapshot.MAX_ENTRIES) {
            return ValidationResult.failure(ERROR_CODE_TOO_MANY_ENTRIES,
                    "Too many entries: " + entries.size() + " > " + CfgSnapshot.MAX_ENTRIES);
        }

        for (Map.Entry<String, String> e : entries.entrySet()) {
            String value = e.getValue();
            if (value != null && value.getBytes(StandardCharsets.UTF_8).length > CfgSnapshot.MAX_VALUE_BYTES) {
                return ValidationResult.failure(ERROR_CODE_VALUE_TOO_LARGE,
                        "Value too large for key '" + e.getKey() + "'");
            }
        }

        String snapshotId = generateSnapshotId();
        String contentDigest = computeContentDigest(entries);
        CfgSnapshot snapshot = new CfgSnapshot(snapshotId, label, entries, contentDigest);

        ValidationResult validatorResult = defaultValidator.validate(snapshot);
        if (!validatorResult.valid()) {
            return ValidationResult.failure(
                    validatorResult.errorCode() != null ? validatorResult.errorCode() : ERROR_CODE_VALIDATION_FAILED,
                    validatorResult.errorMessage(),
                    validatorResult.fieldErrors()
            );
        }

        return ValidationResult.success();
    }

    /**
     * 提交并原子切换到新快照。
     * 读写锁可见性：使用写锁，通过 AtomicReference 原子替换保证并发读线程一致性。
     * 并发写冲突策略：最后写入胜出（Last Write Wins）。
     * 可见性延迟：无延迟，锁释放后所有读线程立即看到新引用。
     * 切换窗口内保证：读取要么全看到旧快照，要么全看到新快照，不会出现半套。
     * 最坏情况执行时间：O(m)，m 为条目数（最大 1000）。
     *
     * 历史栈丢弃策略：超过 MAX_HISTORY_DEPTH（50）时，丢弃最旧的快照（队头）。
     *
     * @param entries 配置条目映射
     * @param label 标签（用于 GitOps 对齐）
     * @param expectedCurrentSnapshotId 期望的当前快照 ID（用于乐观锁检测），可为 null
     * @return 新提交的快照
     */
    public CfgSnapshot commit(Map<String, String> entries, String label, String expectedCurrentSnapshotId) {
        if (entries == null) {
            throw new CfgSnapRollbackException(ERROR_CODE_NULL_INPUT, "entries must not be null");
        }

        ValidationResult precheck = precommit(entries, label);
        if (!precheck.valid()) {
            throw new CfgSnapRollbackException(precheck.errorCode(), precheck.errorMessage());
        }

        lock.writeLock().lock();
        try {
            CfgSnapshot current = currentSnapshot.get();
            if (expectedCurrentSnapshotId != null && current != null) {
                if (!expectedCurrentSnapshotId.equals(current.snapshotId())) {
                    throw new CfgSnapRollbackException(ERROR_CODE_VERSION_CONFLICT,
                            "Expected snapshot ID " + expectedCurrentSnapshotId + " but found " + current.snapshotId());
                }
            }

            String snapshotId = generateSnapshotId();
            String contentDigest = computeContentDigest(entries);
            CfgSnapshot newSnapshot = new CfgSnapshot(snapshotId, label, entries, contentDigest);

            if (current != null) {
                historyStack.push(current);
                while (historyStack.size() > MAX_HISTORY_DEPTH) {
                    historyStack.removeLast();
                }
            }

            currentSnapshot.set(newSnapshot);
            return newSnapshot;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 回滚到上一个已知良好快照。
     * 读写锁可见性：使用写锁，原子替换当前快照引用。
     * 空历史栈处理：抛出异常，禁止静默成功。
     * 最坏情况执行时间：O(1)。
     *
     * @return 回滚后的快照（即上一个历史快照）
     */
    public CfgSnapshot rollback() {
        lock.writeLock().lock();
        try {
            if (historyStack.isEmpty()) {
                throw new CfgSnapRollbackException(ERROR_CODE_EMPTY_HISTORY, "No history to rollback");
            }

            CfgSnapshot previous = historyStack.pop();
            CfgSnapshot current = currentSnapshot.getAndSet(previous);

            if (current != null) {
                if (previous.snapshotId().equals(current.snapshotId())) {
                    historyStack.push(previous);
                    currentSnapshot.set(current);
                    throw new CfgSnapRollbackException(ERROR_CODE_CYCLE_DETECTED,
                            "Rollback cycle detected: previous is same as current");
                }
            }

            return previous;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * 计算两个快照的差异。
     * 掩码规则：所有值默认使用掩码替换，保留键路径稳定排序。
     * 掩码后契约：仅保留变更类型和键路径，值均为 "******" 掩码。
     * 最坏情况执行时间：O(m)，m 为两个快照条目数之和（最大 2000）。
     *
     * @param baseSnapshotId 基础快照 ID（可为 null 表示与空集比较）
     * @param targetSnapshotId 目标快照 ID
     * @return 差异结果
     */
    public DiffResult diff(String baseSnapshotId, String targetSnapshotId) {
        if (targetSnapshotId == null) {
            throw new CfgSnapRollbackException(ERROR_CODE_NULL_INPUT, "targetSnapshotId must not be null");
        }

        Map<String, String> baseEntries = findEntriesById(baseSnapshotId);
        Map<String, String> targetEntries = findEntriesById(targetSnapshotId);

        if (targetEntries == null) {
            throw new CfgSnapRollbackException(ERROR_CODE_SNAPSHOT_NOT_FOUND,
                    "Target snapshot not found: " + targetSnapshotId);
        }

        List<DiffResult.DiffHunk> hunks = new ArrayList<>();
        Set<String> allKeys = new TreeSet<>();
        if (baseEntries != null) allKeys.addAll(baseEntries.keySet());
        allKeys.addAll(targetEntries.keySet());

        for (String key : allKeys) {
            String baseValue = baseEntries != null ? baseEntries.get(key) : null;
            String targetValue = targetEntries.get(key);

            if (baseValue == null && targetValue != null) {
                hunks.add(new DiffResult.DiffHunk(
                        DiffResult.DiffHunk.ChangeType.ADD,
                        key,
                        null,
                        MASK_PATTERN
                ));
            } else if (baseValue != null && targetValue == null) {
                hunks.add(new DiffResult.DiffHunk(
                        DiffResult.DiffHunk.ChangeType.DELETE,
                        key,
                        MASK_PATTERN,
                        null
                ));
            } else if (baseValue != null && targetValue != null && !baseValue.equals(targetValue)) {
                hunks.add(new DiffResult.DiffHunk(
                        DiffResult.DiffHunk.ChangeType.MODIFY,
                        key,
                        MASK_PATTERN,
                        MASK_PATTERN
                ));
            }
        }

        return new DiffResult(baseSnapshotId, targetSnapshotId, hunks.size(), hunks);
    }

    /**
     * 导出带掩码的快照。
     * 掩码规则：所有值使用 "******" 替换，键路径保持稳定排序。
     *
     * @param snapshotId 快照 ID（null 表示当前快照）
     * @return 掩码后的快照
     */
    public CfgSnapshot exportMasked(String snapshotId) {
        CfgSnapshot snapshot = findSnapshotById(snapshotId);
        if (snapshot == null) {
            throw new CfgSnapRollbackException(ERROR_CODE_SNAPSHOT_NOT_FOUND,
                    "Snapshot not found: " + snapshotId);
        }

        Map<String, String> maskedEntries = new TreeMap<>();
        for (String key : snapshot.entries().keySet()) {
            maskedEntries.put(key, MASK_PATTERN);
        }

        return new CfgSnapshot(
                snapshot.snapshotId(),
                snapshot.formatVersion(),
                snapshot.label(),
                snapshot.contentDigest(),
                maskedEntries,
                snapshot.createdAt(),
                snapshot.valid()
        );
    }

    /**
     * 清除历史栈（保留当前快照）。
     *
     * @return 清除的历史条目数
     */
    public int clearHistory() {
        lock.writeLock().lock();
        try {
            int count = historyStack.size();
            historyStack.clear();
            return count;
        } finally {
            lock.writeLock().unlock();
        }
    }

    private Map<String, String> findEntriesById(String snapshotId) {
        if (snapshotId == null) {
            return null;
        }

        CfgSnapshot current = currentSnapshot.get();
        if (current != null && snapshotId.equals(current.snapshotId())) {
            return current.entries();
        }

        lock.readLock().lock();
        try {
            for (CfgSnapshot s : historyStack) {
                if (snapshotId.equals(s.snapshotId())) {
                    return s.entries();
                }
            }
        } finally {
            lock.readLock().unlock();
        }

        return null;
    }

    private CfgSnapshot findSnapshotById(String snapshotId) {
        if (snapshotId == null) {
            return currentSnapshot.get();
        }

        CfgSnapshot current = currentSnapshot.get();
        if (current != null && snapshotId.equals(current.snapshotId())) {
            return current;
        }

        lock.readLock().lock();
        try {
            for (CfgSnapshot s : historyStack) {
                if (snapshotId.equals(s.snapshotId())) {
                    return s;
                }
            }
        } finally {
            lock.readLock().unlock();
        }

        return null;
    }

    private String generateSnapshotId() {
        return "snap-" + versionGenerator.getAndIncrement() + "-" +
                Long.toHexString(System.currentTimeMillis());
    }

    private String computeContentDigest(Map<String, String> entries) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Map.Entry<String, String> e : new TreeMap<>(entries).entrySet()) {
                md.update(e.getKey().getBytes(StandardCharsets.UTF_8));
                if (e.getValue() != null) {
                    md.update(e.getValue().getBytes(StandardCharsets.UTF_8));
                }
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new CfgSnapRollbackException("DIGEST_ERROR", "SHA-256 not available", e);
        }
    }

    private static class DefaultValidator implements CfgValidator {
        @Override
        public ValidationResult validate(CfgSnapshot snapshot) {
            List<ValidationResult.FieldError> fieldErrors = new ArrayList<>();

            for (Map.Entry<String, String> e : snapshot.entries().entrySet()) {
                String key = e.getKey();
                if (key == null || key.isBlank()) {
                    fieldErrors.add(new ValidationResult.FieldError(
                            key,
                            "INVALID_KEY",
                            "Key cannot be blank"
                    ));
                }
            }

            if (!fieldErrors.isEmpty()) {
                return ValidationResult.failure(
                        ERROR_CODE_VALIDATION_FAILED,
                        "Found " + fieldErrors.size() + " field validation errors",
                        fieldErrors
                );
            }

            return ValidationResult.success();
        }
    }

    public static int getMaxHistoryDepth() {
        return MAX_HISTORY_DEPTH;
    }
}
