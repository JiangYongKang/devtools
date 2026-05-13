package com.devtools.msgidem.api;

import com.devtools.msgidem.DeadLetterReason;
import com.devtools.msgidem.MsgIdemResult;

import java.time.Instant;
import java.util.Map;

public record MsgIdemApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    public static <T> MsgIdemApiResponse<T> success(T data) {
        return new MsgIdemApiResponse<>(true, data, null, null);
    }

    public static <T> MsgIdemApiResponse<T> error(String errorCode, String errorMessage) {
        return new MsgIdemApiResponse<>(false, null, errorCode, errorMessage);
    }

    public record MsgIdemResultData(
            String compositeKey,
            String state,
            Instant firstSeenAt,
            Instant lastAttemptAt,
            int retryCount,
            int remainingBudget,
            String deadLetterReason,
            String errorMessage
    ) {
        public static MsgIdemResultData from(MsgIdemResult result) {
            return new MsgIdemResultData(
                    result.compositeKey(),
                    result.state().name(),
                    result.firstSeenAt(),
                    result.lastAttemptAt(),
                    result.retryCount(),
                    result.remainingBudget(),
                    result.deadLetterReason() != null ? result.deadLetterReason().name() : null,
                    result.errorMessage()
            );
        }
    }

    public record MarkSuccessRequest(
            String compositeKey,
            Long windowSeconds,
            Integer maxRetryBudget
    ) {
        public MsgIdemConfigWrapper toConfig() {
            MsgIdemApiRequest dummy = new MsgIdemApiRequest(
                    null, null, null, null, windowSeconds, maxRetryBudget
            );
            return new MsgIdemConfigWrapper(dummy.buildConfig());
        }
    }

    public record MarkFailureRequest(
            String compositeKey,
            String errorMessage,
            Long windowSeconds,
            Integer maxRetryBudget
    ) {
        public MsgIdemConfigWrapper toConfig() {
            MsgIdemApiRequest dummy = new MsgIdemApiRequest(
                    null, null, null, null, windowSeconds, maxRetryBudget
            );
            return new MsgIdemConfigWrapper(dummy.buildConfig());
        }
    }

    public record QueryRequest(
            String compositeKey,
            Long windowSeconds,
            Integer maxRetryBudget
    ) {
        public MsgIdemConfigWrapper toConfig() {
            MsgIdemApiRequest dummy = new MsgIdemApiRequest(
                    null, null, null, null, windowSeconds, maxRetryBudget
            );
            return new MsgIdemConfigWrapper(dummy.buildConfig());
        }
    }

    public record DeadLetterPayloadData(
            String compositeKey,
            String businessKey,
            String deliveryId,
            String reason,
            String originalMessage,
            Map<String, String> metadata,
            int retryCount,
            Instant firstSeenAt,
            Instant deadLetteredAt,
            String lastErrorMessage
    ) {
    }

    public record MsgIdemConfigWrapper(
            com.devtools.msgidem.MsgIdemConfig config
    ) {
    }
}
