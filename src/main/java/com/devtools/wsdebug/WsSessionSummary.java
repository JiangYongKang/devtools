package com.devtools.wsdebug;

import java.util.List;

public record WsSessionSummary(
        WsSessionInfo info,
        List<WsMessage> recentMessages,
        String lastError
) {
}
