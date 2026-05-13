package com.devtools.streamexport;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/streamexport")
public class StreamExportController {

    private final StreamExportService streamExportService;

    @Autowired
    public StreamExportController(StreamExportService streamExportService) {
        this.streamExportService = streamExportService;
    }

    @PostMapping("/export")
    public ResponseEntity<ApiResponse<Object>> export(@RequestBody ApiExportRequest request) {
        if (request == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("NULL_INPUT", "Request body cannot be null"));
        }

        if (request.rows() == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("NULL_INPUT", "rows cannot be null"));
        }

        StreamExportRequest serviceRequest = new StreamExportRequest(
                request.charset(),
                request.lineSeparator(),
                request.delimiter(),
                request.quoteChar(),
                request.includeHeader(),
                request.flushIntervalRows(),
                request.writeTimeoutMs(),
                request.maxColumns(),
                request.maxRowWidthBytes(),
                request.columns()
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        try {
            Supplier<Iterator<List<String>>> rowsSupplier = () -> request.rows().iterator();

            StreamExportResult result = streamExportService.export(
                    serviceRequest,
                    rowsSupplier,
                    baos,
                    cancelled
            );

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(org.springframework.http.MediaType.TEXT_PLAIN);
            headers.set(HttpHeaders.CONTENT_ENCODING, "identity");

            String charset = request.charset() != null ? request.charset() : "UTF-8";
            headers.set(HttpHeaders.CONTENT_TYPE, "text/csv; charset=" + charset.toLowerCase());

            byte[] content = baos.toByteArray();

            ApiExportResponse apiResponse = new ApiExportResponse(
                    result.status(),
                    result.totalRows(),
                    result.writtenRows(),
                    result.writtenBytes(),
                    result.hadReplacement(),
                    new String(content, StandardCharsets.ISO_8859_1),
                    null,
                    null
            );

            return ResponseEntity.ok(ApiResponse.success(apiResponse));

        } catch (StreamExportException e) {
            String partialContent;
            try {
                partialContent = new String(baos.toByteArray(), StandardCharsets.ISO_8859_1);
            } catch (Exception ignored) {
                partialContent = "";
            }

            ApiExportResponse apiResponse = new ApiExportResponse(
                    "FAILED",
                    null,
                    null,
                    (long) baos.size(),
                    null,
                    partialContent,
                    e.getErrorCode(),
                    e.getMessage()
            );

            if (StreamExportService.getErrorCodeCancelled().equals(e.getErrorCode())) {
                return ResponseEntity.status(HttpStatus.GONE)
                        .body(ApiResponse.success(apiResponse));
            }

            if (StreamExportService.getErrorCodeWriteTimeout().equals(e.getErrorCode())) {
                return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                        .body(ApiResponse.success(apiResponse));
            }

            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.success(apiResponse));
        }
    }

    public record ApiExportRequest(
            String charset,
            String lineSeparator,
            String delimiter,
            String quoteChar,
            Boolean includeHeader,
            Long flushIntervalRows,
            Long writeTimeoutMs,
            Integer maxColumns,
            Integer maxRowWidthBytes,
            List<String> columns,
            List<List<String>> rows
    ) {
    }

    public record ApiExportResponse(
            String status,
            Long totalRows,
            Long writtenRows,
            Long writtenBytes,
            Boolean hadReplacement,
            String content,
            String errorCode,
            String errorMessage
    ) {
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            Long rowIndex,
            Long columnIndex,
            String fieldName
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                Long rowIndex,
                Long columnIndex,
                String fieldName
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, rowIndex, columnIndex, fieldName);
        }
    }
}
