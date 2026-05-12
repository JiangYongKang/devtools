package com.devtools.idemkey;

import java.time.Instant;

public record IdemKeyApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> IdemKeyApiResponse<T> success(T data) {
        return new IdemKeyApiResponse<>(true, data, null, null);
    }

    public static <T> IdemKeyApiResponse<T> error(String errorCode, String errorMessage) {
        return new IdemKeyApiResponse<>(false, null, errorCode, errorMessage);
    }

    public record IdemKeyResultData(
            String idemKey,
            String state,
            Instant firstSeenAt,
            Instant currentSeenAt,
            long windowRemainingSeconds
    ) {
        public static IdemKeyResultData from(IdemKeyResult result) {
            return new IdemKeyResultData(
                    result.idemKey(),
                    result.state().name(),
                    result.firstSeenAt(),
                    result.currentSeenAt(),
                    result.windowRemainingSeconds()
            );
        }
    }
}
