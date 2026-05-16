package com.devtools.logringbuffer.api;

import com.devtools.logringbuffer.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * HTTP 控制器，暴露环形缓冲服务。
 * 内存屏障：委托给底层服务的 CAS 语义。
 * 伪共享：控制器无额外共享状态。
 * 竞争上界：与底层服务相同。
 */
@RestController
@RequestMapping("/api/logringbuffer")
public class LogRingBufferController {

    private final LogRingBufferFacade facade;

    @Autowired
    public LogRingBufferController(LogRingBufferFacade facade) {
        this.facade = facade;
    }

    @PostMapping("/write")
    public ResponseEntity<LogRingBufferApiResponse<LogRingBufferApiResponse.WriteResultView>> write(
            @RequestBody LogRingBufferApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(LogRingBufferApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            String mode = request.writeMode();
            WriteMode writeMode;
            if (mode == null || mode.isBlank()) {
                writeMode = WriteMode.NON_BLOCKING;
            } else {
                try {
                    writeMode = WriteMode.valueOf(mode.toUpperCase());
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest()
                            .body(LogRingBufferApiResponse.error("INVALID_PARAMETER", "Invalid writeMode: " + mode));
                }
            }

            if (request.entries() != null && !request.entries().isEmpty()) {
                return handleBatchWrite(request, writeMode);
            }

            return handleSingleWrite(request, writeMode);

        } catch (LogRingBufferException e) {
            if (e.getMaxAllowed() != null) {
                return ResponseEntity.badRequest()
                        .body(LogRingBufferApiResponse.errorWithLimit(
                                e.getErrorCode(),
                                e.getMessage(),
                                e.getMaxAllowed()
                        ));
            }
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/snapshot")
    public ResponseEntity<LogRingBufferApiResponse<LogRingBufferApiResponse.SnapshotView>> snapshot(
            @RequestParam(name = "consistency", defaultValue = "WEAK") String consistency
    ) {
        try {
            ConsistencyLevel level;
            try {
                level = ConsistencyLevel.valueOf(consistency.toUpperCase());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest()
                        .body(LogRingBufferApiResponse.error(
                                "INVALID_PARAMETER",
                                "Invalid consistency level: " + consistency
                        ));
            }

            SnapshotResult result = facade.takeSnapshot(level);
            LogRingBufferApiResponse.SnapshotView view = toSnapshotView(result);
            return ResponseEntity.ok(LogRingBufferApiResponse.success(view));

        } catch (LogRingBufferException e) {
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/metrics")
    public ResponseEntity<LogRingBufferApiResponse<LogRingBufferApiResponse.MetricsView>> metrics() {
        BufferMetrics metrics = facade.getMetrics();
        LogRingBufferApiResponse.MetricsView view = new LogRingBufferApiResponse.MetricsView(
                metrics.capacity(),
                metrics.currentSize(),
                metrics.totalWritten(),
                metrics.totalAccepted(),
                metrics.totalDropped(),
                metrics.totalMerged(),
                metrics.totalOverwritten(),
                metrics.fingerprintBuckets(),
                metrics.timeBuckets(),
                metrics.lastGenerationTimestampMs(),
                metrics.clockRewindCount()
        );
        return ResponseEntity.ok(LogRingBufferApiResponse.success(view));
    }

    private ResponseEntity<LogRingBufferApiResponse<LogRingBufferApiResponse.WriteResultView>> handleSingleWrite(
            LogRingBufferApiRequest request,
            WriteMode writeMode
    ) {
        if (request.level() == null || request.level().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error("NULL_INPUT", "level is required"));
        }
        if (request.message() == null || request.message().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error("NULL_INPUT", "message is required"));
        }

        LogLevel level;
        try {
            level = LogLevel.valueOf(request.level().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(LogRingBufferApiResponse.error("INVALID_PARAMETER", "Invalid level: " + request.level()));
        }

        LogEntry entry = LogEntry.of(level, request.message(), request.fingerprint());

        WriteResult result;
        if (writeMode == WriteMode.NON_BLOCKING) {
            result = facade.writeNonBlocking(entry);
        } else {
            Long timeoutMs = request.timeoutMs();
            if (timeoutMs == null || timeoutMs <= 0) {
                timeoutMs = facade.getDefaultConfig().blockingWriteTimeoutMs();
            }
            result = facade.writeBlockingWithTimeout(entry, timeoutMs);
        }

        return ResponseEntity.ok(LogRingBufferApiResponse.success(toWriteResultView(result)));
    }

    private ResponseEntity<LogRingBufferApiResponse<LogRingBufferApiResponse.WriteResultView>> handleBatchWrite(
            LogRingBufferApiRequest request,
            WriteMode writeMode
    ) {
        long totalAccepted = 0;
        long totalDropped = 0;
        long totalMerged = 0;
        long totalOverwritten = 0;
        boolean anyTimedOut = false;

        for (LogRingBufferApiRequest.LogEntryItem item : request.entries()) {
            LogLevel level = LogLevel.valueOf(item.level().toUpperCase());
            LogEntry entry = LogEntry.of(level, item.message(), item.fingerprint());
            WriteResult result;

            if (writeMode == WriteMode.NON_BLOCKING) {
                result = facade.writeNonBlocking(entry);
            } else {
                Long timeoutMs = request.timeoutMs();
                if (timeoutMs == null || timeoutMs <= 0) {
                    timeoutMs = facade.getDefaultConfig().blockingWriteTimeoutMs();
                }
                result = facade.writeBlockingWithTimeout(entry, timeoutMs);
            }

            totalAccepted += result.acceptedCount();
            totalDropped += result.droppedCount();
            totalMerged += result.mergedCount();
            totalOverwritten += result.overwrittenCount();
            if (result.timedOut()) {
                anyTimedOut = true;
            }
        }

        LogRingBufferApiResponse.WriteResultView aggregated = new LogRingBufferApiResponse.WriteResultView(
                totalAccepted > 0,
                totalDropped > 0,
                totalMerged > 0,
                anyTimedOut,
                totalAccepted,
                totalDropped,
                totalMerged,
                totalOverwritten
        );
        return ResponseEntity.ok(LogRingBufferApiResponse.success(aggregated));
    }

    private LogRingBufferApiResponse.WriteResultView toWriteResultView(WriteResult result) {
        return new LogRingBufferApiResponse.WriteResultView(
                result.accepted(),
                result.dropped(),
                result.merged(),
                result.timedOut(),
                result.acceptedCount(),
                result.droppedCount(),
                result.mergedCount(),
                result.overwrittenCount()
        );
    }

    private LogRingBufferApiResponse.SnapshotView toSnapshotView(SnapshotResult result) {
        List<LogRingBufferApiResponse.LogEntryView> entryViews = new ArrayList<>();
        for (LogEntry entry : result.entries()) {
            entryViews.add(new LogRingBufferApiResponse.LogEntryView(
                    entry.level().name(),
                    entry.message(),
                    entry.fingerprint(),
                    entry.timestamp().toString(),
                    entry.mergeCount()
            ));
        }
        return new LogRingBufferApiResponse.SnapshotView(
                entryViews,
                result.consistencyLevel().name(),
                result.truncated(),
                result.truncatedCount(),
                result.snapshotId(),
                result.generationTimestampMs()
        );
    }
}
