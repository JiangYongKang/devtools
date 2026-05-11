package com.devtools.wsdebug.test;

import com.devtools.wsdebug.WebSocketConnection;
import com.devtools.wsdebug.WsDebugException;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MockWebSocketConnection implements WebSocketConnection {

    private static final int CONNECT_TIMEOUT_SECONDS = 5;

    private final boolean shouldFailConnect;
    private final String connectFailureReason;
    private final List<String> sentMessages = new ArrayList<>();
    private final List<String> pingMessages = new ArrayList<>();
    private volatile ConnectionListener listener;
    private volatile boolean open = false;
    private volatile boolean closed = false;
    private final CountDownLatch connectLatch = new CountDownLatch(1);
    private volatile Throwable connectError;

    public MockWebSocketConnection() {
        this(false, null);
    }

    public MockWebSocketConnection(boolean shouldFailConnect, String connectFailureReason) {
        this.shouldFailConnect = shouldFailConnect;
        this.connectFailureReason = connectFailureReason;
    }

    @Override
    public void connect(URI uri, String subProtocol, ConnectionListener listener) throws WsDebugException {
        this.listener = listener;

        if (shouldFailConnect) {
            RuntimeException error = new RuntimeException(connectFailureReason != null ?
                    connectFailureReason : "Connection failed");
            this.connectError = error;
            listener.onError(error);
            connectLatch.countDown();
        } else {
            open = true;
            listener.onOpen();
            connectLatch.countDown();
        }

        try {
            boolean connected = connectLatch.await(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!connected) {
                throw new WsDebugException("CONNECTION_TIMEOUT",
                        "Connection timeout after " + CONNECT_TIMEOUT_SECONDS + " seconds");
            }

            if (connectError != null) {
                throw new WsDebugException("HANDSHAKE_FAILED",
                        "Handshake failed: " + connectError.getMessage(), connectError);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WsDebugException("CONNECTION_TIMEOUT", "Connection interrupted", e);
        }
    }

    public void waitForConnect(long timeout, TimeUnit unit) throws InterruptedException {
        connectLatch.await(timeout, unit);
    }

    @Override
    public void sendText(String message) {
        sentMessages.add(message);
    }

    @Override
    public void sendPing() {
        pingMessages.add("ping");
        if (listener != null) {
            listener.onPong();
        }
    }

    @Override
    public void close(int statusCode, String reason) {
        closed = true;
        open = false;
        if (listener != null) {
            listener.onClose(statusCode, reason);
        }
    }

    @Override
    public boolean isOpen() {
        return open && !closed;
    }

    public void simulateMessage(String message) {
        if (listener != null) {
            listener.onMessage(message);
        }
    }

    public void simulateClose(int statusCode, String reason) {
        if (listener != null) {
            listener.onClose(statusCode, reason);
        }
        open = false;
    }

    public List<String> getSentMessages() {
        return new ArrayList<>(sentMessages);
    }

    public List<String> getPingMessages() {
        return new ArrayList<>(pingMessages);
    }

    public boolean isClosed() {
        return closed;
    }
}
