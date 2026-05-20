package com.devtools.openapifmt;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/openapifmt")
public class OpenApiFormatController {

    private final OpenApiFormatService service;

    public OpenApiFormatController(OpenApiFormatService service) {
        this.service = service;
    }

    @PostMapping("/validate")
    public ResponseEntity<ValidationResponse> validate(@RequestBody ValidationRequest request) {
        ValidationResponse response = service.validateAndFormat(request);
        if (!response.success() && !response.syntaxErrors().isEmpty()) {
            return ResponseEntity.badRequest().body(response);
        }
        return ResponseEntity.ok(response);
    }

    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> getConfig() {
        return ResponseEntity.ok(Map.of(
                "maxPathDepth", service.getMaxPathDepth(),
                "maxSchemaNodes", service.getMaxSchemaNodes(),
                "maxPaths", service.getMaxPaths(),
                "maxBatchFiles", service.getMaxBatchFiles(),
                "maxRefDepth", service.getMaxRefDepth(),
                "supportedVersion", OpenApiFormatService.SUPPORTED_VERSION,
                "toolVersion", OpenApiFormatService.TOOL_VERSION
        ));
    }

    @ExceptionHandler(OpenApiFormatException.class)
    public ResponseEntity<ValidationResponse> handleFormatException(OpenApiFormatException ex) {
        Diagnostic error = Diagnostic.error(
                ex.getErrorCode().name().toLowerCase(),
                ex.getMessage(),
                ex.getDetail(),
                "$"
        );
        HttpStatus status = switch (ex.getErrorCode()) {
            case BATCH_LIMIT_EXCEEDED, NODE_LIMIT_EXCEEDED, PATH_DEPTH_EXCEEDED, REF_DEPTH_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case CYCLIC_REF, UNRESOLVED_REF -> HttpStatus.UNPROCESSABLE_ENTITY;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(ValidationResponse.failure(List.of(error), OpenApiFormatService.TOOL_VERSION));
    }
}
