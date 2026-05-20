package com.devtools.asyncapi.dto;

import java.util.List;

public class AsyncApiBatchAnalyzeRequest {
    private List<AsyncApiAnalyzeRequest> documents;
    private boolean failFast;

    public List<AsyncApiAnalyzeRequest> getDocuments() {
        return documents;
    }

    public void setDocuments(List<AsyncApiAnalyzeRequest> documents) {
        this.documents = documents;
    }

    public boolean isFailFast() {
        return failFast;
    }

    public void setFailFast(boolean failFast) {
        this.failFast = failFast;
    }
}
