package com.devtools.wsdebug;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class StandardWebSocketConnection implements WebSocketConnection {

    private static final String ERROR_CODE_HANDSHAKE_FAILED = "HANDSHAKE_FAILED";
    private static final String ERROR_CODE_CONNECTION_TIMEOUT = "CONNECTION_TIMEOUT";
    private static final String ERROR_CODE_SEND_FAILED = "SEND_FAILED";

    private final HttpClient httpClient;
    private final int connectTimeoutSeconds;
    private WebSocket webSocket;
    private volatile ConnectionListener listener;
    private final CountDownLatch connectLatch = new CountDownLatch(1);
    private volatile Throwable connectError;
    private volatile long lastPongSentTime;
    private volatile long lastPongReceivedTime;
    private final AtomicBoolean open = new AtomicBoolean(false);

    public StandardWebSocketConnection() {
        this(30);
    }

    public StandardWebSocketConnection(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(connectTimeoutSeconds))
                .build();
    }

    @Override
    public void connect(URI uri, String subProtocol, ConnectionListener listener) throws WsDebugException {
        this.listener = listener;

        WebSocket.Builder builder = httpClient.newWebSocketBuilder();
        if (subProtocol != null && !subProtocol.isBlank()) {
            builder.subprotocols(subProtocol);
        }

        try {
            builder.buildAsync(uri, new WebSocket.Listener() {
                @Override
                public void onOpen(WebSocket ws) {
                    webSocket = ws;
                    open.set(true);
                    connectLatch.countDown();
                    if (listener != null) {
                        listener.onOpen();
                    }
                    WebSocket.Listener.super.onOpen(ws);
                }

                @Override
                public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                    if (listener != null) {
                        listener.onMessage(data.toString());
                    }
                    ws.request(1);
                    return null;
                }

                @Override
                public CompletionStage<?> onPong(WebSocket ws, ByteBuffer message) {
                    lastPongReceivedTime = System.currentTimeMillis();
                    if (listener != null) {
                        listener.onPong();
                    }
                    return null;
                }

                @Override
                public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
                    open.set(false);
                    if (listener != null) {
                        listener.onClose(statusCode, reason);
                    }
                    connectLatch.countDown();
                    return null;
                }

                @Override
                public void onError(WebSocket ws, Throwable error) {
                    open.set(false);
                    connectError = error;
                    if (listener != null) {
                        listener.onError(error);
                    }
                    connectLatch.countDown();
                }
            }).join();

            boolean connected = connectLatch.await(connectTimeoutSeconds, TimeUnit.SECONDS);
            if (!connected) {
                throw new WsDebugException(ERROR_CODE_CONNECTION_TIMEOUT,
                        "Connection timeout after " + connectTimeoutSeconds + " seconds");
            }

            if (connectError != null) {
                throw new WsDebugException(ERROR_CODE_HANDSHAKE_FAILED,
                        "Handshake failed: " + connectError.getMessage(), connectError);
            }

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WsDebugException(ERROR_CODE_CONNECTION_TIMEOUT, "Connection interrupted", e);
        } catch (Exception e) {
            if (e instanceof WsDebugException) {
                throw e;
            }
            throw new WsDebugException(ERROR_CODE_HANDSHAKE_FAILED,
                    "Connection failed: " + e.getMessage(), e);
        }
    }

    @Override
    public void sendText(String message) throws WsDebugException {
        if (webSocket == null || !open.get()) {
            throw new WsDebugException("NOT_CONNECTED", "WebSocket is not connected");
        }
        try {
            webSocket.sendText(message, true).join();
        } catch (Exception e) {
            throw new WsDebugException(ERROR_CODE_SEND_FAILED,
                    "Failed to send message: " + e.getMessage(), e);
        }
    }

    @Override
    public void sendPing() throws WsDebugException {
        if (webSocket == null || !open.get()) {
            throw new WsDebugException("NOT_CONNECTED", "WebSocket is not connected");
        }
        lastPongSentTime = System.currentTimeMillis();
        try {
            webSocket.sendPing(ByteBuffer.allocate(0)).join();
        } catch (Exception e) {
            throw new WsDebugException("HEARTBEAT_FAILED",
                    "Failed to send ping: " + e.getMessage(), e);
        }
    }

    @Override
    public void close(int statusCode, String reason) {
        open.set(false);
        if (webSocket != null) {
            try {
                webSocket.sendClose(statusCode, reason != null ? reason : "").join();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public boolean isOpen() {
        return webSocket != null && open.get();
    }

    public long getLastPongReceivedTime() {
        return lastPongReceivedTime;
    }

    public long getLastPongSentTime() {
        return lastPongSentTime;
    }
}
