package com.devtools.yamljson;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/yamljson")
public class YamlJsonController {

    private final YamlJsonService yamlJsonService;

    @Autowired
    public YamlJsonController(YamlJsonService yamlJsonService) {
        this.yamlJsonService = yamlJsonService;
    }

    @PostMapping("/json/toYaml")
    public ResponseEntity<?> convertJsonToYaml(@RequestBody ConvertApiRequest request) {
        try {
            if (request == null || request.input() == null || request.input().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ConvertApiErrorResponse.create("NULL_INPUT", "input is required", "$"));
            }

            IndentStyle indentStyle = parseIndentStyle(request.indentStyle());
            int indentWidth = parseIndentWidth(request.indentWidth());
            QuoteStyle quoteStyle = parseQuoteStyle(request.quoteStyle());
            InlineStyle inlineStyle = parseInlineStyle(request.inlineStyle());
            KeyOrder keyOrder = parseKeyOrder(request.keyOrder());
            int maxNestingDepth = parseMaxNestingDepth(request.maxNestingDepth());

            JsonToYamlRequest serviceRequest = new JsonToYamlRequest(
                    request.input(),
                    indentStyle,
                    indentWidth,
                    quoteStyle,
                    inlineStyle,
                    keyOrder,
                    maxNestingDepth
            );

            ConvertResult result = yamlJsonService.convertJsonToYaml(serviceRequest);
            return ResponseEntity.ok(ConvertApiSuccessResponse.create(
                    result.output(),
                    result.processedBytes(),
                    result.nestingDepth()
            ));
        } catch (YamlJsonException e) {
            return ResponseEntity.badRequest()
                    .body(ConvertApiErrorResponse.create(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getLine(),
                            e.getColumn(),
                            e.getJsonPath()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ConvertApiErrorResponse.create("INVALID_PARAMETER", e.getMessage(), "$"));
        }
    }

    @PostMapping("/yaml/toJson")
    public ResponseEntity<?> convertYamlToJson(@RequestBody ConvertApiRequest request) {
        try {
            if (request == null || request.input() == null || request.input().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ConvertApiErrorResponse.create("NULL_INPUT", "input is required", "$"));
            }

            IndentStyle indentStyle = parseIndentStyle(request.indentStyle());
            int indentWidth = parseIndentWidth(request.indentWidth());
            KeyOrder keyOrder = parseKeyOrder(request.keyOrder());
            int maxNestingDepth = parseMaxNestingDepth(request.maxNestingDepth());

            YamlToJsonRequest serviceRequest = new YamlToJsonRequest(
                    request.input(),
                    indentStyle,
                    indentWidth,
                    keyOrder,
                    maxNestingDepth
            );

            ConvertResult result = yamlJsonService.convertYamlToJson(serviceRequest);
            return ResponseEntity.ok(ConvertApiSuccessResponse.create(
                    result.output(),
                    result.processedBytes(),
                    result.nestingDepth()
            ));
        } catch (YamlJsonException e) {
            return ResponseEntity.badRequest()
                    .body(ConvertApiErrorResponse.create(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getLine(),
                            e.getColumn(),
                            e.getJsonPath()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ConvertApiErrorResponse.create("INVALID_PARAMETER", e.getMessage(), "$"));
        }
    }

    private IndentStyle parseIndentStyle(String indentStyle) {
        if (indentStyle == null || indentStyle.isBlank()) {
            return IndentStyle.SPACE;
        }
        try {
            return IndentStyle.valueOf(indentStyle.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid indentStyle: " + indentStyle + ". Must be 'SPACE' or 'TAB'");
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

    private QuoteStyle parseQuoteStyle(String quoteStyle) {
        if (quoteStyle == null || quoteStyle.isBlank()) {
            return QuoteStyle.AUTO;
        }
        try {
            return QuoteStyle.valueOf(quoteStyle.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid quoteStyle: " + quoteStyle + ". Must be 'AUTO', 'SINGLE', or 'DOUBLE'");
        }
    }

    private InlineStyle parseInlineStyle(String inlineStyle) {
        if (inlineStyle == null || inlineStyle.isBlank()) {
            return InlineStyle.EXPANDED;
        }
        try {
            return InlineStyle.valueOf(inlineStyle.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid inlineStyle: " + inlineStyle + ". Must be 'EXPANDED' or 'COMPACT'");
        }
    }

    private KeyOrder parseKeyOrder(String keyOrder) {
        if (keyOrder == null || keyOrder.isBlank()) {
            return KeyOrder.RETAIN;
        }
        try {
            return KeyOrder.valueOf(keyOrder.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid keyOrder: " + keyOrder + ". Must be 'RETAIN' or 'SORT'");
        }
    }

    private int parseMaxNestingDepth(Integer maxNestingDepth) {
        if (maxNestingDepth == null) {
            return 100;
        }
        if (maxNestingDepth < 1 || maxNestingDepth > 1000) {
            throw new IllegalArgumentException("maxNestingDepth must be between 1 and 1000");
        }
        return maxNestingDepth;
    }
}
