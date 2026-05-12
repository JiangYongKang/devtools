package com.devtools.unitconv;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/unitconv")
public class UnitConvController {

    private final UnitConverterService unitConverterService;

    @Autowired
    public UnitConvController(UnitConverterService unitConverterService) {
        this.unitConverterService = unitConverterService;
    }

    @PostMapping("/convert")
    public ResponseEntity<UnitConvApiResponse<UnitConvertResult>> convert(
            @RequestBody UnitConvApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(UnitConvApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.value() == null || request.value().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(UnitConvApiResponse.error("NULL_INPUT", "value is required"));
            }
            if (request.sourceUnit() == null || request.sourceUnit().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(UnitConvApiResponse.error("NULL_INPUT", "sourceUnit is required"));
            }
            if (request.targetUnit() == null || request.targetUnit().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(UnitConvApiResponse.error("NULL_INPUT", "targetUnit is required"));
            }

            UnitConvertResult result = unitConverterService.convert(request.toServiceRequest());
            return ResponseEntity.ok(UnitConvApiResponse.success(result));
        } catch (UnitConvException e) {
            return ResponseEntity.badRequest()
                    .body(UnitConvApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnitConvApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
