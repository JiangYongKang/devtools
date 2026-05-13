package com.devtools.dbmigrate.api;

import java.util.List;

public record DbMigrateRegisterRequest(
        List<String> relativePaths,
        String operator
) {
}
