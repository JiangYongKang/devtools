package com.devtools.mailtemplate;

import java.util.List;
import java.util.Map;

public record MailTemplateResult(
        String policyVersion,
        String templateId,
        String renderedHtml,
        String renderedText,
        int outputBytesHtml,
        int outputBytesText,
        int renderSteps,
        int includeDepth,
        int conditionalDepth,
        List<String> watermarks,
        List<String> maskedFields,
        List<String> urlsAllowed,
        List<String> attachmentsAllowed,
        Map<String, Object> validationContext
) {

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String templateId;
        private String renderedHtml;
        private String renderedText;
        private int outputBytesHtml;
        private int outputBytesText;
        private int renderSteps;
        private int includeDepth;
        private int conditionalDepth;
        private List<String> watermarks = java.util.Collections.emptyList();
        private List<String> maskedFields = java.util.Collections.emptyList();
        private List<String> urlsAllowed = java.util.Collections.emptyList();
        private List<String> attachmentsAllowed = java.util.Collections.emptyList();
        private Map<String, Object> validationContext = java.util.Collections.emptyMap();

        public Builder templateId(String templateId) {
            this.templateId = templateId;
            return this;
        }

        public Builder renderedHtml(String renderedHtml) {
            this.renderedHtml = renderedHtml;
            return this;
        }

        public Builder renderedText(String renderedText) {
            this.renderedText = renderedText;
            return this;
        }

        public Builder outputBytesHtml(int outputBytesHtml) {
            this.outputBytesHtml = outputBytesHtml;
            return this;
        }

        public Builder outputBytesText(int outputBytesText) {
            this.outputBytesText = outputBytesText;
            return this;
        }

        public Builder renderSteps(int renderSteps) {
            this.renderSteps = renderSteps;
            return this;
        }

        public Builder includeDepth(int includeDepth) {
            this.includeDepth = includeDepth;
            return this;
        }

        public Builder conditionalDepth(int conditionalDepth) {
            this.conditionalDepth = conditionalDepth;
            return this;
        }

        public Builder watermarks(List<String> watermarks) {
            if (watermarks != null) {
                this.watermarks = watermarks;
            }
            return this;
        }

        public Builder maskedFields(List<String> maskedFields) {
            if (maskedFields != null) {
                this.maskedFields = maskedFields;
            }
            return this;
        }

        public Builder urlsAllowed(List<String> urlsAllowed) {
            if (urlsAllowed != null) {
                this.urlsAllowed = urlsAllowed;
            }
            return this;
        }

        public Builder attachmentsAllowed(List<String> attachmentsAllowed) {
            if (attachmentsAllowed != null) {
                this.attachmentsAllowed = attachmentsAllowed;
            }
            return this;
        }

        public Builder validationContext(Map<String, Object> validationContext) {
            if (validationContext != null) {
                this.validationContext = validationContext;
            }
            return this;
        }

        public MailTemplateResult build() {
            return new MailTemplateResult(
                    MailTemplateConfig.POLICY_VERSION,
                    templateId,
                    renderedHtml,
                    renderedText,
                    outputBytesHtml,
                    outputBytesText,
                    renderSteps,
                    includeDepth,
                    conditionalDepth,
                    watermarks,
                    maskedFields,
                    urlsAllowed,
                    attachmentsAllowed,
                    validationContext
            );
        }
    }
}
