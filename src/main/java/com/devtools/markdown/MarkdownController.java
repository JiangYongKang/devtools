package com.devtools.markdown;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/markdown")
public class MarkdownController {

    private final MarkdownService markdownService;

    @Autowired
    public MarkdownController(MarkdownService markdownService) {
        this.markdownService = markdownService;
    }

    @PostMapping("/preview")
    public ResponseEntity<?> preview(@RequestBody MarkdownApiRequest request) {
        try {
            MarkdownPreviewRequest serviceRequest = new MarkdownPreviewRequest(
                    request.markdownSource(),
                    null
            );

            MarkdownPreviewResult result = markdownService.preview(serviceRequest);

            MarkdownApiResult apiResult = new MarkdownApiResult(
                    result.sourceSummary(),
                    result.previewHtml(),
                    result.securityPolicyVersion(),
                    result.sanitizationNotes(),
                    result.sourceLength(),
                    result.renderedLength()
            );

            return ResponseEntity.ok(MarkdownSuccessResponse.of(apiResult));
        } catch (MarkdownException e) {
            return ResponseEntity.badRequest()
                    .body(MarkdownErrorResponse.of(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MarkdownErrorResponse.of("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/security/policy")
    public ResponseEntity<SecurityPolicyInfo> getSecurityPolicy() {
        return ResponseEntity.ok(new SecurityPolicyInfo(
                MarkdownService.SECURITY_POLICY_VERSION,
                MarkdownService.MAX_SOURCE_LENGTH,
                MarkdownService.ALLOWED_PROTOCOLS
        ));
    }

    public record SecurityPolicyInfo(
            String policyVersion,
            int maxSourceLength,
            java.util.Set<String> allowedProtocols
    ) {
    }
}
