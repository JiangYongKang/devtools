package com.devtools.reqtrace;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReqTraceSpringConfig {

    /**
     * 注册 ReqTraceService 为 Spring Bean，供 Controller 注入。
     *
     * <p>线程可见性：单例模式，无成员状态，天然线程安全。
     *
     * <p>子线程继承策略：Service 不直接管理线程；跨线程继承由 TraceHandoff 显式处理。
     *
     * @return ReqTraceService 实例
     */
    @Bean
    public ReqTraceService reqTraceService() {
        return new ReqTraceService();
    }
}
