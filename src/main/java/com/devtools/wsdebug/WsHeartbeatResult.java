package com.devtools.wsdebug;

public record WsHeartbeatResult(
        String sessionId,
        boolean success,
        Long roundTripMs,
        String error
) {
}
