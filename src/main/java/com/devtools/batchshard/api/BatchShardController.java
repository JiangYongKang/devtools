package com.devtools.batchshard.api;

import com.devtools.batchshard.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/batchshard")
public class BatchShardController {

    private final BatchShardService batchShardService;

    @Autowired
    public BatchShardController(BatchShardService batchShardService) {
        this.batchShardService = batchShardService;
    }

    @PostMapping("/execute")
    public ResponseEntity<BatchShardApiResponse<JobProgress>> execute(
            @RequestBody BatchShardApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(BatchShardApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.items() == null) {
                return ResponseEntity.badRequest()
                        .body(BatchShardApiResponse.error("NULL_INPUT", "items cannot be null"));
            }
            if (request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(BatchShardApiResponse.error("NULL_INPUT", "items cannot be empty"));
            }

            Integer parallelism = request.parallelism();
            Integer shardCount = request.shardCount();

            if (parallelism == null) {
                parallelism = 4;
            }
            if (shardCount == null) {
                shardCount = 4;
            }

            List<BatchShardElement<Object>> elements = new ArrayList<>(request.items().size());
            for (BatchShardApiRequest.BatchShardApiItem item : request.items()) {
                if (item == null) {
                    return ResponseEntity.badRequest()
                            .body(BatchShardApiResponse.error("NULL_INPUT", "Item cannot be null"));
                }
                if (item.shardKey() == null) {
                    return ResponseEntity.badRequest()
                            .body(BatchShardApiResponse.error("NULL_INPUT", "shardKey cannot be null"));
                }
                elements.add(BatchShardElement.of(item.shardKey(), item.payload()));
            }

            ShardWorker<Object> worker = (items, callback) -> {
                int processed = 0;
                for (BatchShardElement<Object> element : items) {
                    processed++;
                    callback.onProgress(processed);
                }
            };

            JobProgress result = batchShardService.submitAndWait(elements, parallelism, shardCount, worker);
            return ResponseEntity.ok(BatchShardApiResponse.success(result));

        } catch (BatchShardException e) {
            if (e.getMaxAllowed() != null) {
                return ResponseEntity.badRequest()
                        .body(BatchShardApiResponse.errorWithLimit(e.getErrorCode(), e.getMessage(), e.getMaxAllowed()));
            }
            return ResponseEntity.badRequest()
                    .body(BatchShardApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(BatchShardApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/progress/{jobId}")
    public ResponseEntity<BatchShardApiResponse<JobProgress>> getProgress(@PathVariable String jobId) {
        try {
            if (jobId == null || jobId.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(BatchShardApiResponse.error("NULL_INPUT", "jobId is required"));
            }
            JobProgress progress = batchShardService.getJobProgress(jobId);
            return ResponseEntity.ok(BatchShardApiResponse.success(progress));
        } catch (BatchShardException e) {
            return ResponseEntity.badRequest()
                    .body(BatchShardApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
