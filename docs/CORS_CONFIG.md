# CORS 全局配置文档

## 概述

本文档说明了项目中全局跨域资源共享（CORS）的配置方式和详细说明。

## 配置类信息

- **配置类路径**: `com.devtools.config.CorsConfig`
- **配置方式**: 基于 `WebMvcConfigurer` 接口的全局配置
- **生效范围**: 对所有请求路径生效

## 配置详情

### 1. 允许的来源（Allowed Origins）
- **配置值**: `*`（所有来源）
- **说明**: 允许来自任何域名的请求访问本服务的API。

### 2. 允许的HTTP方法（Allowed Methods）
- **配置值**: `*`（所有方法）
- **说明**: 允许所有标准HTTP方法，包括：
  - GET
  - POST
  - PUT
  - DELETE
  - OPTIONS
  - PATCH
  - HEAD

### 3. 允许的请求头（Allowed Headers）
- **配置值**: `*`（所有请求头）
- **说明**: 允许客户端在请求中携带任何自定义请求头。

### 4. 凭证支持（Allow Credentials）
- **配置值**: `true`
- **说明**: 允许请求携带凭证信息，如：
  - Cookie
  - HTTP认证信息
  - 客户端SSL证书

### 5. 预检请求缓存时间（Max Age）
- **配置值**: `3600` 秒（1小时）
- **说明**: 浏览器在发送实际请求前，会先发送一个OPTIONS预检请求。
  该配置指定了预检请求的响应可以被缓存的时间，减少重复预检请求的开销。

## 实现代码

```java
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
                .allowedMethods("*")  // 允许所有HTTP方法
                .allowedHeaders("*")  // 允许所有请求头
                .allowCredentials(true)  // 允许携带凭证
                .maxAge(3600);  // 预检请求缓存时间（1小时）
    }
}
```

## 安全性说明

⚠️ **重要提示**: 本配置采用了最宽松的CORS策略，允许所有来源、所有方法和所有请求头。

这种配置适用于：
- 开发环境
- 内部服务间通信
- 公开API服务

在生产环境中，如果服务需要更严格的安全控制，建议：
1. **限制允许的来源**: 只指定具体的域名，如 `https://example.com`
2. **限制HTTP方法**: 只允许实际使用的方法
3. **限制请求头**: 只允许必要的请求头

## 与其他配置的兼容性

本项目在添加此配置前，未检测到现有的 `WebMvcConfigurer` 或 `CorsFilter` 配置类。
如果未来需要添加其他Web MVC配置：

### 方案1：扩展现有配置类（推荐）
直接在 `CorsConfig` 类中添加其他Web MVC配置，保持所有配置集中管理。

### 方案2：创建新的配置类
创建新的 `WebMvcConfigurer` 实现类，Spring Boot会自动合并多个配置。

### 注意事项
- 避免在多个配置类中重复配置相同的CORS规则
- 如果需要针对特定路径使用不同的CORS规则，可以在 `addMapping` 中指定更具体的路径模式

## 测试方法

启动应用后，可以使用以下方式验证CORS配置是否生效：

### 1. 使用curl测试预检请求
```bash
curl -i -X OPTIONS http://localhost:8080/api/test \
  -H "Origin: http://example.com" \
  -H "Access-Control-Request-Method: GET"
```

预期响应应包含以下头：
- `Access-Control-Allow-Origin: *`
- `Access-Control-Allow-Methods: GET,POST,PUT,DELETE,OPTIONS,PATCH,HEAD`
- `Access-Control-Allow-Headers: *`
- `Access-Control-Max-Age: 3600`

### 2. 使用浏览器开发者工具
在浏览器开发者工具的Network面板中，查看请求的响应头是否包含正确的CORS头信息。

## 配置变更记录

| 日期 | 版本 | 变更内容 | 作者 |
|------|------|----------|------|
| 2026-05-10 | 1.0 | 初始版本，添加全局CORS配置 | - |
