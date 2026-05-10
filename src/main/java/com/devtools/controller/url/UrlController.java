package com.devtools.controller.url;

import com.devtools.service.timestamp.BatchResult;
import com.devtools.service.url.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/url")
public class UrlController {

    private final UrlEncodeDecodeService service;

    @Autowired
    public UrlController(UrlEncodeDecodeService service) {
        this.service = service;
    }

    @PostMapping("/encode")
    public ResponseEntity<UrlApiResponse<UrlEncodeDecodeResult>> encode(
            @RequestBody UrlApiRequest request
    ) {
        try {
            if (request == null || request.text() == null) {
                return ResponseEntity.badRequest()
                        .body(UrlApiResponse.error("NULL_INPUT", "text is required"));
            }

            UrlEncodeStyle style = parseStyle(request.style());

            UrlEncodeDecodeRequest serviceRequest = new UrlEncodeDecodeRequest(
                    request.text(),
                    "ENCODE",
                    request.charset(),
                    style
            );

            UrlEncodeDecodeResult result = service.encode(serviceRequest);
            return ResponseEntity.ok(UrlApiResponse.success(result));
        } catch (UrlEncodeDecodeException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/decode")
    public ResponseEntity<UrlApiResponse<UrlEncodeDecodeResult>> decode(
            @RequestBody UrlApiRequest request
    ) {
        try {
            if (request == null || request.text() == null) {
                return ResponseEntity.badRequest()
                        .body(UrlApiResponse.error("NULL_INPUT", "text is required"));
            }

            UrlEncodeStyle style = parseStyle(request.style());

            UrlEncodeDecodeRequest serviceRequest = new UrlEncodeDecodeRequest(
                    request.text(),
                    "DECODE",
                    request.charset(),
                    style
            );

            UrlEncodeDecodeResult result = service.decode(serviceRequest);
            return ResponseEntity.ok(UrlApiResponse.success(result));
        } catch (UrlEncodeDecodeException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<UrlApiResponse<BatchResult<UrlEncodeDecodeResult>>> batch(
            @RequestBody List<UrlApiRequest> requests
    ) {
        try {
            if (requests == null || requests.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(UrlApiResponse.error("NULL_INPUT", "requests list cannot be empty"));
            }

            List<UrlEncodeDecodeRequest> serviceRequests = requests.stream()
                    .map(req -> {
                        UrlEncodeStyle style = parseStyle(req.style());
                        if (req.text() == null) {
                            throw new IllegalArgumentException("text is required");
                        }
                        String action = normalizeAction(req.action());
                        return new UrlEncodeDecodeRequest(
                                req.text(),
                                action,
                                req.charset(),
                                style
                        );
                    })
                    .toList();

            boolean failFast = requests.stream()
                    .map(UrlApiRequest::failFast)
                    .filter(java.util.Objects::nonNull)
                    .findFirst()
                    .orElse(false);

            BatchUrlEncodeDecodeRequest batchRequest = new BatchUrlEncodeDecodeRequest(
                    serviceRequests,
                    failFast
            );

            BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(batchRequest);
            return ResponseEntity.ok(UrlApiResponse.success(result));
        } catch (UrlEncodeDecodeException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UrlApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    private UrlEncodeStyle parseStyle(String style) {
        if (style == null || style.isBlank()) {
            return UrlEncodeStyle.URI_COMPONENT;
        }
        return UrlEncodeStyle.fromName(style);
    }

    private String normalizeAction(String action) {
        if (action == null || action.isBlank()) {
            return null;
        }
        return action.trim().toUpperCase();
    }
}
