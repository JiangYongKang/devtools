package com.devtools.dbmigrate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class InMemoryMigrationRegistry {

    private final ReadWriteLock rwLock = new ReentrantReadWriteLock();
    private final Map<String, MigrationEntry> entriesByPath = new HashMap<>();
    private final Map<MigrationVersion, MigrationEntry> entriesByVersion = new HashMap<>();
    private final List<AuditLogEntry> auditLog = new ArrayList<>();
    private long auditSequence = 0;
    private final MigrationNamingTemplate template;

    /**
     * 构造内存登记簿。
     * 线程安全：使用读写锁保护内部状态，写操作独占，读操作可并发。
     * 只读模板配置快照：模板在构造时传入，不可修改。
     */
    public InMemoryMigrationRegistry(MigrationNamingTemplate template) {
        this.template = template;
    }

    /**
     * 批量登记迁移脚本。
     * 并发登记互斥范围：整个批量登记操作在写锁保护下原子执行，其他线程无法同时执行登记或查询。
     * 版本比较全序假设：登记前按版本升序排序，确保与已有版本比较顺序确定。
     * 最坏情况排序时间上界：O(n log n)，n 为待登记脚本数量。
     */
    public RegistrationResult registerBatch(List<ParsedMigration> migrations, String operator) {
        if (migrations == null) {
            throw new DbMigrateException("NULL_INPUT", "migrations 不能为空");
        }
        if (migrations.size() > template.maxBatchSize()) {
            throw new DbMigrateException("BATCH_SIZE_EXCEEDED",
                    "批次大小超过上限: " + migrations.size() + " > " + template.maxBatchSize());
        }

        rwLock.writeLock().lock();
        try {
            String batchId = generateBatchId();
            Instant now = Instant.now();

            List<ParsedMigration> sorted = new ArrayList<>(migrations);
            sorted.sort((a, b) -> a.version().compareTo(b.version()));

            List<ConflictInfo> conflicts = new ArrayList<>();
            for (ParsedMigration migration : sorted) {
                ConflictInfo conflict = checkConflict(migration);
                if (conflict != null) {
                    conflicts.add(conflict);
                }
            }

            if (!conflicts.isEmpty()) {
                appendAuditLog("REGISTER_BATCH", batchId,
                        migrations.stream().map(ParsedMigration::relativePath).toList(),
                        operator, now, false, "VERSION_CONFLICT",
                        "检测到 " + conflicts.size() + " 个冲突");
                return RegistrationResult.failure(batchId, conflicts);
            }

            List<MigrationEntry> registered = new ArrayList<>();
            for (ParsedMigration migration : sorted) {
                MigrationEntry entry = MigrationEntry.fromParsed(migration, batchId, now, operator);
                entriesByPath.put(migration.relativePath(), entry);
                entriesByVersion.put(migration.version(), entry);
                registered.add(entry);
            }

            appendAuditLog("REGISTER_BATCH", batchId,
                    migrations.stream().map(ParsedMigration::relativePath).toList(),
                    operator, now, true, null, null);

            return RegistrationResult.success(batchId, registered);

        } finally {
            rwLock.writeLock().unlock();
        }
    }

    /**
     * 回滚一个批次的登记。
     * 并发登记互斥范围：整个回滚操作在写锁保护下原子执行。
     * 版本比较全序假设：按版本号回滚，确保与登记时顺序一致。
     */
    public RollbackResult rollbackBatch(String batchId, String operator) {
        if (batchId == null || batchId.isBlank()) {
            throw new DbMigrateException("NULL_INPUT", "batchId 不能为空");
        }

        rwLock.writeLock().lock();
        try {
            Instant now = Instant.now();

            List<MigrationEntry> toRollback = entriesByPath.values().stream()
                    .filter(e -> batchId.equals(e.batchId()))
                    .toList();

            if (toRollback.isEmpty()) {
                appendAuditLog("ROLLBACK_BATCH", batchId, List.of(),
                        operator, now, false, "BATCH_NOT_FOUND",
                        "批次不存在: " + batchId);
                return RollbackResult.notFound(batchId);
            }

            List<MigrationVersion> rolledBackVersions = new ArrayList<>();
            for (MigrationEntry entry : toRollback) {
                entriesByPath.remove(entry.relativePath());
                entriesByVersion.remove(entry.version());
                rolledBackVersions.add(entry.version());
            }

            appendAuditLog("ROLLBACK_BATCH", batchId,
                    toRollback.stream().map(MigrationEntry::relativePath).toList(),
                    operator, now, true, null, null);

            return RollbackResult.success(batchId, rolledBackVersions);

        } finally {
            rwLock.writeLock().unlock();
        }
    }

    private ConflictInfo checkConflict(ParsedMigration migration) {
        if (entriesByPath.containsKey(migration.relativePath())) {
            MigrationEntry existing = entriesByPath.get(migration.relativePath());
            return new ConflictInfo(
                    migration.relativePath(),
                    ConflictType.PATH_COLLISION,
                    existing.version().original(),
                    migration.version().original()
            );
        }

        if (entriesByVersion.containsKey(migration.version())) {
            MigrationEntry existing = entriesByVersion.get(migration.version());
            return new ConflictInfo(
                    migration.relativePath(),
                    ConflictType.VERSION_DUPLICATE,
                    existing.relativePath(),
                    migration.relativePath()
            );
        }

        MigrationVersion existingHighest = getHighestRegisteredVersion();
        if (existingHighest != null && migration.version().compareTo(existingHighest) < 0) {
            return new ConflictInfo(
                    migration.relativePath(),
                    ConflictType.VERSION_DEGRADED,
                    existingHighest.original(),
                    migration.version().original()
            );
        }

        return null;
    }

    /**
     * 获取当前最高已登记版本。
     * 线程安全：在读锁保护下执行查询。
     */
    public MigrationVersion getHighestRegisteredVersion() {
        rwLock.readLock().lock();
        try {
            return entriesByVersion.keySet().stream()
                    .max(MigrationVersion::compareTo)
                    .orElse(null);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    /**
     * 按路径查询已登记条目。
     * 线程安全：在读锁保护下执行查询。
     */
    public MigrationEntry getByPath(String relativePath) {
        if (relativePath == null) return null;
        rwLock.readLock().lock();
        try {
            return entriesByPath.get(relativePath);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    /**
     * 按版本查询已登记条目。
     * 线程安全：在读锁保护下执行查询。
     */
    public MigrationEntry getByVersion(MigrationVersion version) {
        if (version == null) return null;
        rwLock.readLock().lock();
        try {
            return entriesByVersion.get(version);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    /**
     * 获取所有已登记条目。
     * 线程安全：在读锁保护下执行查询，返回不可变副本。
     */
    public List<MigrationEntry> getAllEntries() {
        rwLock.readLock().lock();
        try {
            List<MigrationEntry> entries = new ArrayList<>(entriesByPath.values());
            entries.sort((a, b) -> a.version().compareTo(b.version()));
            return Collections.unmodifiableList(entries);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    /**
     * 获取审计日志。
     * 线程安全：在读锁保护下执行查询，返回不可变副本。
     */
    public List<AuditLogEntry> getAuditLog() {
        rwLock.readLock().lock();
        try {
            return Collections.unmodifiableList(new ArrayList<>(auditLog));
        } finally {
            rwLock.readLock().unlock();
        }
    }

    private void appendAuditLog(
            String operation,
            String batchId,
            List<String> paths,
            String operator,
            Instant timestamp,
            boolean success,
            String errorCode,
            String errorMessage
    ) {
        auditLog.add(new AuditLogEntry(
                ++auditSequence,
                operation,
                batchId,
                paths,
                operator,
                timestamp,
                success,
                errorCode,
                errorMessage
        ));
    }

    private String generateBatchId() {
        return "BATCH-" + System.currentTimeMillis() + "-" + (int) (Math.random() * 10000);
    }

    public MigrationNamingTemplate getTemplate() {
        return template;
    }

    public enum ConflictType {
        PATH_COLLISION,
        VERSION_DUPLICATE,
        VERSION_DEGRADED
    }

    public record ConflictInfo(
            String relativePath,
            ConflictType type,
            String existingValue,
            String newValue
    ) {
    }

    public record RegistrationResult(
            String batchId,
            boolean success,
            List<MigrationEntry> registered,
            List<ConflictInfo> conflicts
    ) {
        public static RegistrationResult success(String batchId, List<MigrationEntry> registered) {
            return new RegistrationResult(batchId, true, List.copyOf(registered), List.of());
        }

        public static RegistrationResult failure(String batchId, List<ConflictInfo> conflicts) {
            return new RegistrationResult(batchId, false, List.of(), List.copyOf(conflicts));
        }
    }

    public record RollbackResult(
            String batchId,
            boolean success,
            boolean found,
            List<MigrationVersion> rolledBackVersions
    ) {
        public static RollbackResult success(String batchId, List<MigrationVersion> rolledBackVersions) {
            return new RollbackResult(batchId, true, true, List.copyOf(rolledBackVersions));
        }

        public static RollbackResult notFound(String batchId) {
            return new RollbackResult(batchId, false, false, List.of());
        }
    }
}
