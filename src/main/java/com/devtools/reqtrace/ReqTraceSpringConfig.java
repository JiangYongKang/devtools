package com.devtools.reqtrace;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReqTraceSpringConfig {

    @Bean
    public ReqTraceService reqTraceService() {
        return new ReqTraceService();
    }
}
