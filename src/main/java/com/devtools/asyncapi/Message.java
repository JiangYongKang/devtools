package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class Message {
    private final String messageId;
    private final String name;
    private final String title;
    private final String summary;
    private final SchemaRef payload;
    private final SchemaRef headers;
    private final String contentType;
    private final List<Binding> bindings;

    public static class Builder {
        private String messageId;
        private String name;
        private String title;
        private String summary;
        private SchemaRef payload;
        private SchemaRef headers;
        private String contentType;
        private List<Binding> bindings = new ArrayList<>();

        public Builder messageId(String messageId) {
            this.messageId = messageId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder summary(String summary) {
            this.summary = summary;
            return this;
        }

        public Builder payload(SchemaRef payload) {
            this.payload = payload;
            return this;
        }

        public Builder headers(SchemaRef headers) {
            this.headers = headers;
            return this;
        }

        public Builder contentType(String contentType) {
            this.contentType = contentType;
            return this;
        }

        public Builder addBinding(Binding binding) {
            this.bindings.add(binding);
            return this;
        }

        public Message build() {
            return new Message(this);
        }
    }

    private Message(Builder builder) {
        this.messageId = builder.messageId;
        this.name = builder.name;
        this.title = builder.title;
        this.summary = builder.summary;
        this.payload = builder.payload;
        this.headers = builder.headers;
        this.contentType = builder.contentType;
        this.bindings = builder.bindings;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getName() {
        return name;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public SchemaRef getPayload() {
        return payload;
    }

    public SchemaRef getHeaders() {
        return headers;
    }

    public String getContentType() {
        return contentType;
    }

    public List<Binding> getBindings() {
        return bindings;
    }

    public boolean hasSchema() {
        return payload != null || headers != null;
    }
}
