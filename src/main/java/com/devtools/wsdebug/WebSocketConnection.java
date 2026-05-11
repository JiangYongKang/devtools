package com.devtools.wsdebug;

import java.net.URI;
import java.util.function.Consumer;

public interface WebSocketConnection {

    void connect(URI uri, String subProtocol, ConnectionListener listener) throws WsDebugException;

    void sendText(String message) throws WsDebugException;

    void sendPing() throws WsDebugException;

    void close(int statusCode, String reason);

    boolean isOpen();

    interface ConnectionListener {
        void onOpen();

        void onMessage(String message);

        void onPong();

        void onClose(int statusCode, String reason);

        void onError(Throwable error);
    }
}
