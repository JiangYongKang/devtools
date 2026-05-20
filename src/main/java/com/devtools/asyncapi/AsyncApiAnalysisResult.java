package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.List;

public class AsyncApiAnalysisResult {
    private final String asyncapiVersion;
    private final String documentTitle;
    private final String documentVersion;
    private final int channelCount;
    private final int operationCount;
    private final int messageCount;
    private final int unresolvedRefCount;
    private final int maxRefDepth;
    private final List<ChannelSummary> channelSummaries;
    private final List<Conflict> conflicts;
    private final List<Issue> issues;
    private final boolean truncated;

    public static class Builder {
        private String asyncapiVersion;
        private String documentTitle;
        private String documentVersion;
        private int channelCount;
        private int operationCount;
        private int messageCount;
        private int unresolvedRefCount;
        private int maxRefDepth;
        private List<ChannelSummary> channelSummaries = new ArrayList<>();
        private List<Conflict> conflicts = new ArrayList<>();
        private List<Issue> issues = new ArrayList<>();
        private boolean truncated;

        public Builder asyncapiVersion(String asyncapiVersion) {
            this.asyncapiVersion = asyncapiVersion;
            return this;
        }

        public Builder documentTitle(String documentTitle) {
            this.documentTitle = documentTitle;
            return this;
        }

        public Builder documentVersion(String documentVersion) {
            this.documentVersion = documentVersion;
            return this;
        }

        public Builder channelCount(int channelCount) {
            this.channelCount = channelCount;
            return this;
        }

        public Builder operationCount(int operationCount) {
            this.operationCount = operationCount;
            return this;
        }

        public Builder messageCount(int messageCount) {
            this.messageCount = messageCount;
            return this;
        }

        public Builder unresolvedRefCount(int unresolvedRefCount) {
            this.unresolvedRefCount = unresolvedRefCount;
            return this;
        }

        public Builder maxRefDepth(int maxRefDepth) {
            this.maxRefDepth = maxRefDepth;
            return this;
        }

        public Builder channelSummaries(List<ChannelSummary> channelSummaries) {
            this.channelSummaries = channelSummaries;
            return this;
        }

        public Builder addChannelSummary(ChannelSummary summary) {
            this.channelSummaries.add(summary);
            return this;
        }

        public Builder conflicts(List<Conflict> conflicts) {
            this.conflicts = conflicts;
            return this;
        }

        public Builder addConflict(Conflict conflict) {
            this.conflicts.add(conflict);
            return this;
        }

        public Builder issues(List<Issue> issues) {
            this.issues = issues;
            return this;
        }

        public Builder addIssue(Issue issue) {
            this.issues.add(issue);
            return this;
        }

        public Builder truncated(boolean truncated) {
            this.truncated = truncated;
            return this;
        }

        public AsyncApiAnalysisResult build() {
            return new AsyncApiAnalysisResult(this);
        }
    }

    private AsyncApiAnalysisResult(Builder builder) {
        this.asyncapiVersion = builder.asyncapiVersion;
        this.documentTitle = builder.documentTitle;
        this.documentVersion = builder.documentVersion;
        this.channelCount = builder.channelCount;
        this.operationCount = builder.operationCount;
        this.messageCount = builder.messageCount;
        this.unresolvedRefCount = builder.unresolvedRefCount;
        this.maxRefDepth = builder.maxRefDepth;
        this.channelSummaries = builder.channelSummaries;
        this.conflicts = builder.conflicts;
        this.issues = builder.issues;
        this.truncated = builder.truncated;
    }

    public String getAsyncapiVersion() {
        return asyncapiVersion;
    }

    public String getDocumentTitle() {
        return documentTitle;
    }

    public String getDocumentVersion() {
        return documentVersion;
    }

    public int getChannelCount() {
        return channelCount;
    }

    public int getOperationCount() {
        return operationCount;
    }

    public int getMessageCount() {
        return messageCount;
    }

    public int getUnresolvedRefCount() {
        return unresolvedRefCount;
    }

    public int getMaxRefDepth() {
        return maxRefDepth;
    }

    public List<ChannelSummary> getChannelSummaries() {
        return channelSummaries;
    }

    public List<Conflict> getConflicts() {
        return conflicts;
    }

    public List<Issue> getIssues() {
        return issues;
    }

    public boolean isTruncated() {
        return truncated;
    }
}
