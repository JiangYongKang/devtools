package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class ChannelSummary {
    private final String address;
    private final boolean hasTemplateParameters;
    private final String title;
    private final String summary;
    private final List<String> operations;
    private final List<String> messageNames;
    private final List<String> bindingTypes;
    private final String qos;
    private final String partitionKey;
    private final boolean hasAllSchemasResolved;
    private final double schemaConfidence;

    public static class Builder {
        private String address;
        private boolean hasTemplateParameters;
        private String title;
        private String summary;
        private List<String> operations = new ArrayList<>();
        private List<String> messageNames = new ArrayList<>();
        private List<String> bindingTypes = new ArrayList<>();
        private String qos;
        private String partitionKey;
        private boolean hasAllSchemasResolved;
        private double schemaConfidence;

        public Builder address(String address) {
            this.address = address;
            return this;
        }

        public Builder hasTemplateParameters(boolean hasTemplateParameters) {
            this.hasTemplateParameters = hasTemplateParameters;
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

        public Builder addOperation(String operation) {
            this.operations.add(operation);
            return this;
        }

        public Builder addMessageName(String messageName) {
            this.messageNames.add(messageName);
            return this;
        }

        public Builder addBindingType(String bindingType) {
            this.bindingTypes.add(bindingType);
            return this;
        }

        public Builder qos(String qos) {
            this.qos = qos;
            return this;
        }

        public Builder partitionKey(String partitionKey) {
            this.partitionKey = partitionKey;
            return this;
        }

        public Builder hasAllSchemasResolved(boolean hasAllSchemasResolved) {
            this.hasAllSchemasResolved = hasAllSchemasResolved;
            return this;
        }

        public Builder schemaConfidence(double schemaConfidence) {
            this.schemaConfidence = schemaConfidence;
            return this;
        }

        public ChannelSummary build() {
            return new ChannelSummary(this);
        }
    }

    private ChannelSummary(Builder builder) {
        this.address = builder.address;
        this.hasTemplateParameters = builder.hasTemplateParameters;
        this.title = builder.title;
        this.summary = builder.summary;
        this.operations = builder.operations;
        this.messageNames = builder.messageNames;
        this.bindingTypes = builder.bindingTypes;
        this.qos = builder.qos;
        this.partitionKey = builder.partitionKey;
        this.hasAllSchemasResolved = builder.hasAllSchemasResolved;
        this.schemaConfidence = builder.schemaConfidence;
    }

    public String getAddress() {
        return address;
    }

    public boolean isHasTemplateParameters() {
        return hasTemplateParameters;
    }

    public String getTitle() {
        return title;
    }

    public String getSummary() {
        return summary;
    }

    public List<String> getOperations() {
        return operations;
    }

    public List<String> getMessageNames() {
        return messageNames;
    }

    public List<String> getBindingTypes() {
        return bindingTypes;
    }

    public String getQos() {
        return qos;
    }

    public String getPartitionKey() {
        return partitionKey;
    }

    public boolean isHasAllSchemasResolved() {
        return hasAllSchemasResolved;
    }

    public double getSchemaConfidence() {
        return schemaConfidence;
    }
}
