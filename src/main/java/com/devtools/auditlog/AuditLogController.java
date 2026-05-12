package com.devtools.auditlog;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字段覆盖顺序：先校验请求体，再从 registry 获取模板，最后委托 Service 处理。
 * 脱敏是否可逆：复用 Service 层 MaskingService，所有规则不可逆。
 * 最坏情况序列化时间：Controller 层仅做参数校验和异常转换，O(1)；
 *   实际序列化在 Service 层，复杂度 O(n * log n)。
 * 输出长度阶数：响应体长度与序列化结果线性相关，受 maxOutputBytes 约束。
 * 线程安全：Spring Controller 默认单例，Service 无状态，并发安全。
 * 模板热换读一致性：模板在 Controller 层获取快照，热换不影响当前请求。
 * 时区契约：timestampMillis 使用 UTC 毫秒，与 DOC 对齐。
 */
@RestController
@RequestMapping("/api/auditlog")
public class AuditLogController {

    private final AuditLogService auditLogService;

    /**
     * 字段覆盖顺序：通过构造注入 Service，无额外初始化。
     * 脱敏是否可逆：不涉及脱敏。
     * 最坏情况序列化时间：O(1)。
     * 输出长度阶数：不涉及输出。
     * 线程安全：构造函数线程安全。
     * 模板热换读一致性：不涉及模板。
     * 时区契约：不涉及时间。
     */
    public AuditLogController() {
        this.auditLogService = new AuditLogService();
    }

    /**
     * 字段覆盖顺序：先校验必填参数（templateName），再获取模板，最后调用 Service。
     * 脱敏是否可逆：脱敏逻辑完全在 Service 层，Controller 不做二次处理。
     * 最坏情况序列化时间：Controller 层参数校验 O(1)，Service 处理 O(n * log n)。
     * 输出长度阶数：响应体长度与 Service 输出结果线性相关。
     * 线程安全：每次请求独立处理，无共享可变状态。
     * 模板热换读一致性：从 registry 获取模板快照，热换不影响当前调用。
     * 时区契约：timestampMillis 透传 Service，UTC 毫秒精度。
     */
    @PostMapping("/process")
    public ResponseEntity<?> process(@RequestBody AuditLogApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(AuditLogApiErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.templateName() == null || request.templateName().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(AuditLogApiErrorResponse.create("NULL_INPUT", "templateName is required"));
            }

            AuditLogTemplate template = auditLogService.getTemplate(
                    request.templateName(),
                    request.templateVersion()
            );
            if (template == null) {
                return ResponseEntity.badRequest()
                        .body(AuditLogApiErrorResponse.create(
                                "TEMPLATE_NOT_FOUND",
                                "Template not found: " + request.templateName() +
                                        (request.templateVersion() != null ? ":" + request.templateVersion() : "")
                        ));
            }

            AuditLogEvent event = new AuditLogEvent(
                    request.templateName(),
                    request.templateVersion(),
                    request.eventId(),
                    request.timestampMillis(),
                    request.payload()
            );

            AuditLogResult result = auditLogService.processEvent(event, template);
            return ResponseEntity.ok(AuditLogApiSuccessResponse.create(result));
        } catch (AuditLogException e) {
            return ResponseEntity.badRequest()
                    .body(AuditLogApiErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(AuditLogApiErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
