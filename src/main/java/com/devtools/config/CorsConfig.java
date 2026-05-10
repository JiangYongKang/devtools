package com.devtools.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 全局跨域（CORS）配置类
 * 基于 WebMvcConfigurer 实现，对所有请求生效
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")  // 匹配所有请求路径
                .allowedOriginPatterns("*")  // 允许所有来源
                .allowedMethods("*")  // 允许所有HTTP方法（GET, POST, PUT, DELETE, OPTIONS等）
                .allowedHeaders("*")  // 允许所有请求头
                .allowCredentials(true)  // 允许携带凭证（如Cookie）
                .maxAge(3600);  // 预检请求缓存时间，单位秒（1小时）
    }
}
