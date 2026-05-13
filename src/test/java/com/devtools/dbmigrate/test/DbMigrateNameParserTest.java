package com.devtools.dbmigrate.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.dbmigrate.DbMigrateException;
import com.devtools.dbmigrate.MigrationNameParser;
import com.devtools.dbmigrate.MigrationNamingTemplate;
import com.devtools.dbmigrate.MigrationVersion;
import com.devtools.dbmigrate.ParsedMigration;

import java.util.List;

class DbMigrateNameParserTest {

    private MigrationNamingTemplate template;

    @BeforeEach
    void setUp() {
        template = MigrationNameParser.defaultTemplate();
    }

    @Test
    void testParseValidSimpleVersion() {
        ParsedMigration result = MigrationNameParser.parse(
                "db/migration/V1__init.sql",
                template
        );

        assertEquals("db/migration/V1__init.sql", result.relativePath());
        assertEquals("1", result.version().original());
        assertEquals("init", result.description());
        assertEquals("sql", result.extension());
    }

    @Test
    void testParseValidMultiSegmentVersion() {
        ParsedMigration result = MigrationNameParser.parse(
                "V1.2.3__add_user_table.sql",
                template
        );

        assertEquals("V1.2.3__add_user_table.sql", result.relativePath());
        assertEquals("1.2.3", result.version().original());
        assertEquals("add_user_table", result.description());
    }

    @Test
    void testParseValidWithPath() {
        ParsedMigration result = MigrationNameParser.parse(
                "migrations/V2024.1__create_index.sql",
                template
        );

        assertEquals("migrations/V2024.1__create_index.sql", result.relativePath());
    }

    @Test
    void testParseInvalidMissingPrefix() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("1__init.sql", template)
        );

        assertEquals("INVALID_NAME_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testParseInvalidMissingSeparator() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("V1_init.sql", template)
        );

        assertEquals("INVALID_NAME_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testParseInvalidExtension() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("V1__init.txt", template)
        );

        assertEquals("INVALID_EXTENSION", exception.getErrorCode());
    }

    @Test
    void testParseInvalidEmptyDescription() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("V1__.sql", template)
        );

        assertEquals("INVALID_NAME_TEMPLATE", exception.getErrorCode());
    }

    @Test
    void testParsePathTraversal() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("../V1__init.sql", template)
        );

        assertEquals("PATH_TRAVERSAL_DETECTED", exception.getErrorCode());
    }

    @Test
    void testParseDeepPathExceedsDepth() {
        MigrationNamingTemplate shallowTemplate = new MigrationNamingTemplate(
                1, 100, List.of("sql")
        );

        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("a/b/c/V1__init.sql", shallowTemplate)
        );

        assertEquals("PATH_DEPTH_EXCEEDED", exception.getErrorCode());
    }

    @Test
    void testParseLeadingPathStartsWithSlash() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationNameParser.parse("/V1__init.sql", template)
        );

        assertEquals("INVALID_PATH", exception.getErrorCode());
    }

    @Test
    void testVersionCompareLessThan() {
        MigrationVersion v1 = MigrationVersion.parse("1.0.0");
        MigrationVersion v2 = MigrationVersion.parse("2.0.0");

        assertEquals(-1, Integer.compare(v1.compareTo(v2), 0));
    }

    @Test
    void testVersionCompareGreaterThan() {
        MigrationVersion v1 = MigrationVersion.parse("1.5.0");
        MigrationVersion v2 = MigrationVersion.parse("1.0.0");

        assertEquals(1, Integer.compare(v1.compareTo(v2), 0));
    }

    @Test
    void testVersionCompareEqual() {
        MigrationVersion v1 = MigrationVersion.parse("1.2.3");
        MigrationVersion v2 = MigrationVersion.parse("1.2.3");

        assertEquals(0, v1.compareTo(v2));
        assertTrue(v1.equals(v2));
    }

    @Test
    void testVersionCompareDifferentSegmentCount() {
        MigrationVersion v1 = MigrationVersion.parse("1.0");
        MigrationVersion v2 = MigrationVersion.parse("1.0.0");

        assertEquals(0, v1.compareTo(v2));
        assertTrue(v1.equals(v2));
    }

    @Test
    void testVersionInvalidLeadingZero() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationVersion.parse("1.01.0")
        );

        assertEquals("INVALID_VERSION", exception.getErrorCode());
    }

    @Test
    void testVersionInvalidNegative() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationVersion.parse("-1.0.0")
        );

        assertEquals("INVALID_VERSION", exception.getErrorCode());
    }

    @Test
    void testVersionInvalidNonNumeric() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationVersion.parse("1.alpha.0")
        );

        assertEquals("INVALID_VERSION", exception.getErrorCode());
    }

    @Test
    void testVersionEmptyString() {
        DbMigrateException exception = assertThrows(DbMigrateException.class, () ->
                MigrationVersion.parse("")
        );

        assertEquals("INVALID_VERSION", exception.getErrorCode());
    }
}
