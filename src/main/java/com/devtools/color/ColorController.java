package com.devtools.color;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/color")
public class ColorController {

    private final ColorService colorService;

    @Autowired
    public ColorController(ColorService colorService) {
        this.colorService = colorService;
    }

    @PostMapping("/parse")
    public ResponseEntity<ColorApiResponse<ColorParseResult>> parse(
            @RequestBody ColorParseApiRequest request
    ) {
        if (request == null || request.color() == null) {
            return ResponseEntity.badRequest()
                    .body(ColorApiResponse.error("NULL_INPUT", "color is required"));
        }

        ColorParseResult result = colorService.parse(request.color());
        return ResponseEntity.ok(ColorApiResponse.success(result));
    }

    @PostMapping("/convert")
    public ResponseEntity<ColorApiResponse<ColorConvertResult>> convert(
            @RequestBody ColorConvertApiRequest request
    ) {
        try {
            if (request == null || request.color() == null) {
                return ResponseEntity.badRequest()
                        .body(ColorApiResponse.error("NULL_INPUT", "color is required"));
            }
            if (request.targetNotation() == null || request.targetNotation().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ColorApiResponse.error("NULL_INPUT", "targetNotation is required"));
            }

            ColorConvertResult result = colorService.convert(request.toServiceRequest());
            return ResponseEntity.ok(ColorApiResponse.success(result));
        } catch (ColorException e) {
            return ResponseEntity.badRequest()
                    .body(ColorApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ColorApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<ColorApiResponse<ColorBatchResult>> batch(
            @RequestBody ColorBatchApiRequest request
    ) {
        try {
            if (request == null || request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ColorApiResponse.error("NULL_INPUT", "items list cannot be empty"));
            }

            ColorBatchResult result = colorService.batchConvert(request.toServiceRequest());
            return ResponseEntity.ok(ColorApiResponse.success(result));
        } catch (ColorException e) {
            return ResponseEntity.badRequest()
                    .body(ColorApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ColorApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
