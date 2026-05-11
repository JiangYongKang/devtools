package com.devtools.wsdebug;

import java.util.List;

public record WsMessagesResponse(
        String sessionId,
        List<WsMessage> messages,
        Integer totalCount
) {
}
