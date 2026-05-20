package com.devtools.cspparse.dto;

public class CspAnalyzeRequest {
    private String policy;
    private String policyType;
    private boolean includeDiff;

    public CspAnalyzeRequest() {
    }

    public CspAnalyzeRequest(String policy, String policyType) {
        this.policy = policy;
        this.policyType = policyType;
    }

    public String getPolicy() {
        return policy;
    }

    public void setPolicy(String policy) {
        this.policy = policy;
    }

    public String getPolicyType() {
        return policyType;
    }

    public void setPolicyType(String policyType) {
        this.policyType = policyType;
    }

    public boolean isIncludeDiff() {
        return includeDiff;
    }

    public void setIncludeDiff(boolean includeDiff) {
        this.includeDiff = includeDiff;
    }
}
