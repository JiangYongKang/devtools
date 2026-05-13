package com.devtools.msgidem.api;

import com.devtools.msgidem.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/msgidem")
public class MsgIdemController {

    private final MsgIdemService msgIdemService;

    @Autowired
    public MsgIdemController(MsgIdemService msgIdemService) {
        this.msgIdemService = msgIdemService;
    }

    @PostMapping("/check")
    public ResponseEntity<MsgIdemApiResponse<MsgIdemApiResponse.MsgIdemResultData>> check(
            @RequestBody MsgIdemApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            MsgIdemResult result = msgIdemService.checkAndStartProcessing(request.toServiceRequest());
            return ResponseEntity.ok(MsgIdemApiResponse.success(
                    MsgIdemApiResponse.MsgIdemResultData.from(result)));
        } catch (MsgIdemException e) {
            return ResponseEntity.badRequest()
                    .body(MsgIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/mark-success")
    public ResponseEntity<MsgIdemApiResponse<MsgIdemApiResponse.MsgIdemResultData>> markSuccess(
            @RequestBody MsgIdemApiResponse.MarkSuccessRequest request
    ) {
        try {
            if (request == null || request.compositeKey() == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "compositeKey is required"));
            }

            MsgIdemConfig config = request.toConfig().config();
            MsgIdemResult result = msgIdemService.markSuccess(request.compositeKey(), config);
            return ResponseEntity.ok(MsgIdemApiResponse.success(
                    MsgIdemApiResponse.MsgIdemResultData.from(result)));
        } catch (MsgIdemException e) {
            return ResponseEntity.badRequest()
                    .body(MsgIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/mark-failure")
    public ResponseEntity<MsgIdemApiResponse<MsgIdemApiResponse.MsgIdemResultData>> markFailure(
            @RequestBody MsgIdemApiResponse.MarkFailureRequest request
    ) {
        try {
            if (request == null || request.compositeKey() == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "compositeKey is required"));
            }

            MsgIdemConfig config = request.toConfig().config();
            String errorMsg = request.errorMessage() != null ? request.errorMessage() : "Unknown error";
            MsgIdemResult result = msgIdemService.markFailure(request.compositeKey(), errorMsg, config);
            return ResponseEntity.ok(MsgIdemApiResponse.success(
                    MsgIdemApiResponse.MsgIdemResultData.from(result)));
        } catch (MsgIdemException e) {
            return ResponseEntity.badRequest()
                    .body(MsgIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/query")
    public ResponseEntity<MsgIdemApiResponse<MsgIdemApiResponse.MsgIdemResultData>> query(
            @RequestBody MsgIdemApiResponse.QueryRequest request
    ) {
        try {
            if (request == null || request.compositeKey() == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "compositeKey is required"));
            }

            MsgIdemConfig config = request.toConfig().config();
            MsgIdemResult result = msgIdemService.queryState(request.compositeKey(), config);
            return ResponseEntity.ok(MsgIdemApiResponse.success(
                    MsgIdemApiResponse.MsgIdemResultData.from(result)));
        } catch (MsgIdemException e) {
            return ResponseEntity.badRequest()
                    .body(MsgIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/assemble-dead-letter")
    public ResponseEntity<MsgIdemApiResponse<MsgIdemApiResponse.DeadLetterPayloadData>> assembleDeadLetter(
            @RequestBody Map<String, Object> request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            String businessKey = (String) request.get("businessKey");
            String deliveryId = (String) request.get("deliveryId");
            String reasonStr = (String) request.get("reason");
            String originalMessage = (String) request.get("originalMessage");

            if (businessKey == null || deliveryId == null) {
                return ResponseEntity.badRequest()
                        .body(MsgIdemApiResponse.error("NULL_INPUT", "businessKey and deliveryId are required"));
            }

            DeadLetterReason reason = DeadLetterReason.RETRY_BUDGET_EXHAUSTED;
            if (reasonStr != null) {
                try {
                    reason = DeadLetterReason.valueOf(reasonStr.toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }

            @SuppressWarnings("unchecked")
            Map<String, String> metadata = (Map<String, String>) request.get("metadata");
            if (metadata == null) {
                metadata = Map.of();
            }

            DeadLetterPayload payload = msgIdemService.assembleDeadLetterPayload(
                    businessKey, deliveryId, reason, originalMessage, metadata
            );

            MsgIdemApiResponse.DeadLetterPayloadData data = new MsgIdemApiResponse.DeadLetterPayloadData(
                    payload.compositeKey(),
                    payload.businessKey(),
                    payload.deliveryId(),
                    payload.reason().name(),
                    payload.originalMessage(),
                    payload.metadata(),
                    payload.retryCount(),
                    payload.firstSeenAt(),
                    payload.deadLetteredAt(),
                    payload.lastErrorMessage()
            );

            return ResponseEntity.ok(MsgIdemApiResponse.success(data));
        } catch (MsgIdemException e) {
            return ResponseEntity.badRequest()
                    .body(MsgIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
