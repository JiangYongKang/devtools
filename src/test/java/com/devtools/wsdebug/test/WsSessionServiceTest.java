package com.devtools.wsdebug.test;

import com.devtools.wsdebug.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class WsSessionServiceTest {

    private WsSessionService service;
    private MockWebSocketConnection mockConnection;

    @BeforeEach
    void setUp() {
        mockConnection = new MockWebSocketConnection();
        service = new WsSessionService(() -> mockConnection);
    }

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.shutdown();
        }
    }

    @Test
    void testCreateSessionSuccess() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                "wsdebug",
                65536,
                30000,
                100,
                300000,
                null
        );

        WsSessionInfo info = service.createSession(request);

        assertNotNull(info);
        assertNotNull(info.sessionId());
        assertEquals("ws://localhost:8080/test", info.url());
        assertEquals(WsSessionInfo.SessionStatus.CONNECTED, info.status());
        assertEquals("wsdebug", info.subProtocol());
    }

    @Test
    void testCreateSessionWithInitialMessage() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                "wsdebug",
                65536,
                30000,
                100,
                300000,
                "hello"
        );

        service.createSession(request);

        List<String> sent = mockConnection.getSentMessages();
        assertEquals(1, sent.size());
        assertEquals("hello", sent.get(0));
    }

    @Test
    void testSendMessage() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                1024,
                0,
                100,
                300000,
                null
        );

        WsSessionInfo info = service.createSession(request);

        service.sendMessage(new WsSendRequest(info.sessionId(), "test message"));

        List<String> sent = mockConnection.getSentMessages();
        assertEquals(1, sent.size());
        assertEquals("test message", sent.get(0));
    }

    @Test
    void testMessageTooLarge() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                10,
                0,
                100,
                300000,
                null
        );

        WsSessionInfo info = service.createSession(request);

        WsDebugException e = assertThrows(WsDebugException.class, () ->
                service.sendMessage(new WsSendRequest(info.sessionId(), "this message is way too long"))
        );

        assertEquals("MESSAGE_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testUrlNotAllowed() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://evil.example.com/hack",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        WsDebugException e = assertThrows(WsDebugException.class, () ->
                service.createSession(request)
        );

        assertEquals("URL_NOT_ALLOWED", e.getErrorCode());
    }

    @Test
    void testInvalidUrl() {
        WsSessionRequest request = new WsSessionRequest(
                "http://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        WsDebugException e = assertThrows(WsDebugException.class, () ->
                service.createSession(request)
        );

        assertEquals("INVALID_URL", e.getErrorCode());
    }

    @Test
    void testHandshakeFailure() {
        MockWebSocketConnection failingConnection = new MockWebSocketConnection(true, "Handshake rejected");
        WsSessionService failingService = new WsSessionService(() -> failingConnection);

        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        WsDebugException e = assertThrows(WsDebugException.class, () ->
                failingService.createSession(request)
        );

        assertTrue(e.getErrorCode().contains("HANDSHAKE") || e.getErrorCode().contains("CONNECTION"));
        failingService.shutdown();
    }

    @Test
    void testSessionNotFound() {
        WsDebugException e = assertThrows(WsDebugException.class, () ->
                service.getSessionInfo("non-existent-id")
        );

        assertEquals("SESSION_NOT_FOUND", e.getErrorCode());
    }

    @Test
    void testCloseSession() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        WsSessionInfo info = service.createSession(request);

        WsSessionSummary summary = service.closeSession(info.sessionId(), "test close");

        assertNotNull(summary);
        assertTrue(mockConnection.isClosed());

        WsDebugException e = assertThrows(WsDebugException.class, () ->
                service.getSessionInfo(info.sessionId())
        );
        assertEquals("SESSION_NOT_FOUND", e.getErrorCode());
    }

    @Test
    void testListSessions() {
        WsSessionRequest request1 = new WsSessionRequest(
                "ws://localhost:8080/test1",
                null,
                65536,
                0,
                100,
                300000,
                null
        );
        WsSessionRequest request2 = new WsSessionRequest(
                "ws://localhost:8080/test2",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        service.createSession(request1);
        service.createSession(request2);

        List<WsSessionInfo> sessions = service.listSessions();
        assertEquals(2, sessions.size());
    }
}
