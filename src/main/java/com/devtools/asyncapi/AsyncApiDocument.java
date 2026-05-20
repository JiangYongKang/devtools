package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class AsyncApiDocument {
    private final String asyncapi;
    private final String id;
    private final String title;
    private final String version;
    private final String description;
    private final List<Channel> channels;
    private final List<Binding> serverBindings;

    public static class Builder {
        private String asyncapi;
        private String id;
        private String title;
        private String version;
        private String description;
        private List<Channel> channels = new ArrayList<>();
        private List<Binding> serverBindings = new ArrayList<>();

        public Builder asyncapi(String asyncapi) {
            this.asyncapi = asyncapi;
            return this;
        }

        public Builder id(String id) {
            this.id = id;
            return this;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder version(String version) {
            this.version = version;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder addChannel(Channel channel) {
            this.channels.add(channel);
            return this;
        }

        public Builder addServerBinding(Binding binding) {
            this.serverBindings.add(binding);
            return this;
        }

        public AsyncApiDocument build() {
            return new AsyncApiDocument(this);
        }
    }

    private AsyncApiDocument(Builder builder) {
        this.asyncapi = builder.asyncapi;
        this.id = builder.id;
        this.title = builder.title;
        this.version = builder.version;
        this.description = builder.description;
        this.channels = builder.channels;
        this.serverBindings = builder.serverBindings;
    }

    public String getAsyncapi() {
        return asyncapi;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getVersion() {
        return version;
    }

    public String getDescription() {
        return description;
    }

    public List<Channel> getChannels() {
        return channels;
    }

    public List<Binding> getServerBindings() {
        return serverBindings;
    }
}
