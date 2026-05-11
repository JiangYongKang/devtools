package com.devtools.wsdebug;

public record WsSessionRequest(
        String url,
        String subProtocol,
        Integer maxMessageSize,
        Integer heartbeatIntervalMs,
        Integer maxPendingMessages,
        Integer maxLifetimeMs,
        String initialMessage
) {
}
