package com.devtools.textdiff;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/textdiff")
public class TextDiffController {

    private final TextDiffService textDiffService;

    @Autowired
    public TextDiffController(TextDiffService textDiffService) {
        this.textDiffService = textDiffService;
    }

    @PostMapping("/compare")
    public ResponseEntity<?> compare(@RequestBody TextDiffApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TextDiffErrorResponse.create("NULL_INPUT", "Request cannot be null"));
            }
            if (request.leftText() == null) {
                return ResponseEntity.badRequest()
                        .body(TextDiffErrorResponse.create("NULL_INPUT", "leftText cannot be null"));
            }
            if (request.rightText() == null) {
                return ResponseEntity.badRequest()
                        .body(TextDiffErrorResponse.create("NULL_INPUT", "rightText cannot be null"));
            }

            DiffGranularity granularity = parseGranularity(request.granularity());
            boolean ignoreWhitespace = request.ignoreWhitespace() != null && request.ignoreWhitespace();
            boolean normalizeNewlines = request.normalizeNewlines() == null || request.normalizeNewlines();

            DiffOptions options = new DiffOptions(granularity, ignoreWhitespace, normalizeNewlines);
            DiffRequest serviceRequest = new DiffRequest(request.leftText(), request.rightText(), options);

            DiffResult result = textDiffService.diff(serviceRequest);

            TextDiffApiResult apiResult = new TextDiffApiResult(
                    result.hasDifferences(),
                    result.totalSegments(),
                    result.deleteCount(),
                    result.insertCount(),
                    result.segments()
            );

            return ResponseEntity.ok(TextDiffSuccessResponse.create(apiResult));
        } catch (TextDiffException e) {
            return ResponseEntity.badRequest()
                    .body(TextDiffErrorResponse.create(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(TextDiffErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    private DiffGranularity parseGranularity(String granularity) {
        if (granularity == null || granularity.isBlank()) {
            return DiffGranularity.LINE;
        }
        try {
            return DiffGranularity.valueOf(granularity.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Invalid granularity: " + granularity + ". Must be 'LINE' or 'WORD'"
            );
        }
    }
}
