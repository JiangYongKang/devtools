package com.devtools.asyncapi;

import com.devtools.asyncapi.dto.AsyncApiAnalyzeRequest;
import com.devtools.asyncapi.dto.AsyncApiBatchAnalyzeRequest;
import com.devtools.asyncapi.dto.AsyncApiBatchAnalyzeResponse;
import com.devtools.asyncapi.dto.AsyncApiErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/asyncapi")
public class AsyncApiController {

    private final AsyncApiParserService parserService;

    public AsyncApiController(AsyncApiParserService parserService) {
        this.parserService = parserService;
    }

    @PostMapping("/analyze")
    public ResponseEntity<AsyncApiAnalysisResult> analyze(@RequestBody AsyncApiAnalyzeRequest request) {
        AsyncApiAnalysisResult result = parserService.analyze(request.getContent(), request.getFormat());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/batch/analyze")
    public ResponseEntity<AsyncApiBatchAnalyzeResponse> batchAnalyze(@RequestBody AsyncApiBatchAnalyzeRequest request) {
        if (request.getDocuments() == null || request.getDocuments().isEmpty()) {
            throw new IllegalArgumentException("No documents provided");
        }
        if (request.getDocuments().size() > AsyncApiParserService.MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Batch size exceeds maximum of " + AsyncApiParserService.MAX_BATCH_SIZE);
        }

        List<AsyncApiBatchAnalyzeResponse.BatchResultItem> results = new ArrayList<>();

        for (int i = 0; i < request.getDocuments().size(); i++) {
            AsyncApiAnalyzeRequest docRequest = request.getDocuments().get(i);
            try {
                AsyncApiAnalysisResult result = parserService.analyze(docRequest.getContent(), docRequest.getFormat());
                results.add(new AsyncApiBatchAnalyzeResponse.BatchResultItem(i, result));
            } catch (Exception e) {
                results.add(new AsyncApiBatchAnalyzeResponse.BatchResultItem(i, e.getMessage()));
                if (request.isFailFast()) {
                    break;
                }
            }
        }

        return ResponseEntity.ok(new AsyncApiBatchAnalyzeResponse(results));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<AsyncApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        AsyncApiErrorResponse error = new AsyncApiErrorResponse(
                "INVALID_INPUT",
                "Invalid input provided",
                ex.getMessage()
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<AsyncApiErrorResponse> handleGeneric(Exception ex) {
        AsyncApiErrorResponse error = new AsyncApiErrorResponse(
                "INTERNAL_ERROR",
                "An unexpected error occurred",
                ex.getMessage()
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }
}
