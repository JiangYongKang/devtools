package com.devtools.msgidem;

import java.util.Map;

public record MsgIdemRequest(
        String businessKey,
        String deliveryId,
        String messageBody,
        Map<String, String> metadata,
        MsgIdemConfig config
) {

    public MsgIdemRequest(String businessKey, String deliveryId, String messageBody) {
        this(businessKey, deliveryId, messageBody, Map.of(), MsgIdemConfig.defaultConfig());
    }
}
