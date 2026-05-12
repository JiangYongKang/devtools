package com.devtools.pemview;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * PEM 证书解析 HTTP 控制器。
 * 
 * 证书解析与 HTTP 门面同源策略：
 * - 所有 PEM 解析逻辑集中在 PemViewService
 * - 控制器仅负责 HTTP 协议适配和错误映射
 * - 禁止在控制器层手写第二套 ASN.1 遍历逻辑
 * 
 * 线程安全：
 * - 控制器无状态，可在多线程环境下并发调用
 * - Service 层复用业务逻辑，每次请求独立处理
 */
@RestController
@RequestMapping("/api/pemview")
public class PemViewController {

    private final PemViewService service;

    /**
     * 依赖注入构造函数。
     * 
     * 线程安全：构造时注入 Service，后续仅读取，线程安全
     */
    @Autowired
    public PemViewController(PemViewService service) {
        this.service = service;
    }

    /**
     * 解析 PEM 格式证书或证书链。
     * 
     * 失败时摘要填充策略：
     * - 请求级错误（null、空、超限）立即返回错误响应，不填充任何摘要
     * - 证书链内部分解析失败在响应 data 中包含 parsingError 字段
     * - 单个证书解析失败不影响其他证书解析
     * 
     * 链校验深度：
     * - 最大支持 10 个证书
     * - 超过限制时 truncated 标记为 true
     * 
     * 最坏情况复杂度：
     * - 与 Service 层相同，O(n + m * e)
     * - HTTP 序列化开销为 O(k)，k 为摘要 JSON 大小
     * 
     * 错误映射策略：
     * - PemViewException 映射为 400 Bad Request，携带具体 errorCode
     * - IllegalArgumentException 映射为 400 Bad Request，errorCode=INVALID_PARAMETER
     * 
     * @param request HTTP 请求体
     * @return HTTP 响应
     */
    @PostMapping("/parse")
    public ResponseEntity<PemViewApiResponse<PemViewResult>> parse(
            @RequestBody PemViewApiRequest request) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(PemViewApiResponse.error("NULL_INPUT", "请求体不能为空"));
            }

            PemViewRequest serviceRequest = new PemViewRequest(request.pem());
            PemViewResult result = service.parse(serviceRequest);

            return ResponseEntity.ok(PemViewApiResponse.success(result));
        } catch (PemViewException e) {
            return ResponseEntity.badRequest()
                    .body(PemViewApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(PemViewApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
