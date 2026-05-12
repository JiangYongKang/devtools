package com.devtools.featflag;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/featflag")
public class FeatFlagController {

    private final FeatFlagService featFlagService;

    @Autowired
    public FeatFlagController(FeatFlagService featFlagService) {
        this.featFlagService = featFlagService;
    }

    @PostMapping("/evaluate")
    public ResponseEntity<FeatFlagApiResponse<EvalResult>> evaluate(
            @RequestBody EvalApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(FeatFlagApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(FeatFlagApiResponse.error("NULL_INPUT", "items list cannot be empty"));
            }
            if (request.localVersion() == null) {
                return ResponseEntity.badRequest()
                        .body(FeatFlagApiResponse.error("NULL_INPUT", "localVersion is required"));
            }

            List<EvalItem> serviceItems = request.toServiceItems();
            boolean allowRemoteMerge = Boolean.TRUE.equals(request.allowRemoteMerge());

            EvalResult result = featFlagService.evaluate(serviceItems, allowRemoteMerge);
            return ResponseEntity.ok(FeatFlagApiResponse.success(result));
        } catch (FeatFlagException e) {
            return ResponseEntity.badRequest()
                    .body(FeatFlagApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(FeatFlagApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
