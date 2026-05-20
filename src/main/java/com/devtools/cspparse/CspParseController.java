package com.devtools.cspparse;

import com.devtools.cspparse.dto.CspAnalyzeRequest;
import com.devtools.cspparse.dto.CspBatchAnalyzeRequest;
import com.devtools.cspparse.dto.CspBatchAnalyzeResponse;
import com.devtools.cspparse.dto.CspErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/csp")
public class CspParseController {

    private final CspParseService parseService;

    public CspParseController(CspParseService parseService) {
        this.parseService = parseService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<CspAnalysisResult> analyze(@RequestBody CspAnalyzeRequest request) {
        CspAnalysisResult result = parseService.analyze(request.getPolicy(), request.getPolicyType());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/batch/analyze")
    public ResponseEntity<CspBatchAnalyzeResponse> batchAnalyze(@RequestBody CspBatchAnalyzeRequest request) {
        if (request.getPolicies() == null || request.getPolicies().isEmpty()) {
            throw new IllegalArgumentException("No policies provided");
        }
        if (request.getPolicies().size() > CspParseService.MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Batch size exceeds maximum of " + CspParseService.MAX_BATCH_SIZE);
        }

        CspBatchAnalyzeResponse response = new CspBatchAnalyzeResponse();

        for (int i = 0; i < request.getPolicies().size(); i++) {
            CspAnalyzeRequest policyRequest = request.getPolicies().get(i);
            try {
                CspAnalysisResult result = parseService.analyze(policyRequest.getPolicy(), policyRequest.getPolicyType());
                response.addResult(new CspBatchAnalyzeResponse.BatchResultItem(i, result));
            } catch (Exception e) {
                response.addResult(new CspBatchAnalyzeResponse.BatchResultItem(i, e.getMessage()));
                if (request.isFailFast()) {
                    break;
                }
            }
        }

        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<CspErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        CspErrorResponse error = new CspErrorResponse(
                "INVALID_INPUT",
                "Invalid input provided",
                ex.getMessage()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<CspErrorResponse> handleGeneric(Exception ex) {
        CspErrorResponse error = new CspErrorResponse(
                "INTERNAL_ERROR",
                "An unexpected error occurred",
                ex.getMessage()
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }
}
