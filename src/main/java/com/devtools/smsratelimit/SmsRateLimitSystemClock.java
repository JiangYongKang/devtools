package com.devtools.smsratelimit;

public class SmsRateLimitSystemClock implements SmsRateLimitClock {
    @Override
    public long millis() {
        return System.currentTimeMillis();
    }
}
