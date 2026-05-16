package com.devtools.mailtemplate;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;

public class MailTemplateRequest {

    private final String templateId;
    private final String templateHtml;
    private final String templateText;
    private final Map<String, Object> variables;
    private final EscapeStrategy escapeStrategy;
    private final RenderMode mode;
    private final String watermarkText;
    private final Set<String> maskFields;
    private final int timeoutMillis;
    private final Semaphore cancellationSignal;

    public enum EscapeStrategy {
        ESCAPE,
        REJECT,
        RAW
    }

    public enum RenderMode {
        PRODUCTION,
        PREVIEW
    }

    private MailTemplateRequest(Builder builder) {
        this.templateId = builder.templateId;
        this.templateHtml = builder.templateHtml;
        this.templateText = builder.templateText;
        this.variables = builder.variables;
        this.escapeStrategy = builder.escapeStrategy;
        this.mode = builder.mode;
        this.watermarkText = builder.watermarkText;
        this.maskFields = builder.maskFields;
        this.timeoutMillis = builder.timeoutMillis;
        this.cancellationSignal = builder.cancellationSignal;
    }

    public String templateId() {
        return templateId;
    }

    public String templateHtml() {
        return templateHtml;
    }

    public String templateText() {
        return templateText;
    }

    public Map<String, Object> variables() {
        return variables;
    }

    public EscapeStrategy escapeStrategy() {
        return escapeStrategy;
    }

    public RenderMode mode() {
        return mode;
    }

    public String watermarkText() {
        return watermarkText;
    }

    public Set<String> maskFields() {
        return maskFields;
    }

    public int timeoutMillis() {
        return timeoutMillis;
    }

    public Semaphore cancellationSignal() {
        return cancellationSignal;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String templateId;
        private String templateHtml;
        private String templateText;
        private Map<String, Object> variables;
        private EscapeStrategy escapeStrategy = EscapeStrategy.ESCAPE;
        private RenderMode mode = RenderMode.PRODUCTION;
        private String watermarkText = MailTemplateConfig.PREVIEW_WATERMARK;
        private Set<String> maskFields = java.util.Collections.<String>emptySet();
        private int timeoutMillis = MailTemplateConfig.PREVIEW_TIMEOUT_MILLIS;
        private Semaphore cancellationSignal;

        public Builder templateId(String templateId) {
            this.templateId = templateId;
            return this;
        }

        public Builder templateHtml(String templateHtml) {
            this.templateHtml = templateHtml;
            return this;
        }

        public Builder templateText(String templateText) {
            this.templateText = templateText;
            return this;
        }

        public Builder variables(Map<String, Object> variables) {
            this.variables = variables;
            return this;
        }

        public Builder escapeStrategy(EscapeStrategy escapeStrategy) {
            if (escapeStrategy != null) {
                this.escapeStrategy = escapeStrategy;
            }
            return this;
        }

        public Builder mode(RenderMode mode) {
            if (mode != null) {
                this.mode = mode;
            }
            return this;
        }

        public Builder watermarkText(String watermarkText) {
            this.watermarkText = watermarkText;
            return this;
        }

        public Builder maskFields(Set<String> maskFields) {
            if (maskFields != null) {
                this.maskFields = maskFields;
            }
            return this;
        }

        public Builder timeoutMillis(int timeoutMillis) {
            this.timeoutMillis = timeoutMillis;
            return this;
        }

        public Builder cancellationSignal(Semaphore cancellationSignal) {
            this.cancellationSignal = cancellationSignal;
            return this;
        }

        public MailTemplateRequest build() {
            return new MailTemplateRequest(this);
        }
    }
}
