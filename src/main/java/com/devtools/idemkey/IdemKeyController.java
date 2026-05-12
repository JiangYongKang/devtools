package com.devtools.idemkey;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/idemkey")
public class IdemKeyController {

    private final IdemKeyService idemKeyService;

    @Autowired
    public IdemKeyController(IdemKeyService idemKeyService) {
        this.idemKeyService = idemKeyService;
    }

    @PostMapping("/generate")
    public ResponseEntity<IdemKeyApiResponse<String>> generate(@RequestBody IdemKeyApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(IdemKeyApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.keyMaterials() == null || request.keyMaterials().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(IdemKeyApiResponse.error("NULL_INPUT", "keyMaterials is required"));
            }

            IdemKeyAlgorithm algo = null;
            if (request.algorithm() != null) {
                try {
                    algo = IdemKeyAlgorithm.valueOf(request.algorithm().toUpperCase());
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest()
                            .body(IdemKeyApiResponse.error("INVALID_ALGORITHM",
                                    "Unknown algorithm: " + request.algorithm()));
                }
            }

            String key = idemKeyService.generateKey(request.keyMaterials(), algo);
            return ResponseEntity.ok(IdemKeyApiResponse.success(key));
        } catch (IdemKeyException e) {
            return ResponseEntity.badRequest()
                    .body(IdemKeyApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/check")
    public ResponseEntity<IdemKeyApiResponse<IdemKeyApiResponse.IdemKeyResultData>> check(
            @RequestBody IdemKeyApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(IdemKeyApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            IdemKeyResult result;

            if (request.idemKey() != null && !request.idemKey().isBlank()) {
                result = idemKeyService.checkAndSetWithKey(
                        request.idemKey(),
                        request.windowSeconds() != null ? request.windowSeconds() : 0,
                        request.maxEntries()
                );
            } else if (request.keyMaterials() != null && !request.keyMaterials().isEmpty()) {
                result = idemKeyService.checkAndSet(request.toServiceRequest());
            } else {
                return ResponseEntity.badRequest()
                        .body(IdemKeyApiResponse.error("NULL_INPUT",
                                "Either idemKey or keyMaterials is required"));
            }

            return ResponseEntity.ok(IdemKeyApiResponse.success(
                    IdemKeyApiResponse.IdemKeyResultData.from(result)));
        } catch (IdemKeyException e) {
            return ResponseEntity.badRequest()
                    .body(IdemKeyApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
