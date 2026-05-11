package com.devtools.wsdebug;

import java.time.Instant;

public record WsSessionInfo(
        String sessionId,
        String url,
        String subProtocol,
        Instant createdAt,
        Instant expiresAt,
        SessionStatus status,
        String closeReason,
        Integer receivedMessageCount,
        Integer sentMessageCount
) {
    public enum SessionStatus {
        CONNECTING,
        CONNECTED,
        DISCONNECTED,
        ERROR,
        EXPIRED
    }
}
