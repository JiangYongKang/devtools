package com.devtools.msgidem.api;

import com.devtools.msgidem.MsgIdemConfig;
import com.devtools.msgidem.MsgIdemRequest;
import com.devtools.msgidem.MsgIdemException;

import java.util.Map;

public record MsgIdemApiRequest(
        String businessKey,
        String deliveryId,
        String messageBody,
        Map<String, String> metadata,
        Long windowSeconds,
        Integer maxRetryBudget
) {

    public MsgIdemRequest toServiceRequest() {
        MsgIdemConfig config = buildConfig();
        return new MsgIdemRequest(
                businessKey,
                deliveryId,
                messageBody != null ? messageBody : "",
                metadata != null ? metadata : Map.of(),
                config
        );
    }

    public MsgIdemConfig buildConfig() {
        MsgIdemConfig base = MsgIdemConfig.defaultConfig();

        long window = windowSeconds != null ? windowSeconds : base.windowSeconds();
        int budget = maxRetryBudget != null ? maxRetryBudget : base.maxRetryBudget();

        if (window <= 0) {
            throw new MsgIdemException("INVALID_CONFIG", "windowSeconds must be positive");
        }
        if (budget < 0) {
            throw new MsgIdemException("INVALID_CONFIG", "maxRetryBudget must be non-negative");
        }

        return new MsgIdemConfig(window, budget, base.maxMetadataSize(), base.maxMessageSize());
    }
}
