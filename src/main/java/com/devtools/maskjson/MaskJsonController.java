package com.devtools.maskjson;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字段覆盖顺序：先校验请求体，再委托 Service 执行脱敏，最后转换为统一响应格式。
 * 脱敏是否可逆：Service 层根据 strategy 和 irreversible 标志决定，Controller 不做二次判断。
 * 最坏情况序列化时间：Controller 层 O(1) 参数校验，实际复杂度由 Service 决定。
 * 输出长度阶数：响应体与 Service 输出线性相关。
 * 线程安全：Spring Controller 默认单例，Service 无状态，并发安全。
 * 只读规则快照：请求体中的 rules 和 whitelist 在 Controller 层读取后传递给 Service，不受后续修改影响。
 * Unicode 契约：请求/响应均使用 UTF-8 编码，与 DOC 对齐。
 */
@RestController
@RequestMapping("/api/maskjson")
public class MaskJsonController {

    private final MaskJsonService maskJsonService;

    /**
     * 字段覆盖顺序：通过构造注入 Service。
     * 流式 vs DOM：不涉及解析模式。
     * 栈深度假设：O(1)。
     * 最坏情况遍历节点数上界：O(1)。
     * 线程安全：构造函数线程安全。
     */
    public MaskJsonController() {
        this.maskJsonService = new MaskJsonService();
    }

    /**
     * 字段覆盖顺序：先校验必填参数（inputJson），再调用 Service。
     * 流式 vs DOM：Controller 层不做解析，委托 Service 使用 DOM 模式。
     * 栈深度假设：Controller 层 O(1)，Service 层 O(maxDepth)。
     * 最坏情况遍历节点数上界：受 maxNodeCount 约束。
     * 线程安全：每次请求独立处理，无共享可变状态。
     * 只读规则快照：请求体在 JSON 反序列化时已快照。
     * Unicode 契约：Spring MVC 默认 UTF-8 编码。
     */
    @PostMapping("/mask")
    public ResponseEntity<?> mask(@RequestBody MaskJsonApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(MaskJsonApiErrorResponse.create("NULL_INPUT", "Request body is required"));
            }
            if (request.inputJson() == null) {
                return ResponseEntity.badRequest()
                        .body(MaskJsonApiErrorResponse.create("NULL_INPUT", "inputJson is required"));
            }

            MaskJsonResult result = maskJsonService.maskJson(
                    request.inputJson(),
                    request.rules(),
                    request.whitelist(),
                    request.maxDepth(),
                    request.maxNodeCount(),
                    request.maxInputSizeBytes()
            );

            return ResponseEntity.ok(MaskJsonApiSuccessResponse.create(result));
        } catch (MaskJsonException e) {
            return ResponseEntity.badRequest().body(MaskJsonApiErrorResponse.create(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MaskJsonApiErrorResponse.create("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
