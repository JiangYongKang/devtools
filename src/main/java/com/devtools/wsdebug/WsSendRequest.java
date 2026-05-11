package com.devtools.wsdebug;

public record WsSendRequest(
        String sessionId,
        String message
) {
}
