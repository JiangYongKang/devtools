package com.devtools.dbmigrate.api;

import com.devtools.dbmigrate.AuditLogEntry;
import com.devtools.dbmigrate.DbMigrateException;
import com.devtools.dbmigrate.DbMigrateService;
import com.devtools.dbmigrate.InMemoryMigrationRegistry;
import com.devtools.dbmigrate.MigrationEntry;
import com.devtools.dbmigrate.MigrationNamingTemplate;
import com.devtools.dbmigrate.MigrationVersion;
import com.devtools.dbmigrate.ParsedMigration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dbmigrate")
public class DbMigrateController {

    private final DbMigrateService service;

    @Autowired
    public DbMigrateController(DbMigrateService service) {
        this.service = service;
    }

    /**
     * 校验单个迁移脚本命名与路径。
     * 版本比较全序假设：仅解析版本号，不执行实际比较。
     */
    @PostMapping("/validate")
    public ResponseEntity<DbMigrateApiResponse<ParsedMigrationView>> validate(
            @RequestBody DbMigrateValidateRequest request
    ) {
        try {
            if (request == null || request.relativePath() == null) {
                return ResponseEntity.badRequest()
                        .body(DbMigrateApiResponse.error("NULL_INPUT", "relativePath 不能为空"));
            }

            ParsedMigration result = service.validateSingle(request.relativePath());
            return ResponseEntity.ok(DbMigrateApiResponse.success(ParsedMigrationView.fromParsed(result)));

        } catch (DbMigrateException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 批量校验迁移脚本命名与路径。
     * 版本比较全序假设：解析后按版本升序排序。
     */
    @PostMapping("/validate/batch")
    public ResponseEntity<DbMigrateApiResponse<List<ParsedMigrationView>>> validateBatch(
            @RequestBody DbMigrateBatchValidateRequest request
    ) {
        try {
            if (request == null || request.relativePaths() == null) {
                return ResponseEntity.badRequest()
                        .body(DbMigrateApiResponse.error("NULL_INPUT", "relativePaths 不能为空"));
            }

            List<ParsedMigration> result = service.validateBatch(request.relativePaths());
            List<ParsedMigrationView> views = result.stream()
                    .map(ParsedMigrationView::fromParsed)
                    .toList();
            return ResponseEntity.ok(DbMigrateApiResponse.success(views));

        } catch (DbMigrateException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 登记一批迁移脚本。
     * 并发登记互斥范围：整个登记过程在登记簿写锁保护下原子执行。
     * 版本比较全序假设：先按版本升序排序，再逐一与已有版本比较检测冲突。
     */
    @PostMapping("/register")
    public ResponseEntity<DbMigrateApiResponse<RegistrationResultView>> register(
            @RequestBody DbMigrateRegisterRequest request
    ) {
        try {
            if (request == null || request.relativePaths() == null) {
                return ResponseEntity.badRequest()
                        .body(DbMigrateApiResponse.error("NULL_INPUT", "relativePaths 不能为空"));
            }

            String operator = request.operator() != null ? request.operator() : "system";
            InMemoryMigrationRegistry.RegistrationResult result =
                    service.registerBatch(request.relativePaths(), operator);

            RegistrationResultView view = RegistrationResultView.fromResult(result);

            if (result.success()) {
                return ResponseEntity.ok(DbMigrateApiResponse.success(view));
            } else {
                return ResponseEntity.status(409)
                        .body(DbMigrateApiResponse.success(view));
            }

        } catch (DbMigrateException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 回滚一个批次的登记。
     */
    @PostMapping("/rollback/{batchId}")
    public ResponseEntity<DbMigrateApiResponse<RollbackResultView>> rollback(
            @PathVariable String batchId,
            @RequestBody(required = false) DbMigrateRollbackRequest request
    ) {
        try {
            if (batchId == null || batchId.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(DbMigrateApiResponse.error("NULL_INPUT", "batchId 不能为空"));
            }

            String operator = (request != null && request.operator() != null)
                    ? request.operator() : "system";
            InMemoryMigrationRegistry.RollbackResult result = service.rollbackBatch(batchId, operator);

            RollbackResultView view = RollbackResultView.fromResult(result);

            if (result.success()) {
                return ResponseEntity.ok(DbMigrateApiResponse.success(view));
            } else {
                return ResponseEntity.status(404)
                        .body(DbMigrateApiResponse.success(view));
            }

        } catch (DbMigrateException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DbMigrateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 获取当前最高已登记版本。
     */
    @GetMapping("/highest-version")
    public ResponseEntity<DbMigrateApiResponse<String>> getHighestVersion() {
        MigrationVersion version = service.getHighestVersion();
        if (version == null) {
            return ResponseEntity.ok(DbMigrateApiResponse.success(null));
        }
        return ResponseEntity.ok(DbMigrateApiResponse.success(version.original()));
    }

    /**
     * 查询所有已登记条目。
     * 版本比较全序假设：返回结果按版本升序排列。
     */
    @GetMapping("/entries")
    public ResponseEntity<DbMigrateApiResponse<List<MigrationEntryView>>> getEntries() {
        List<MigrationEntry> entries = service.getAllEntries();
        List<MigrationEntryView> views = entries.stream()
                .map(MigrationEntryView::fromEntry)
                .toList();
        return ResponseEntity.ok(DbMigrateApiResponse.success(views));
    }

    /**
     * 查询审计日志。
     */
    @GetMapping("/audit-log")
    public ResponseEntity<DbMigrateApiResponse<List<AuditLogEntry>>> getAuditLog() {
        return ResponseEntity.ok(DbMigrateApiResponse.success(service.getAuditLog()));
    }

    /**
     * 获取当前使用的命名模板配置。
     * 只读模板配置快照：返回模板快照，不可修改。
     */
    @GetMapping("/template")
    public ResponseEntity<DbMigrateApiResponse<MigrationNamingTemplate>> getTemplate() {
        return ResponseEntity.ok(DbMigrateApiResponse.success(service.getTemplate()));
    }

    public record DbMigrateValidateRequest(
            String relativePath
    ) {
    }

    public record DbMigrateBatchValidateRequest(
            List<String> relativePaths
    ) {
    }

    public record DbMigrateRollbackRequest(
            String operator
    ) {
    }

    public record ParsedMigrationView(
            String relativePath,
            String version,
            List<Integer> versionSegments,
            String description,
            String extension
    ) {
        public static ParsedMigrationView fromParsed(ParsedMigration parsed) {
            return new ParsedMigrationView(
                    parsed.relativePath(),
                    parsed.version().original(),
                    parsed.version().segments(),
                    parsed.description(),
                    parsed.extension()
            );
        }
    }

    public record MigrationEntryView(
            String relativePath,
            String version,
            String description,
            String extension,
            String batchId,
            String registeredAt,
            String operator
    ) {
        public static MigrationEntryView fromEntry(MigrationEntry entry) {
            return new MigrationEntryView(
                    entry.relativePath(),
                    entry.version().original(),
                    entry.description(),
                    entry.extension(),
                    entry.batchId(),
                    entry.registeredAt().toString(),
                    entry.operator()
            );
        }
    }

    public record ConflictInfoView(
            String relativePath,
            String type,
            String existingValue,
            String newValue
    ) {
        public static ConflictInfoView fromConflictInfo(InMemoryMigrationRegistry.ConflictInfo info) {
            return new ConflictInfoView(
                    info.relativePath(),
                    info.type().name(),
                    info.existingValue(),
                    info.newValue()
            );
        }
    }

    public record RegistrationResultView(
            String batchId,
            boolean success,
            List<MigrationEntryView> registered,
            List<ConflictInfoView> conflicts
    ) {
        public static RegistrationResultView fromResult(InMemoryMigrationRegistry.RegistrationResult result) {
            List<MigrationEntryView> registeredViews = result.registered().stream()
                    .map(MigrationEntryView::fromEntry)
                    .toList();
            List<ConflictInfoView> conflictViews = result.conflicts().stream()
                    .map(ConflictInfoView::fromConflictInfo)
                    .toList();
            return new RegistrationResultView(
                    result.batchId(),
                    result.success(),
                    registeredViews,
                    conflictViews
            );
        }
    }

    public record RollbackResultView(
            String batchId,
            boolean success,
            boolean found,
            List<String> rolledBackVersions
    ) {
        public static RollbackResultView fromResult(InMemoryMigrationRegistry.RollbackResult result) {
            List<String> versions = result.rolledBackVersions().stream()
                    .map(MigrationVersion::original)
                    .toList();
            return new RollbackResultView(
                    result.batchId(),
                    result.success(),
                    result.found(),
                    versions
            );
        }
    }
}
