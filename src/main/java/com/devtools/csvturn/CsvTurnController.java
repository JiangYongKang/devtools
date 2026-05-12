package com.devtools.csvturn;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/csvturn")
public class CsvTurnController {

    private final CsvTurnService csvTurnService;

    @Autowired
    public CsvTurnController(CsvTurnService csvTurnService) {
        this.csvTurnService = csvTurnService;
    }

    @PostMapping("/transform")
    public ResponseEntity<ApiResponse<CsvTurnResult>> transform(
            @RequestBody CsvTurnRequest request
    ) {
        try {
            CsvTurnResult result = csvTurnService.transform(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CsvTurnException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getOffendingRowIndex(),
                            e.getOffendingColumnIndex(),
                            e.getOffendingSnippet()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            "INVALID_PARAMETER",
                            e.getMessage(),
                            null,
                            null,
                            null
                    ));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            Long offendingRowIndex,
            Long offendingColumnIndex,
            String offendingSnippet
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                Long offendingRowIndex,
                Long offendingColumnIndex,
                String offendingSnippet
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, offendingRowIndex, offendingColumnIndex, offendingSnippet);
        }
    }
}
