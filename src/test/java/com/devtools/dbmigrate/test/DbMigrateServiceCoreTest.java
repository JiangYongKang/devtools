package com.devtools.dbmigrate.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.dbmigrate.DbMigrateException;
import com.devtools.dbmigrate.DbMigrateService;
import com.devtools.dbmigrate.InMemoryMigrationRegistry;
import com.devtools.dbmigrate.MigrationEntry;
import com.devtools.dbmigrate.MigrationNamingTemplate;
import com.devtools.dbmigrate.ParsedMigration;

import java.util.List;

class DbMigrateServiceCoreTest {

    private DbMigrateService service;

    @BeforeEach
    void setUp() {
        service = new DbMigrateService(new MigrationNamingTemplate(3, 10, List.of("sql")));
    }

    @Test
    void testRegisterBatchSuccess() {
        List<String> paths = List.of(
                "V1__init.sql",
                "V2__add_users.sql",
                "V3__add_orders.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result = service.registerBatch(paths, "test-user");

        assertTrue(result.success());
        assertNotNull(result.batchId());
        assertEquals(3, result.registered().size());
        assertEquals(0, result.conflicts().size());
    }

    @Test
    void testRegisterBatchVersionConflict() {
        List<String> paths1 = List.of(
                "V1__init.sql",
                "V2__add_users.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result1 = service.registerBatch(paths1, "user1");
        assertTrue(result1.success());

        List<String> paths2 = List.of(
                "V2__add_orders.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result2 = service.registerBatch(paths2, "user2");

        assertFalse(result2.success());
        assertEquals(1, result2.conflicts().size());
        assertEquals(
                InMemoryMigrationRegistry.ConflictType.VERSION_DUPLICATE,
                result2.conflicts().get(0).type()
        );
    }

    @Test
    void testRegisterBatchPathCollision() {
        List<String> paths1 = List.of(
                "V1__init.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result1 = service.registerBatch(paths1, "user1");
        assertTrue(result1.success());

        List<String> paths2 = List.of(
                "V1__init.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result2 = service.registerBatch(paths2, "user2");

        assertFalse(result2.success());
        assertEquals(1, result2.conflicts().size());
        assertEquals(
                InMemoryMigrationRegistry.ConflictType.PATH_COLLISION,
                result2.conflicts().get(0).type()
        );
    }

    @Test
    void testRegisterBatchVersionDegraded() {
        List<String> paths1 = List.of(
                "V3__add_orders.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result1 = service.registerBatch(paths1, "user1");
        assertTrue(result1.success());

        List<String> paths2 = List.of(
                "V1__init.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result2 = service.registerBatch(paths2, "user2");

        assertFalse(result2.success());
        assertEquals(1, result2.conflicts().size());
        assertEquals(
                InMemoryMigrationRegistry.ConflictType.VERSION_DEGRADED,
                result2.conflicts().get(0).type()
        );
    }

    @Test
    void testValidateBatchTemplateViolation() {
        List<String> paths = List.of(
                "V1__init.sql",
                "invalid_script.sql"
        );

        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                service.validateBatch(paths)
        );

        assertEquals("INVALID_NAME_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testValidateBatchPathInvalid() {
        List<String> paths = List.of(
                "V1__init.sql",
                "../V2__escape.sql"
        );

        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                service.validateBatch(paths)
        );

        assertEquals("PATH_TRAVERSAL_DETECTED", exception.getErrorCode());
    }

    @Test
    void testRegisterBatchSizeExceeded() {
        MigrationNamingTemplate smallTemplate = new MigrationNamingTemplate(3, 2, List.of("sql"));
        DbMigrateService smallService = new DbMigrateService(smallTemplate);

        List<String> paths = List.of(
                "V1__a.sql",
                "V2__b.sql",
                "V3__c.sql"
        );

        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                smallService.registerBatch(paths, "user")
        );

        assertEquals("BATCH_SIZE_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testGetHighestVersion() {
        assertNull(service.getHighestVersion());

        List<String> paths = List.of(
                "V1__init.sql",
                "V2__add.sql"
        );

        service.registerBatch(paths, "user");

        assertNotNull(service.getHighestVersion());
        assertEquals("2", service.getHighestVersion().original());
    }

    @Test
    void testGetAllEntriesSorted() {
        List<String> paths = List.of(
                "V3__c.sql",
                "V1__a.sql",
                "V2__b.sql"
        );

        service.registerBatch(paths, "user");

        List<MigrationEntry> entries = service.getAllEntries();

        assertEquals(3, entries.size());
        assertEquals("1", entries.get(0).version().original());
        assertEquals("2", entries.get(1).version().original());
        assertEquals("3", entries.get(2).version().original());
    }

    @Test
    void testAuditLogContainsRegistration() {
        assertEquals(0, service.getAuditLog().size());

        List<String> paths = List.of(
                "V1__init.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result = service.registerBatch(paths, "test-operator");

        assertEquals(1, service.getAuditLog().size());
        assertEquals("REGISTER_BATCH", service.getAuditLog().get(0).operation());
        assertEquals("test-operator", service.getAuditLog().get(0).operator());
        assertTrue(service.getAuditLog().get(0).success());
    }

    @Test
    void testAuditLogContainsFailure() {
        List<String> paths1 = List.of("V2__users.sql");
        service.registerBatch(paths1, "user1");

        List<String> paths2 = List.of("V1__init.sql");
        service.registerBatch(paths2, "user2");

        assertEquals(2, service.getAuditLog().size());
        assertFalse(service.getAuditLog().get(1).success());
        assertEquals("VERSION_CONFLICT", service.getAuditLog().get(1).errorCode());
    }

    @Test
    void testRollbackBatchSuccess() {
        List<String> paths = List.of(
                "V1__init.sql",
                "V2__add.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult regResult = service.registerBatch(paths, "user");
        assertEquals(2, service.getAllEntries().size());

        InMemoryMigrationRegistry.RollbackResult rollbackResult = service.rollbackBatch(regResult.batchId(), "user");

        assertTrue(rollbackResult.success());
        assertTrue(rollbackResult.found());
        assertEquals(2, rollbackResult.rolledBackVersions().size());
        assertEquals(0, service.getAllEntries().size());
    }

    @Test
    void testRollbackBatchNotFound() {
        InMemoryMigrationRegistry.RollbackResult result = service.rollbackBatch("non-existent-batch", "user");

        assertFalse(result.success());
        assertFalse(result.found());
    }

    @Test
    void testValidateSingle() {
        ParsedMigration result = service.validateSingle("db/migration/V1.2.3__create_table.sql");

        assertEquals("1.2.3", result.version().original());
        assertEquals("create_table", result.description());
    }

    @Test
    void testValidateSingleInvalid() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                service.validateSingle("invalid.sql")
        );

        assertEquals("INVALID_NAME_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testSameInputSameOutput() {
        List<String> paths1 = List.of(
                "V2__b.sql",
                "V1__a.sql"
        );

        InMemoryMigrationRegistry.RegistrationResult result1 = service.registerBatch(paths1, "user");

        DbMigrateService service2 = new DbMigrateService(new MigrationNamingTemplate(3, 10, List.of("sql")));
        InMemoryMigrationRegistry.RegistrationResult result2 = service2.registerBatch(paths1, "user");

        assertEquals(result1.registered().size(), result2.registered().size());
        assertEquals(result1.success(), result2.success());
    }
}
