package com.devtools.gracefuldrain.api;

public class StartDrainRequest {
    private Long globalDeadlineMs;
    private Long waitInFlightTimeoutMs;

    public Long getGlobalDeadlineMs() {
        return globalDeadlineMs;
    }

    public void setGlobalDeadlineMs(Long globalDeadlineMs) {
        this.globalDeadlineMs = globalDeadlineMs;
    }

    public Long getWaitInFlightTimeoutMs() {
        return waitInFlightTimeoutMs;
    }

    public void setWaitInFlightTimeoutMs(Long waitInFlightTimeoutMs) {
        this.waitInFlightTimeoutMs = waitInFlightTimeoutMs;
    }
}
