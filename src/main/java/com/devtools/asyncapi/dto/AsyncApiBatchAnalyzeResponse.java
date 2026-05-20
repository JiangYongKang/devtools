package com.devtools.asyncapi.dto;

import com.devtools.asyncapi.AsyncApiAnalysisResult;

import java.util.ArrayList;
import java.util.List;

public class AsyncApiBatchAnalyzeResponse {
    private final List<BatchResultItem> results;
    private final boolean hasErrors;
    private final int successCount;
    private final int errorCount;

    public static class BatchResultItem {
        private final int index;
        private final AsyncApiAnalysisResult result;
        private final String error;

        public BatchResultItem(int index, AsyncApiAnalysisResult result) {
            this.index = index;
            this.result = result;
            this.error = null;
        }

        public BatchResultItem(int index, String error) {
            this.index = index;
            this.result = null;
            this.error = error;
        }

        public int getIndex() {
            return index;
        }

        public AsyncApiAnalysisResult getResult() {
            return result;
        }

        public String getError() {
            return error;
        }

        public boolean isSuccess() {
            return result != null;
        }
    }

    public AsyncApiBatchAnalyzeResponse(List<BatchResultItem> results) {
        this.results = results != null ? results : new ArrayList<>();
        int success = 0, error = 0;
        for (BatchResultItem item : this.results) {
            if (item.isSuccess()) success++;
            else error++;
        }
        this.successCount = success;
        this.errorCount = error;
        this.hasErrors = error > 0;
    }

    public List<BatchResultItem> getResults() {
        return results;
    }

    public boolean isHasErrors() {
        return hasErrors;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getErrorCount() {
        return errorCount;
    }
}
