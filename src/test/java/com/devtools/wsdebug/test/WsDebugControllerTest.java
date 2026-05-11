package com.devtools.wsdebug.test;

import com.devtools.wsdebug.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WsDebugControllerTest {

    private WsDebugController controller;
    private MockWebSocketConnection mockConnection;
    private WsSessionService service;

    @BeforeEach
    void setUp() {
        mockConnection = new MockWebSocketConnection();
        service = new WsSessionService(() -> mockConnection);
        controller = new WsDebugController(service);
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

        var response = controller.createSession(request);

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(WsSessionInfo.SessionStatus.CONNECTED, response.getBody().data().status());
        assertEquals("wsdebug", response.getBody().data().subProtocol());
    }

    @Test
    void testCreateSessionUrlNotAllowed() {
        WsSessionRequest request = new WsSessionRequest(
                "ws://evil.com/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        var response = controller.createSession(request);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("URL_NOT_ALLOWED", response.getBody().errorCode());
    }

    @Test
    void testCreateSessionInvalidUrl() {
        WsSessionRequest request = new WsSessionRequest(
                "http://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        var response = controller.createSession(request);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("INVALID_URL", response.getBody().errorCode());
    }

    @Test
    void testSendMessage() {
        WsSessionRequest createRequest = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                1024,
                0,
                100,
                300000,
                null
        );

        var createResponse = controller.createSession(createRequest);
        String sessionId = createResponse.getBody().data().sessionId();

        WsSendRequest sendRequest = new WsSendRequest(sessionId, "test message");
        var sendResponse = controller.sendMessage(sendRequest);

        assertEquals(200, sendResponse.getStatusCode().value());
        assertNotNull(sendResponse.getBody());
        assertTrue(sendResponse.getBody().success());

        List<String> sent = mockConnection.getSentMessages();
        assertEquals(1, sent.size());
        assertEquals("test message", sent.get(0));
    }

    @Test
    void testSendMessageSessionNotFound() {
        WsSendRequest sendRequest = new WsSendRequest("non-existent", "test");
        var response = controller.sendMessage(sendRequest);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("SESSION_NOT_FOUND", response.getBody().errorCode());
    }

    @Test
    void testGetSessionInfo() {
        WsSessionRequest createRequest = new WsSessionRequest(
                "ws://localhost:8080/test",
                "custom-proto",
                65536,
                0,
                100,
                300000,
                null
        );

        var createResponse = controller.createSession(createRequest);
        String sessionId = createResponse.getBody().data().sessionId();

        var infoResponse = controller.getSessionInfo(sessionId);

        assertEquals(200, infoResponse.getStatusCode().value());
        assertNotNull(infoResponse.getBody());
        assertTrue(infoResponse.getBody().success());
        assertEquals("custom-proto", infoResponse.getBody().data().subProtocol());
    }

    @Test
    void testCloseSession() {
        WsSessionRequest createRequest = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        var createResponse = controller.createSession(createRequest);
        String sessionId = createResponse.getBody().data().sessionId();

        var closeResponse = controller.closeSession(sessionId, "test reason");

        assertEquals(200, closeResponse.getStatusCode().value());
        assertNotNull(closeResponse.getBody());
        assertTrue(closeResponse.getBody().success());
        assertTrue(mockConnection.isClosed());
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

        controller.createSession(request1);
        controller.createSession(request2);

        var listResponse = controller.listSessions();

        assertEquals(200, listResponse.getStatusCode().value());
        assertNotNull(listResponse.getBody());
        assertTrue(listResponse.getBody().success());
        assertEquals(2, listResponse.getBody().data().size());
    }

    @Test
    void testGetMessages() {
        WsSessionRequest createRequest = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        var createResponse = controller.createSession(createRequest);
        String sessionId = createResponse.getBody().data().sessionId();

        mockConnection.simulateMessage("message 1");
        mockConnection.simulateMessage("message 2");
        mockConnection.simulateMessage("message 3");

        var messagesResponse = controller.getMessages(sessionId, 10);

        assertEquals(200, messagesResponse.getStatusCode().value());
        assertNotNull(messagesResponse.getBody());
        assertTrue(messagesResponse.getBody().success());
        assertEquals(3, messagesResponse.getBody().data().totalCount());
        assertEquals(3, messagesResponse.getBody().data().messages().size());
        assertEquals("message 1", messagesResponse.getBody().data().messages().get(0).content());
        assertEquals("message 2", messagesResponse.getBody().data().messages().get(1).content());
        assertEquals("message 3", messagesResponse.getBody().data().messages().get(2).content());
    }

    @Test
    void testHeartbeat() {
        WsSessionRequest createRequest = new WsSessionRequest(
                "ws://localhost:8080/test",
                null,
                65536,
                0,
                100,
                300000,
                null
        );

        var createResponse = controller.createSession(createRequest);
        String sessionId = createResponse.getBody().data().sessionId();

        var heartbeatResponse = controller.sendHeartbeat(sessionId, 5000L);

        assertEquals(200, heartbeatResponse.getStatusCode().value());
        assertNotNull(heartbeatResponse.getBody());
        assertTrue(heartbeatResponse.getBody().success());
    }

    @Test
    void testNullInput() {
        var response = controller.createSession(null);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertEquals("NULL_INPUT", response.getBody().errorCode());
    }
}
