package com.devtools.wsdebug;

import java.time.Instant;

public record WsMessage(
        String content,
        Instant receivedAt,
        MessageDirection direction,
        Integer sizeBytes
) {
    public enum MessageDirection {
        INBOUND,
        OUTBOUND
    }
}
