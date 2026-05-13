package com.devtools.dbmigrate;

public record ParsedMigration(
        String relativePath,
        MigrationVersion version,
        String description,
        String extension
) {
}
