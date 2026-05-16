package com.devtools.mailtemplate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/mailtemplate")
public class MailTemplateController {

    private final MailTemplateRenderer renderer;

    @Autowired
    public MailTemplateController(MailTemplateRenderer renderer) {
        this.renderer = renderer;
    }

    @PostMapping("/render")
    public ResponseEntity<MailTemplateApiResponse<MailTemplateResult>> render(
            @RequestBody MailTemplateApiRequest request
    ) {
        try {
            if (request == null || request.templateId() == null || request.templateId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(MailTemplateApiResponse.error("NULL_INPUT", "templateId is required"));
            }
            if ((request.templateHtml() == null || request.templateHtml().isBlank()) &&
                (request.templateText() == null || request.templateText().isBlank())) {
                return ResponseEntity.badRequest()
                        .body(MailTemplateApiResponse.error("EMPTY_TEMPLATE",
                                "At least one of templateHtml or templateText is required"));
            }

            MailTemplateResult result = renderer.render(request.toServiceRequest());
            return ResponseEntity.ok(MailTemplateApiResponse.success(result));
        } catch (MailTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(buildErrorResponse(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MailTemplateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/preview")
    public ResponseEntity<MailTemplateApiResponse<MailTemplateResult>> preview(
            @RequestBody MailTemplateApiRequest request
    ) {
        try {
            if (request == null || request.templateId() == null || request.templateId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(MailTemplateApiResponse.error("NULL_INPUT", "templateId is required"));
            }

            MailTemplateApiRequest previewRequest = new MailTemplateApiRequest(
                    request.templateId(),
                    request.templateHtml(),
                    request.templateText(),
                    request.variables(),
                    request.escapeStrategy() != null ? request.escapeStrategy() : "ESCAPE",
                    "PREVIEW",
                    request.watermarkText() != null ? request.watermarkText() : MailTemplateConfig.PREVIEW_WATERMARK,
                    request.maskFields(),
                    request.timeoutMillis() != null ? request.timeoutMillis() : MailTemplateConfig.PREVIEW_TIMEOUT_MILLIS
            );

            MailTemplateResult result = renderer.render(previewRequest.toServiceRequest());
            return ResponseEntity.ok(MailTemplateApiResponse.success(result));
        } catch (MailTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(buildErrorResponse(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MailTemplateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/validate")
    public ResponseEntity<MailTemplateApiResponse<ValidationResult>> validate(
            @RequestBody MailTemplateApiRequest request
    ) {
        try {
            if (request == null || request.templateId() == null || request.templateId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(MailTemplateApiResponse.error("NULL_INPUT", "templateId is required"));
            }

            ValidationResult result = validateTemplate(request);
            return ResponseEntity.ok(MailTemplateApiResponse.success(result));
        } catch (MailTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(buildValidationError(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MailTemplateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/policy")
    public ResponseEntity<MailTemplateApiResponse<PolicyInfo>> policy() {
        PolicyInfo info = new PolicyInfo(
                MailTemplateConfig.POLICY_VERSION,
                MailTemplateConfig.MAX_TEMPLATE_BYTES,
                MailTemplateConfig.MAX_VARIABLES,
                MailTemplateConfig.MAX_INCLUDE_DEPTH,
                MailTemplateConfig.MAX_CONDITIONAL_DEPTH,
                MailTemplateConfig.MAX_PLURAL_BRANCHES,
                MailTemplateConfig.MAX_OUTPUT_BYTES,
                MailTemplateConfig.PREVIEW_TIMEOUT_MILLIS,
                MailTemplateConfig.getUrlAllowlistAsList(),
                MailTemplateConfig.getAttachmentAllowlistAsList()
        );
        return ResponseEntity.ok(MailTemplateApiResponse.success(info));
    }

    private ValidationResult validateTemplate(MailTemplateApiRequest request) {
        List<String> errors = new java.util.ArrayList<>();

        String html = request.templateHtml();
        String text = request.templateText();

        if (html != null && !html.isBlank()) {
            try {
                MailTemplateParser.parse(html, request.templateId() + "-html");
            } catch (MailTemplateException e) {
                errors.add("HTML: " + e.getMessage());
            }
        }

        if (text != null && !text.isBlank()) {
            try {
                MailTemplateParser.parse(text, request.templateId() + "-text");
            } catch (MailTemplateException e) {
                errors.add("Text: " + e.getMessage());
            }
        }

        return new ValidationResult(
                errors.isEmpty(),
                errors,
                MailTemplateConfig.POLICY_VERSION
        );
    }

    private <T> MailTemplateApiResponse<T> buildErrorResponse(MailTemplateException e) {
        if (e.getOffset() != null || e.getBlockId() != null) {
            return MailTemplateApiResponse.error(e.getErrorCode(), e.getMessage(), e.getOffset(), e.getBlockId());
        }
        if (e.getDiagnostics() != null && !e.getDiagnostics().isEmpty()) {
            return MailTemplateApiResponse.error(e.getErrorCode(), e.getMessage(), e.getDiagnostics());
        }
        return MailTemplateApiResponse.error(e.getErrorCode(), e.getMessage());
    }

    private MailTemplateApiResponse<ValidationResult> buildValidationError(MailTemplateException e) {
        return MailTemplateApiResponse.error(e.getErrorCode(), e.getMessage(), e.getOffset(), e.getBlockId());
    }

    public record ValidationResult(
            boolean valid,
            List<String> errors,
            String policyVersion
    ) {}

    public record PolicyInfo(
            String policyVersion,
            int maxTemplateBytes,
            int maxVariables,
            int maxIncludeDepth,
            int maxConditionalDepth,
            int maxPluralBranches,
            int maxOutputBytes,
            int previewTimeoutMillis,
            List<String> urlAllowlist,
            List<String> attachmentAllowlist
    ) {}
}
