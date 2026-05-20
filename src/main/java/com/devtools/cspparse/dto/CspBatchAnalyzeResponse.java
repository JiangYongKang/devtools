package com.devtools.cspparse.dto;

import com.devtools.cspparse.CspAnalysisResult;

import java.util.ArrayList;
import java.util.List;

public class CspBatchAnalyzeResponse {
    private int totalCount;
    private int successCount;
    private int failedCount;
    private List<BatchResultItem> results;

    public static class BatchResultItem {
        private int index;
        private boolean success;
        private CspAnalysisResult result;
        private String error;

        public BatchResultItem(int index, CspAnalysisResult result) {
            this.index = index;
            this.success = true;
            this.result = result;
        }

        public BatchResultItem(int index, String error) {
            this.index = index;
            this.success = false;
            this.error = error;
        }

        public int getIndex() {
            return index;
        }

        public boolean isSuccess() {
            return success;
        }

        public CspAnalysisResult getResult() {
            return result;
        }

        public String getError() {
            return error;
        }
    }

    public CspBatchAnalyzeResponse() {
        this.results = new ArrayList<>();
    }

    public void addResult(BatchResultItem item) {
        this.results.add(item);
        if (item.isSuccess()) {
            this.successCount++;
        } else {
            this.failedCount++;
        }
        this.totalCount = this.successCount + this.failedCount;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getFailedCount() {
        return failedCount;
    }

    public List<BatchResultItem> getResults() {
        return results;
    }
}
