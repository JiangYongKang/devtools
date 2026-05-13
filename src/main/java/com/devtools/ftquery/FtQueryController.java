package com.devtools.ftquery;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST 控制器：暴露查询构造 HTTP 接口。
 * 线程安全：Spring MVC 控制器默认单例，委托给无状态 Service，线程安全。
 * 字段目录快照：通过 Service 层访问只读字段目录，不复制第二套白名单。
 * Unicode 规范化：通过 Service 层的转义器应用 NFC 规范化，与 DOC 对齐。
 */
@RestController
@RequestMapping("/api/ftquery")
public class FtQueryController {

    private final FtQueryService ftQueryService;

    @Autowired
    public FtQueryController(FtQueryService ftQueryService) {
        this.ftQueryService = ftQueryService;
    }

    /**
     * 构造查询。
     * 转义完备性假设：委托给 Service 层，Service 层同源执行校验和序列化。
     * 拒绝策略：校验失败立即返回 400 错误，不静默截断。
     * 最坏情况树遍历节点数上界：受 MAX_TOTAL_NODES 限制为 128。
     *
     * @param request HTTP 请求体
     * @return HTTP 响应
     */
    @PostMapping("/build")
    public ResponseEntity<FtQueryApiResponse<FtQueryApiResponse.BuildResultView>> build(
            @RequestBody FtQueryApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(FtQueryApiResponse.error("NULL_REQUEST", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(FtQueryApiResponse.error("NULL_ROOT", "root is required"));
            }

            FtQueryBuildRequest serviceRequest = request.toServiceRequest();
            FtQueryBuildResult result = ftQueryService.build(serviceRequest);
            FtQueryApiResponse.BuildResultView view =
                    FtQueryApiResponse.BuildResultView.from(result);

            return ResponseEntity.ok(FtQueryApiResponse.success(view));
        } catch (FtQueryException e) {
            return ResponseEntity.badRequest()
                    .body(FtQueryApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(FtQueryApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 校验约束树（仅校验不序列化）。
     * 转义完备性假设：仅委托给 Service 层校验。
     * 拒绝策略：校验失败立即返回 400 错误。
     * 最坏情况树遍历节点数上界：受 MAX_TOTAL_NODES 限制为 128。
     *
     * @param request HTTP 请求体
     * @return HTTP 响应
     */
    @PostMapping("/validate")
    public ResponseEntity<FtQueryApiResponse<Boolean>> validate(
            @RequestBody FtQueryApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(FtQueryApiResponse.error("NULL_REQUEST", "Request body is required"));
            }
            if (request.root() == null) {
                return ResponseEntity.badRequest()
                        .body(FtQueryApiResponse.error("NULL_ROOT", "root is required"));
            }

            FtQueryBuildRequest serviceRequest = request.toServiceRequest();
            ftQueryService.validateOnly(serviceRequest.root());

            return ResponseEntity.ok(FtQueryApiResponse.success(true));
        } catch (FtQueryException e) {
            return ResponseEntity.badRequest()
                    .body(FtQueryApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(FtQueryApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
