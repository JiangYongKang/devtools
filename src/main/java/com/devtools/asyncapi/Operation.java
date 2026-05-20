package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class Operation {
    private final String operationId;
    private final OperationDirection direction;
    private final String summary;
    private final String description;
    private final List<Message> messages;
    private final List<Binding> bindings;

    public static class Builder {
        private String operationId;
        private OperationDirection direction;
        private String summary;
        private String description;
        private List<Message> messages = new ArrayList<>();
        private List<Binding> bindings = new ArrayList<>();

        public Builder operationId(String operationId) {
            this.operationId = operationId;
            return this;
        }

        public Builder direction(OperationDirection direction) {
            this.direction = direction;
            return this;
        }

        public Builder summary(String summary) {
            this.summary = summary;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder addMessage(Message message) {
            this.messages.add(message);
            return this;
        }

        public Builder addBinding(Binding binding) {
            this.bindings.add(binding);
            return this;
        }

        public Operation build() {
            return new Operation(this);
        }
    }

    private Operation(Builder builder) {
        this.operationId = builder.operationId;
        this.direction = builder.direction;
        this.summary = builder.summary;
        this.description = builder.description;
        this.messages = builder.messages;
        this.bindings = builder.bindings;
    }

    public String getOperationId() {
        return operationId;
    }

    public OperationDirection getDirection() {
        return direction;
    }

    public String getSummary() {
        return summary;
    }

    public String getDescription() {
        return description;
    }

    public List<Message> getMessages() {
        return messages;
    }

    public List<Binding> getBindings() {
        return bindings;
    }
}
