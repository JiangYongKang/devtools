package com.devtools.changelogtpl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 未知占位策略：复用 Service 层实现，遇到未定义占位符返回 UNKNOWN_PLACEHOLDER 错误。
 * 换行归一：在 Service 层统一处理，Controller 不做二次处理。
 * 最坏情况体积：maxItemCount * maxItemLength + maxOutputBytes 双重保护。
 * 线程安全：Spring Controller 默认单例，依赖注入 Service 无状态，安全。
 * 是否复用模板编译结果：Controller 不缓存，完全委托 Service 处理。
 */
@RestController
@RequestMapping("/api/changelogtpl")
public class ChangelogTemplateController {

    private final ChangelogTemplateService changelogTemplateService;

    @Autowired
    public ChangelogTemplateController(ChangelogTemplateService changelogTemplateService) {
        this.changelogTemplateService = changelogTemplateService;
    }

    @PostMapping("/render")
    public ResponseEntity<?> render(@RequestBody ChangelogTemplateRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ChangelogApiErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.template() == null || request.template().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ChangelogApiErrorResponse.create("EMPTY_TEMPLATE", "Template cannot be null or blank"));
            }

            ChangelogTemplateResult result = changelogTemplateService.render(request);
            return ResponseEntity.ok(ChangelogApiSuccessResponse.create(result));
        } catch (ChangelogTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(ChangelogApiErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ChangelogApiErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
