package com.devtools.grayrouter.api;

import com.devtools.grayrouter.BatchRouteResult;
import com.devtools.grayrouter.GrayRouterException;
import com.devtools.grayrouter.GrayRouterService;
import com.devtools.grayrouter.RouteRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/grayrouter")
public class GrayRouterController {

    private final GrayRouterService grayRouterService;

    @Autowired
    public GrayRouterController(GrayRouterService grayRouterService) {
        this.grayRouterService = grayRouterService;
    }

    @PostMapping("/route")
    public ResponseEntity<GrayRouterApiResponse<BatchRouteResult>> route(
            @RequestBody RouteApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(GrayRouterApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(GrayRouterApiResponse.error("NULL_INPUT", "items list cannot be empty"));
            }
            if (request.version() == null) {
                return ResponseEntity.badRequest()
                        .body(GrayRouterApiResponse.error("NULL_INPUT", "version is required"));
            }

            List<RouteRequest> serviceItems = request.toServiceItems();
            BatchRouteResult result = grayRouterService.batchRoute(serviceItems);
            return ResponseEntity.ok(GrayRouterApiResponse.success(result));
        } catch (GrayRouterException e) {
            return ResponseEntity.badRequest()
                    .body(GrayRouterApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(GrayRouterApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
