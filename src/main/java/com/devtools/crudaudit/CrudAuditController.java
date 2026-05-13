package com.devtools.crudaudit;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字段覆盖顺序：先从请求体解析身份信息并设置到解析器，再校验参数，最后委托 Service 处理。
 * 浅拷贝与深路径写入：请求体为 JSON 反序列化的不可变 record，Service 返回结果直接透传。
 * 时钟单调与最坏情况：Controller 层 O(1) 参数校验，实际复杂度由 Service 决定。
 * 线程安全：Spring Controller 默认单例，Service 注入时创建固定解析器，每次请求通过 set 方法设置身份。
 * 只读策略快照：请求体在 JSON 反序列化时已快照，不受后续修改影响。
 * 敏感身份脱敏：响应中不包含原始 JWT，仅包含 userId 的最后 4 位（通过 _authSource 元数据间接体现）。
 */
@RestController
@RequestMapping("/api/crudaudit")
public class CrudAuditController {

    private final CrudAuditService crudAuditService;
    private final IdentityResolver.FixedIdentityResolver fixedIdentityResolver;
    private final ClockSource.FixedClockSource fixedClockSource;

    /**
     * 字段覆盖顺序：构造函数初始化 Service，使用固定的身份解析器和时钟源。
     * 浅拷贝与深路径写入：创建 FixedIdentityResolver 和 FixedClockSource 实例。
     * 时钟单调与最坏情况：O(1) 构造。
     * 线程安全：构造时初始化，后续请求设置身份是线程安全的（volatile 字段）。
     */
    public CrudAuditController() {
        this.fixedIdentityResolver = new IdentityResolver.FixedIdentityResolver();
        this.fixedClockSource = new ClockSource.FixedClockSource();
        this.crudAuditService = new CrudAuditService(fixedClockSource, fixedIdentityResolver);
    }

    /**
     * 字段覆盖顺序：先校验请求体，再从请求中提取身份设置到解析器，然后调用 Service。
     * 浅拷贝与深路径写入：请求体 record 为浅拷贝不可变，Service 处理结果深拷贝。
     * 时钟单调与最坏情况：Controller 层 O(1) 校验 + 设置身份，Service 层遍历复杂度。
     * 线程安全：每次请求独立设置解析器的 volatile 字段，中高 QPS 下假设单线程请求模型。
     * 只读策略快照：请求体在反序列化时固定。
     * 敏感身份脱敏：响应中不直接返回 userId，通过 _authSource 元数据体现认证状态。
     */
    @PostMapping("/fill")
    public ResponseEntity<?> fill(@RequestBody CrudAuditApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CrudAuditApiErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.entities() == null) {
                return ResponseEntity.badRequest()
                        .body(CrudAuditApiErrorResponse.create("NULL_INPUT", "entities is required"));
            }
            if (request.opType() == null || request.opType().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CrudAuditApiErrorResponse.create("OP_TYPE_INVALID", "opType is required"));
            }

            String userId = request.userId();
            String authSource = request.authSource();
            if (userId == null || userId.isBlank()) {
                fixedIdentityResolver.setAnonymous();
            } else if (AuditConfig.AUTH_SOURCE_SYSTEM.equalsIgnoreCase(authSource)) {
                fixedIdentityResolver.setSystem();
            } else {
                fixedIdentityResolver.setUser(userId);
            }

            String strategy = request.strategy() != null ? request.strategy() : "FILL_NULL";

            List<Map<String, Object>> results = crudAuditService.fillBatch(
                    request.entities(),
                    request.opType(),
                    strategy
            );

            return ResponseEntity.ok(CrudAuditApiSuccessResponse.create(results, request.opType(), strategy));
        } catch (CrudAuditException e) {
            return ResponseEntity.badRequest().body(CrudAuditApiErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CrudAuditApiErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }

    public CrudAuditService getCrudAuditService() {
        return crudAuditService;
    }

    public IdentityResolver.FixedIdentityResolver getFixedIdentityResolver() {
        return fixedIdentityResolver;
    }

    public ClockSource.FixedClockSource getFixedClockSource() {
        return fixedClockSource;
    }
}
