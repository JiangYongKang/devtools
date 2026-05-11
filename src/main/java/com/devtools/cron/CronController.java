package com.devtools.cron;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cron")
public class CronController {

    private final CronExpressionService cronService;

    @Autowired
    public CronController(CronExpressionService cronService) {
        this.cronService = cronService;
    }

    @PostMapping("/explain")
    public ResponseEntity<CronApiResponse<CronExplainResult>> explain(
            @RequestBody CronExplainRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CronApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.expression() == null || request.expression().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CronApiResponse.error("NULL_INPUT", "expression is required"));
            }

            CronExplainResult result = cronService.explain(request);
            return ResponseEntity.ok(CronApiResponse.success(result));
        } catch (CronException e) {
            return ResponseEntity.badRequest()
                    .body(CronApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CronApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
