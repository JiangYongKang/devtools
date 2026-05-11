package com.devtools.wsdebug;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

public class WsSessionService {

    private static final String ERROR_CODE_SESSION_NOT_FOUND = "SESSION_NOT_FOUND";
    private static final String ERROR_CODE_INVALID_URL = "INVALID_URL";
    private static final String ERROR_CODE_URL_NOT_ALLOWED = "URL_NOT_ALLOWED";
    private static final String ERROR_CODE_MESSAGE_TOO_LARGE = "MESSAGE_TOO_LARGE";
    private static final String ERROR_CODE_SESSION_EXPIRED = "SESSION_EXPIRED";

    private static final String DEFAULT_SUB_PROTOCOL = "wsdebug";
    private static final int DEFAULT_MAX_MESSAGE_SIZE = 64 * 1024;
    private static final int DEFAULT_HEARTBEAT_INTERVAL_MS = 30000;
    private static final int DEFAULT_MAX_PENDING_MESSAGES = 100;
    private static final int DEFAULT_MAX_LIFETIME_MS = 300000;

    private static final List<String> ALLOWED_HOSTS = Arrays.asList(
            "localhost",
            "127.0.0.1",
            "0.0.0.0",
            "ws.ifelse.io"
    );

    private final Map<String, WsSession> sessions = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final ConnectionFactory connectionFactory;

    public WsSessionService() {
        this(StandardWebSocketConnection::new);
    }

    public WsSessionService(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
        startCleanupTask();
    }

    private void startCleanupTask() {
        scheduler.scheduleAtFixedRate(() -> {
            Instant now = Instant.now();
            sessions.entrySet().removeIf(entry -> {
                WsSession session = entry.getValue();
                if (session.expiresAt.isBefore(now)) {
                    session.close(1001, "Session expired");
                    return true;
                }
                return false;
            });
        }, 10, 10, TimeUnit.SECONDS);
    }

    public WsSessionInfo createSession(WsSessionRequest request) throws WsDebugException {
        if (request == null || request.url() == null || request.url().isBlank()) {
            throw new WsDebugException("NULL_INPUT", "URL is required");
        }

        URI uri;
        try {
            uri = new URI(request.url());
        } catch (URISyntaxException e) {
            throw new WsDebugException(ERROR_CODE_INVALID_URL, "Invalid URL: " + request.url());
        }

        validateUrl(uri);

        String subProtocol = request.subProtocol() != null ? request.subProtocol() : DEFAULT_SUB_PROTOCOL;
        int maxMessageSize = request.maxMessageSize() != null ? request.maxMessageSize() : DEFAULT_MAX_MESSAGE_SIZE;
        int heartbeatIntervalMs = request.heartbeatIntervalMs() != null ?
                request.heartbeatIntervalMs() : DEFAULT_HEARTBEAT_INTERVAL_MS;
        int maxPendingMessages = request.maxPendingMessages() != null ?
                request.maxPendingMessages() : DEFAULT_MAX_PENDING_MESSAGES;
        int maxLifetimeMs = request.maxLifetimeMs() != null ?
                request.maxLifetimeMs() : DEFAULT_MAX_LIFETIME_MS;

        String sessionId = UUID.randomUUID().toString();
        Instant createdAt = Instant.now();
        WsSession session = new WsSession(
                sessionId,
                uri,
                subProtocol,
                maxMessageSize,
                heartbeatIntervalMs,
                maxPendingMessages,
                createdAt,
                createdAt.plusMillis(maxLifetimeMs),
                connectionFactory
        );

        sessions.put(sessionId, session);

        try {
            session.connect();
            if (request.initialMessage() != null && !request.initialMessage().isBlank()) {
                session.send(request.initialMessage());
            }
        } catch (WsDebugException e) {
            sessions.remove(sessionId);
            session.close(1001, e.getMessage());
            throw e;
        }

        return session.getInfo();
    }

    private void validateUrl(URI uri) throws WsDebugException {
        String scheme = uri.getScheme();
        if (!"ws".equals(scheme) && !"wss".equals(scheme)) {
            throw new WsDebugException(ERROR_CODE_INVALID_URL,
                    "Unsupported scheme: " + scheme + ". Only ws:// and wss:// are supported");
        }

        String host = uri.getHost();
        if (host == null) {
            throw new WsDebugException(ERROR_CODE_INVALID_URL, "URL must have a host");
        }

        boolean allowed = ALLOWED_HOSTS.stream().anyMatch(allowedHost ->
                host.equals(allowedHost) || host.endsWith("." + allowedHost)
        );

        if (!allowed) {
            throw new WsDebugException(ERROR_CODE_URL_NOT_ALLOWED,
                    "Host not allowed: " + host + ". Allowed hosts: " + ALLOWED_HOSTS);
        }
    }

    public WsSessionInfo getSessionInfo(String sessionId) throws WsDebugException {
        WsSession session = getSession(sessionId);
        return session.getInfo();
    }

    public List<WsSessionInfo> listSessions() {
        return sessions.values().stream()
                .map(WsSession::getInfo)
                .toList();
    }

    public void sendMessage(WsSendRequest request) throws WsDebugException {
        if (request == null || request.sessionId() == null) {
            throw new WsDebugException("NULL_INPUT", "Session ID is required");
        }
        if (request.message() == null) {
            throw new WsDebugException("NULL_INPUT", "Message is required");
        }

        WsSession session = getSession(request.sessionId());
        session.send(request.message());
    }

    public List<WsMessage> getMessages(String sessionId, Integer limit) throws WsDebugException {
        WsSession session = getSession(sessionId);
        return session.getRecentMessages(limit != null ? limit : 50);
    }

    public WsHeartbeatResult sendHeartbeat(String sessionId, long timeoutMs) throws WsDebugException {
        WsSession session = getSession(sessionId);
        return session.sendHeartbeat(timeoutMs);
    }

    public WsSessionSummary closeSession(String sessionId, String reason) throws WsDebugException {
        WsSession session = sessions.remove(sessionId);
        if (session == null) {
            throw new WsDebugException(ERROR_CODE_SESSION_NOT_FOUND,
                    "Session not found: " + sessionId);
        }
        session.close(1001, reason != null ? reason : "Client requested close");
        return new WsSessionSummary(
                session.getInfo(),
                session.getRecentMessages(10),
                session.getLastError()
        );
    }

    private WsSession getSession(String sessionId) throws WsDebugException {
        WsSession session = sessions.get(sessionId);
        if (session == null) {
            throw new WsDebugException(ERROR_CODE_SESSION_NOT_FOUND,
                    "Session not found: " + sessionId);
        }
        if (session.isExpired()) {
            sessions.remove(sessionId);
            throw new WsDebugException(ERROR_CODE_SESSION_EXPIRED,
                    "Session expired: " + sessionId);
        }
        return session;
    }

    public void shutdown() {
        scheduler.shutdown();
        sessions.values().forEach(session -> session.close(1001, "Service shutdown"));
        sessions.clear();
    }

    public interface ConnectionFactory {
        WebSocketConnection create();
    }

    private class WsSession {

        private final String id;
        private final URI uri;
        private final String subProtocol;
        private final int maxMessageSize;
        private final int heartbeatIntervalMs;
        private final int maxPendingMessages;
        private final Instant createdAt;
        private final Instant expiresAt;

        private final WebSocketConnection connection;
        private final BlockingQueue<WsMessage> receivedMessages;
        private final AtomicInteger receivedCount = new AtomicInteger(0);
        private final AtomicInteger sentCount = new AtomicInteger(0);
        private final AtomicBoolean connected = new AtomicBoolean(false);
        private final AtomicBoolean closed = new AtomicBoolean(false);
        private final ReentrantLock sendLock = new ReentrantLock();

        private volatile WsSessionInfo.SessionStatus status = WsSessionInfo.SessionStatus.CONNECTING;
        private volatile String closeReason;
        private volatile String lastError;
        private volatile ScheduledFuture<?> heartbeatFuture;
        private volatile long lastHeartbeatRoundTrip = -1;
        private volatile long lastPongSentTime = -1;

        public WsSession(String id, URI uri, String subProtocol, int maxMessageSize,
                         int heartbeatIntervalMs, int maxPendingMessages, Instant createdAt,
                         Instant expiresAt, ConnectionFactory factory) {
            this.id = id;
            this.uri = uri;
            this.subProtocol = subProtocol;
            this.maxMessageSize = maxMessageSize;
            this.heartbeatIntervalMs = heartbeatIntervalMs;
            this.maxPendingMessages = maxPendingMessages;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.connection = factory.create();
            this.receivedMessages = new LinkedBlockingQueue<>(maxPendingMessages);
        }

        public void connect() throws WsDebugException {
            connection.connect(uri, subProtocol, new WebSocketConnection.ConnectionListener() {
                @Override
                public void onOpen() {
                    status = WsSessionInfo.SessionStatus.CONNECTED;
                    connected.set(true);
                    startHeartbeat();
                }

                @Override
                public void onMessage(String message) {
                    if (message.length() > maxMessageSize) {
                        lastError = "Message size exceeded: " + message.length() + " > " + maxMessageSize;
                        status = WsSessionInfo.SessionStatus.ERROR;
                        close(1009, "Message too large");
                        return;
                    }

                    WsMessage wsMessage = new WsMessage(
                            message,
                            Instant.now(),
                            WsMessage.MessageDirection.INBOUND,
                            message.getBytes().length
                    );

                    boolean added = receivedMessages.offer(wsMessage);
                    if (!added) {
                        receivedMessages.poll();
                        receivedMessages.offer(wsMessage);
                    }
                    receivedCount.incrementAndGet();
                }

                @Override
                public void onPong() {
                    if (lastPongSentTime > 0) {
                        lastHeartbeatRoundTrip = System.currentTimeMillis() - lastPongSentTime;
                    }
                }

                @Override
                public void onClose(int statusCode, String reason) {
                    status = WsSessionInfo.SessionStatus.DISCONNECTED;
                    closeReason = reason;
                    connected.set(false);
                    stopHeartbeat();
                }

                @Override
                public void onError(Throwable error) {
                    status = WsSessionInfo.SessionStatus.ERROR;
                    lastError = error.getMessage();
                    connected.set(false);
                    stopHeartbeat();
                }
            });
        }

        private void startHeartbeat() {
            if (heartbeatIntervalMs > 0) {
                heartbeatFuture = scheduler.scheduleAtFixedRate(() -> {
                    if (connected.get() && !closed.get()) {
                        try {
                            connection.sendPing();
                        } catch (Exception e) {
                            lastError = "Heartbeat failed: " + e.getMessage();
                        }
                    }
                }, heartbeatIntervalMs, heartbeatIntervalMs, TimeUnit.MILLISECONDS);
            }
        }

        private void stopHeartbeat() {
            if (heartbeatFuture != null) {
                heartbeatFuture.cancel(false);
                heartbeatFuture = null;
            }
        }

        public void send(String message) throws WsDebugException {
            if (message.length() > maxMessageSize) {
                throw new WsDebugException(ERROR_CODE_MESSAGE_TOO_LARGE,
                        "Message size (" + message.length() + ") exceeds limit (" + maxMessageSize + ")");
            }

            if (!connected.get() || closed.get()) {
                throw new WsDebugException("NOT_CONNECTED", "Session is not connected");
            }

            sendLock.lock();
            try {
                connection.sendText(message);
                sentCount.incrementAndGet();
            } finally {
                sendLock.unlock();
            }
        }

        public WsHeartbeatResult sendHeartbeat(long timeoutMs) throws WsDebugException {
            if (!connected.get() || closed.get()) {
                throw new WsDebugException("NOT_CONNECTED", "Session is not connected");
            }

            long startTime = System.currentTimeMillis();
            lastHeartbeatRoundTrip = -1;
            lastPongSentTime = startTime;

            try {
                connection.sendPing();
            } catch (WsDebugException e) {
                return new WsHeartbeatResult(id, false, null, e.getMessage());
            }

            long deadline = startTime + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                if (lastHeartbeatRoundTrip > 0) {
                    return new WsHeartbeatResult(id, true, lastHeartbeatRoundTrip, null);
                }
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return new WsHeartbeatResult(id, false, null, "Interrupted");
                }
            }

            return new WsHeartbeatResult(id, false, null, "Heartbeat timeout");
        }

        public List<WsMessage> getRecentMessages(int limit) {
            List<WsMessage> result = new ArrayList<>();
            WsMessage[] messages = receivedMessages.toArray(new WsMessage[0]);
            int start = Math.max(0, messages.length - limit);
            for (int i = start; i < messages.length; i++) {
                result.add(messages[i]);
            }
            return result;
        }

        public void close(int statusCode, String reason) {
            if (closed.compareAndSet(false, true)) {
                stopHeartbeat();
                closeReason = reason;
                status = WsSessionInfo.SessionStatus.DISCONNECTED;
                connection.close(statusCode, reason);
                connected.set(false);
            }
        }

        public boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }

        public WsSessionInfo getInfo() {
            return new WsSessionInfo(
                    id,
                    uri.toString(),
                    subProtocol,
                    createdAt,
                    expiresAt,
                    status,
                    closeReason,
                    receivedCount.get(),
                    sentCount.get()
            );
        }

        public String getLastError() {
            return lastError;
        }
    }
}
