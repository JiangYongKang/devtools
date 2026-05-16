package com.devtools.concmapview;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

public class MapViewResponse {
    @JsonProperty("success")
    private boolean success;

    @JsonProperty("data")
    private ViewData data;

    @JsonProperty("errorCode")
    private String errorCode;

    @JsonProperty("errorMessage")
    private String errorMessage;

    public static MapViewResponse success(ViewData data) {
        MapViewResponse response = new MapViewResponse();
        response.success = true;
        response.data = data;
        return response;
    }

    public static MapViewResponse error(String errorCode, String errorMessage) {
        MapViewResponse response = new MapViewResponse();
        response.success = false;
        response.errorCode = errorCode;
        response.errorMessage = errorMessage;
        return response;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public ViewData getData() {
        return data;
    }

    public void setData(ViewData data) {
        this.data = data;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public static class ViewData {
        @JsonProperty("strategy")
        private String strategy;

        @JsonProperty("resultMap")
        private Map<String, String> resultMap;

        @JsonProperty("fingerprint")
        private String fingerprint;

        @JsonProperty("fingerprintAlgorithm")
        private String fingerprintAlgorithm;

        @JsonProperty("totalEntries")
        private int totalEntries;

        @JsonProperty("truncatedEntries")
        private int truncatedEntries;

        @JsonProperty("iterationInterruptCount")
        private int iterationInterruptCount;

        @JsonProperty("consistencyLevel")
        private String consistencyLevel;

        @JsonProperty("snapshotVersion")
        private Long snapshotVersion;

        @JsonProperty("isEmpty")
        private boolean isEmpty;

        public ViewData() {
        }

        public String getStrategy() {
            return strategy;
        }

        public void setStrategy(String strategy) {
            this.strategy = strategy;
        }

        public Map<String, String> getResultMap() {
            return resultMap;
        }

        public void setResultMap(Map<String, String> resultMap) {
            this.resultMap = resultMap;
        }

        public String getFingerprint() {
            return fingerprint;
        }

        public void setFingerprint(String fingerprint) {
            this.fingerprint = fingerprint;
        }

        public String getFingerprintAlgorithm() {
            return fingerprintAlgorithm;
        }

        public void setFingerprintAlgorithm(String fingerprintAlgorithm) {
            this.fingerprintAlgorithm = fingerprintAlgorithm;
        }

        public int getTotalEntries() {
            return totalEntries;
        }

        public void setTotalEntries(int totalEntries) {
            this.totalEntries = totalEntries;
        }

        public int getTruncatedEntries() {
            return truncatedEntries;
        }

        public void setTruncatedEntries(int truncatedEntries) {
            this.truncatedEntries = truncatedEntries;
        }

        public int getIterationInterruptCount() {
            return iterationInterruptCount;
        }

        public void setIterationInterruptCount(int iterationInterruptCount) {
            this.iterationInterruptCount = iterationInterruptCount;
        }

        public String getConsistencyLevel() {
            return consistencyLevel;
        }

        public void setConsistencyLevel(String consistencyLevel) {
            this.consistencyLevel = consistencyLevel;
        }

        public Long getSnapshotVersion() {
            return snapshotVersion;
        }

        public void setSnapshotVersion(Long snapshotVersion) {
            this.snapshotVersion = snapshotVersion;
        }

        public boolean isEmpty() {
            return isEmpty;
        }

        public void setEmpty(boolean empty) {
            isEmpty = empty;
        }
    }
}
