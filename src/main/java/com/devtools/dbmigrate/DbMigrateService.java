package com.devtools.dbmigrate;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class DbMigrateService {

    private final InMemoryMigrationRegistry registry;
    private final MigrationNamingTemplate template;

    /**
     * 使用默认模板构造服务。
     * 线程安全：内部登记簿使用读写锁保护，服务本身无额外状态。
     * 只读模板配置快照：模板在构造时确定，不可修改。
     */
    public DbMigrateService() {
        this(MigrationNameParser.defaultTemplate());
    }

    /**
     * 使用自定义模板构造服务。
     * 并发登记互斥范围：登记操作在登记簿写锁下执行，保证同一时刻只有一个批次在登记。
     */
    public DbMigrateService(MigrationNamingTemplate template) {
        this.template = template;
        this.registry = new InMemoryMigrationRegistry(template);
    }

    /**
     * 校验单个迁移脚本命名与路径。
     * 版本比较全序假设：仅解析版本号，不执行实际比较。
     * 本方法无状态，线程安全；最坏情况复杂度 O(k)，k 为路径长度。
     */
    public ParsedMigration validateSingle(String relativePath) {
        return MigrationNameParser.parse(relativePath, template);
    }

    /**
     * 批量校验迁移脚本命名与路径。
     * 版本比较全序假设：解析后按版本升序排序，用于冲突检测顺序。
     * 最坏情况排序时间上界：O(n log n)，n 为脚本数量。
     */
    public List<ParsedMigration> validateBatch(List<String> relativePaths) {
        if (relativePaths == null) {
            throw new DbMigrateException("NULL_INPUT", "relativePaths 不能为空");
        }

        List<ParsedMigration> parsed = new ArrayList<>(relativePaths.size());
        for (String path : relativePaths) {
            parsed.add(MigrationNameParser.parse(path, template));
        }

        parsed.sort((a, b) -> a.version().compareTo(b.version()));
        return parsed;
    }

    /**
     * 登记一批迁移脚本。
     * 并发登记互斥范围：整个登记过程在登记簿写锁保护下原子执行。
     * 版本比较全序假设：先按版本升序排序，再逐一与已有版本比较检测冲突。
     * 最坏情况排序时间上界：O(n log n)，n 为待登记脚本数量。
     */
    public InMemoryMigrationRegistry.RegistrationResult registerBatch(
            List<String> relativePaths,
            String operator
    ) {
        List<ParsedMigration> parsed = validateBatch(relativePaths);
        return registry.registerBatch(parsed, operator);
    }

    /**
     * 回滚一个批次的登记。
     * 并发登记互斥范围：整个回滚过程在登记簿写锁保护下原子执行。
     */
    public InMemoryMigrationRegistry.RollbackResult rollbackBatch(String batchId, String operator) {
        return registry.rollbackBatch(batchId, operator);
    }

    /**
     * 获取当前最高已登记版本。
     * 线程安全：在读锁保护下执行。
     */
    public MigrationVersion getHighestVersion() {
        return registry.getHighestRegisteredVersion();
    }

    /**
     * 查询所有已登记条目。
     * 版本比较全序假设：返回结果按版本升序排列。
     * 线程安全：在读锁保护下执行，返回不可变副本。
     */
    public List<MigrationEntry> getAllEntries() {
        return registry.getAllEntries();
    }

    /**
     * 查询审计日志。
     * 线程安全：在读锁保护下执行，返回不可变副本。
     */
    public List<AuditLogEntry> getAuditLog() {
        return registry.getAuditLog();
    }

    /**
     * 获取当前使用的命名模板。
     * 只读模板配置快照：返回模板快照，不可修改。
     */
    public MigrationNamingTemplate getTemplate() {
        return template;
    }

    public InMemoryMigrationRegistry getRegistry() {
        return registry;
    }
}
