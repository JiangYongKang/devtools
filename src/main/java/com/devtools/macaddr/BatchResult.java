package com.devtools.macaddr;

import java.util.List;

public class BatchResult {
    private final boolean success;
    private final boolean allEntriesSuccessful;
    private final List<MacAddressResult> results;
    private final long tableVersion;
    private final MacAddressErrorCode errorCode;
    private final String errorMessage;

    private BatchResult(boolean success, boolean allEntriesSuccessful, List<MacAddressResult> results, long tableVersion, MacAddressErrorCode errorCode, String errorMessage) {
        this.success = success;
        this.allEntriesSuccessful = allEntriesSuccessful;
        this.results = results;
        this.tableVersion = tableVersion;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public static BatchResult success(List<MacAddressResult> results, boolean allSuccess, long tableVersion) {
        return new BatchResult(true, allSuccess, results, tableVersion, null, null);
    }

    public static BatchResult failure(MacAddressErrorCode code, String message) {
        return new BatchResult(false, false, null, 0, code, message);
    }

    public boolean isSuccess() { return success; }
    public boolean isAllEntriesSuccessful() { return allEntriesSuccessful; }
    public List<MacAddressResult> getResults() { return results; }
    public long getTableVersion() { return tableVersion; }
    public MacAddressErrorCode getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}
