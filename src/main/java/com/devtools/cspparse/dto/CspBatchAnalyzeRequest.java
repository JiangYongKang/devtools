package com.devtools.cspparse.dto;

import java.util.List;

public class CspBatchAnalyzeRequest {
    private List<CspAnalyzeRequest> policies;
    private boolean failFast;

    public CspBatchAnalyzeRequest() {
    }

    public List<CspAnalyzeRequest> getPolicies() {
        return policies;
    }

    public void setPolicies(List<CspAnalyzeRequest> policies) {
        this.policies = policies;
    }

    public boolean isFailFast() {
        return failFast;
    }

    public void setFailFast(boolean failFast) {
        this.failFast = failFast;
    }
}
