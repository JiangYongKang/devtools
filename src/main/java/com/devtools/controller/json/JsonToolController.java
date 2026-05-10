package com.devtools.controller.json;

import com.devtools.service.json.JsonCompressRequest;
import com.devtools.service.json.JsonFormatRequest;
import com.devtools.service.json.JsonSearchRequest;
import com.devtools.service.json.JsonSearchResult;
import com.devtools.service.json.JsonToolException;
import com.devtools.service.json.JsonToolService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/json")
public class JsonToolController {

    private final JsonToolService jsonToolService;

    @Autowired
    public JsonToolController(JsonToolService jsonToolService) {
        this.jsonToolService = jsonToolService;
    }

    @PostMapping("/format")
    public ResponseEntity<?> format(@RequestBody JsonApiRequest request) {
        try {
            if (request == null || request.jsonString() == null || request.jsonString().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(JsonErrorResponse.create("NULL_INPUT", "jsonString is required", ""));
            }

            JsonFormatRequest.IndentType indentType = parseIndentType(request.indentType());
            int indentWidth = parseIndentWidth(request.indentWidth());
            boolean sortKeys = parseSortKeys(request.sortKeys());

            JsonFormatRequest serviceRequest = new JsonFormatRequest(
                    request.jsonString(),
                    indentType,
                    indentWidth,
                    sortKeys
            );

            String result = jsonToolService.format(serviceRequest);
            return ResponseEntity.ok(JsonSuccessResponse.create(result));
        } catch (JsonToolException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create(e.getErrorCode(), e.getMessage(), e.getNodePath()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    @PostMapping("/compress")
    public ResponseEntity<?> compress(@RequestBody JsonApiRequest request) {
        try {
            if (request == null || request.jsonString() == null || request.jsonString().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(JsonErrorResponse.create("NULL_INPUT", "jsonString is required", ""));
            }

            boolean sortKeys = parseSortKeys(request.sortKeys());

            JsonCompressRequest serviceRequest = new JsonCompressRequest(
                    request.jsonString(),
                    sortKeys
            );

            String result = jsonToolService.compress(serviceRequest);
            return ResponseEntity.ok(JsonSuccessResponse.create(result));
        } catch (JsonToolException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create(e.getErrorCode(), e.getMessage(), e.getNodePath()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    @PostMapping("/search")
    public ResponseEntity<?> search(@RequestBody JsonApiRequest request) {
        try {
            if (request == null || request.jsonString() == null || request.jsonString().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(JsonErrorResponse.create("NULL_INPUT", "jsonString is required", ""));
            }
            if (request.query() == null) {
                return ResponseEntity.badRequest()
                        .body(JsonErrorResponse.create("NULL_INPUT", "query is required", ""));
            }

            JsonSearchRequest.SearchTarget target = parseSearchTarget(request.searchTarget());
            JsonSearchRequest.MatchMode matchMode = parseMatchMode(request.matchMode());
            boolean caseSensitive = parseCaseSensitive(request.caseSensitive());

            JsonSearchRequest serviceRequest = new JsonSearchRequest(
                    request.jsonString(),
                    request.query(),
                    target,
                    matchMode,
                    caseSensitive
            );

            JsonSearchResult result = jsonToolService.search(serviceRequest);
            JsonSearchApiResult apiResult = new JsonSearchApiResult(
                    result.query(),
                    result.target().name(),
                    result.totalMatches(),
                    result.nodePaths()
            );
            return ResponseEntity.ok(JsonSuccessResponse.create(apiResult));
        } catch (JsonToolException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create(e.getErrorCode(), e.getMessage(), e.getNodePath()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(JsonErrorResponse.create("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    private JsonFormatRequest.IndentType parseIndentType(String indentType) {
        if (indentType == null || indentType.isBlank()) {
            return JsonFormatRequest.IndentType.SPACE;
        }
        try {
            return JsonFormatRequest.IndentType.valueOf(indentType.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid indentType: " + indentType + ". Must be 'SPACE' or 'TAB'");
        }
    }

    private int parseIndentWidth(Integer indentWidth) {
        if (indentWidth == null) {
            return 2;
        }
        if (indentWidth < 1 || indentWidth > 8) {
            throw new IllegalArgumentException("indentWidth must be between 1 and 8");
        }
        return indentWidth;
    }

    private boolean parseSortKeys(Boolean sortKeys) {
        return sortKeys != null && sortKeys;
    }

    private JsonSearchRequest.SearchTarget parseSearchTarget(String searchTarget) {
        if (searchTarget == null || searchTarget.isBlank()) {
            return JsonSearchRequest.SearchTarget.KEY;
        }
        try {
            return JsonSearchRequest.SearchTarget.valueOf(searchTarget.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid searchTarget: " + searchTarget + ". Must be 'KEY' or 'VALUE'");
        }
    }

    private JsonSearchRequest.MatchMode parseMatchMode(String matchMode) {
        if (matchMode == null || matchMode.isBlank()) {
            return JsonSearchRequest.MatchMode.SUBSTRING;
        }
        try {
            return JsonSearchRequest.MatchMode.valueOf(matchMode.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid matchMode: " + matchMode + ". Must be 'SUBSTRING' or 'EXACT'");
        }
    }

    private boolean parseCaseSensitive(Boolean caseSensitive) {
        return caseSensitive == null || caseSensitive;
    }
}
