package com.devtools.cron;

import java.time.LocalDateTime;
import java.util.List;

public record CronApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> CronApiResponse<T> success(T data) {
        return new CronApiResponse<>(true, data, null, null);
    }

    public static <T> CronApiResponse<T> error(String errorCode, String errorMessage) {
        return new CronApiResponse<>(false, null, errorCode, errorMessage);
    }
}
