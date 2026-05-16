package com.devtools.mailtemplate;

import java.util.Map;
import java.util.Set;

public record MailTemplateApiRequest(
        String templateId,
        String templateHtml,
        String templateText,
        Map<String, Object> variables,
        String escapeStrategy,
        String mode,
        String watermarkText,
        Set<String> maskFields,
        Integer timeoutMillis
) {

    public MailTemplateRequest toServiceRequest() {
        MailTemplateRequest.Builder builder = MailTemplateRequest.builder()
                .templateId(templateId)
                .templateHtml(templateHtml)
                .templateText(templateText)
                .variables(variables);

        if (escapeStrategy != null) {
            builder.escapeStrategy(parseEscapeStrategy(escapeStrategy));
        }
        if (mode != null) {
            builder.mode(parseRenderMode(mode));
        }
        if (watermarkText != null) {
            builder.watermarkText(watermarkText);
        }
        if (maskFields != null) {
            builder.maskFields(maskFields);
        }
        if (timeoutMillis != null) {
            builder.timeoutMillis(timeoutMillis);
        }

        return builder.build();
    }

    private MailTemplateRequest.EscapeStrategy parseEscapeStrategy(String value) {
        try {
            return MailTemplateRequest.EscapeStrategy.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new MailTemplateException("INVALID_PARAMETER",
                    "Invalid escapeStrategy: " + value);
        }
    }

    private MailTemplateRequest.RenderMode parseRenderMode(String value) {
        try {
            return MailTemplateRequest.RenderMode.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new MailTemplateException("INVALID_PARAMETER",
                    "Invalid mode: " + value);
        }
    }
}
