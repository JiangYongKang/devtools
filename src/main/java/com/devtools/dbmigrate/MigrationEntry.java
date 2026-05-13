package com.devtools.dbmigrate;

import java.time.Instant;
import java.util.List;

public record MigrationEntry(
        String relativePath,
        MigrationVersion version,
        String description,
        String extension,
        String batchId,
        Instant registeredAt,
        String operator
) {

    public static MigrationEntry fromParsed(
            ParsedMigration parsed,
            String batchId,
            Instant registeredAt,
            String operator
    ) {
        return new MigrationEntry(
                parsed.relativePath(),
                parsed.version(),
                parsed.description(),
                parsed.extension(),
                batchId,
                registeredAt,
                operator
        );
    }
}
