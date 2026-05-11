package com.devtools.wsdebug;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/wsdebug")
public class WsDebugController {

    private final WsSessionService service;

    public WsDebugController() {
        this.service = new WsSessionService();
    }

    public WsDebugController(WsSessionService service) {
        this.service = service;
    }

    public WsDebugController(WsSessionService.ConnectionFactory connectionFactory) {
        this.service = new WsSessionService(connectionFactory);
    }

    @PostMapping("/session")
    public ResponseEntity<WsApiResponse<WsSessionInfo>> createSession(
            @RequestBody WsSessionRequest request
    ) {
        try {
            WsSessionInfo result = service.createSession(request);
            return ResponseEntity.ok(WsApiResponse.success(result));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/session/{sessionId}")
    public ResponseEntity<WsApiResponse<WsSessionInfo>> getSessionInfo(
            @PathVariable String sessionId
    ) {
        try {
            WsSessionInfo result = service.getSessionInfo(sessionId);
            return ResponseEntity.ok(WsApiResponse.success(result));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/session")
    public ResponseEntity<WsApiResponse<List<WsSessionInfo>>> listSessions() {
        List<WsSessionInfo> result = service.listSessions();
        return ResponseEntity.ok(WsApiResponse.success(result));
    }

    @PostMapping("/send")
    public ResponseEntity<WsApiResponse<Void>> sendMessage(
            @RequestBody WsSendRequest request
    ) {
        try {
            service.sendMessage(request);
            return ResponseEntity.ok(WsApiResponse.success(null));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/messages/{sessionId}")
    public ResponseEntity<WsApiResponse<WsMessagesResponse>> getMessages(
            @PathVariable String sessionId,
            @RequestParam(required = false) Integer limit
    ) {
        try {
            List<WsMessage> messages = service.getMessages(sessionId, limit);
            WsMessagesResponse response = new WsMessagesResponse(
                    sessionId,
                    messages,
                    messages.size()
            );
            return ResponseEntity.ok(WsApiResponse.success(response));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/heartbeat/{sessionId}")
    public ResponseEntity<WsApiResponse<WsHeartbeatResult>> sendHeartbeat(
            @PathVariable String sessionId,
            @RequestParam(required = false, defaultValue = "5000") Long timeoutMs
    ) {
        try {
            WsHeartbeatResult result = service.sendHeartbeat(sessionId, timeoutMs);
            return ResponseEntity.ok(WsApiResponse.success(result));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @DeleteMapping("/session/{sessionId}")
    public ResponseEntity<WsApiResponse<WsSessionSummary>> closeSession(
            @PathVariable String sessionId,
            @RequestParam(required = false) String reason
    ) {
        try {
            WsSessionSummary result = service.closeSession(sessionId, reason);
            return ResponseEntity.ok(WsApiResponse.success(result));
        } catch (WsDebugException e) {
            return ResponseEntity.badRequest()
                    .body(WsApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
