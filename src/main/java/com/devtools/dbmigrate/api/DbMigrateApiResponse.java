package com.devtools.dbmigrate.api;

public record DbMigrateApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> DbMigrateApiResponse<T> success(T data) {
        return new DbMigrateApiResponse<>(true, data, null, null);
    }

    public static <T> DbMigrateApiResponse<T> error(String errorCode, String errorMessage) {
        return new DbMigrateApiResponse<>(false, null, errorCode, errorMessage);
    }
}
