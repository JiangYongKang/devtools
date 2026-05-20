package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class Channel {
    private final String address;
    private final String title;
    private final String summary;
    private final String description;
    private final List<Operation> operations;
    private final List<Binding> bindings;
    private final List<Message> messages;

    public static class Builder {
        private String address;
        private String title;
        private String summary;
        private String description;
        private List<Operation> operations = new ArrayList<>();
        private List<Binding> bindings = new ArrayList<>();
        private List<Message> messages = new ArrayList<>();

        public Builder address(String address) {
            this.address = address;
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

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder addOperation(Operation operation) {
            this.operations.add(operation);
            return this;
        }

        public Builder addBinding(Binding binding) {
            this.bindings.add(binding);
            return this;
        }

        public Builder addMessage(Message message) {
            this.messages.add(message);
            return this;
        }

        public Channel build() {
            return new Channel(this);
        }
    }

    private Channel(Builder builder) {
        this.address = builder.address;
        this.title = builder.title;
        this.summary = builder.summary;
        this.description = builder.description;
        this.operations = builder.operations;
        this.bindings = builder.bindings;
        this.messages = builder.messages;
    }

    public String getAddress() {
        return address;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public String getDescription() {
        return description;
    }

    public List<Operation> getOperations() {
        return operations;
    }

    public List<Binding> getBindings() {
        return bindings;
    }

    public List<Message> getMessages() {
        return messages;
    }

    public boolean hasTemplateParameters() {
        return address != null && address.contains("{") && address.contains("}");
    }
}
