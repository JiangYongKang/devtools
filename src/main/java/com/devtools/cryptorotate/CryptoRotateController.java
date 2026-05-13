package com.devtools.cryptorotate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST 控制器：暴露密钥生成与轮换提示 HTTP 接口。
 * 线程安全：Spring MVC 控制器默认单例，委托给无状态 Service，线程安全。
 * 弃用日历快照：通过 Service 层访问只读弃用日历，不复制第二套。
 * 曲线名大小写规范化：通过 API Request 转换层规范化。
 */
@RestController
@RequestMapping("/api/cryptorotate")
public class CryptoRotateController {

    private final CryptoRotateService cryptoRotateService;

    @Autowired
    public CryptoRotateController(CryptoRotateService cryptoRotateService) {
        this.cryptoRotateService = cryptoRotateService;
    }

    /**
     * 批量生成密钥。
     * 随机源质量假设：依赖 Service 层的 SecureRandom。
     * 敏感缓冲区清零义务：Service 层处理敏感缓冲区清零。
     * 最坏情况编码输出长度上界：受 MAX_TOTAL_PEM_SIZE 限制为 32KB。
     */
    @PostMapping("/generate")
    public ResponseEntity<CryptoRotateApiResponse<CryptoRotateApiResponse.BatchKeyResultView>> generate(
            @RequestBody CryptoRotateApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CryptoRotateApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(CryptoRotateApiResponse.error("NULL_INPUT", "items list cannot be empty"));
            }

            BatchKeyRequest serviceRequest = request.toServiceRequest();
            BatchKeyResult result = cryptoRotateService.generateKeys(serviceRequest);
            CryptoRotateApiResponse.BatchKeyResultView view =
                    CryptoRotateApiResponse.BatchKeyResultView.from(result);

            return ResponseEntity.ok(CryptoRotateApiResponse.success(view));
        } catch (CryptoRotateException e) {
            return ResponseEntity.badRequest()
                    .body(CryptoRotateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CryptoRotateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 获取轮换提示。
     * 随机源质量假设：仅读弃用日历，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：约 500 字节。
     */
    @PostMapping("/hint")
    public ResponseEntity<CryptoRotateApiResponse<CryptoRotateApiResponse.RotationHintView>> getHint(
            @RequestBody RotationHintApiRequest request
    ) {
        try {
            if (request == null || request.family() == null) {
                return ResponseEntity.badRequest()
                        .body(CryptoRotateApiResponse.error("NULL_INPUT", "family is required"));
            }

            AlgorithmFamily family = parseFamily(request.family());
            RotationHintRequest serviceRequest = new RotationHintRequest(
                    family,
                    request.keySize(),
                    request.curveName(),
                    request.creationDate() != null
                            ? java.time.LocalDate.parse(request.creationDate())
                            : null
            );

            RotationHintResult result = cryptoRotateService.getRotationHint(serviceRequest);
            CryptoRotateApiResponse.RotationHintView view =
                    CryptoRotateApiResponse.RotationHintView.from(result);

            return ResponseEntity.ok(CryptoRotateApiResponse.success(view));
        } catch (CryptoRotateException e) {
            return ResponseEntity.badRequest()
                    .body(CryptoRotateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (java.time.format.DateTimeParseException e) {
            return ResponseEntity.badRequest()
                    .body(CryptoRotateApiResponse.error("INVALID_DATE", "Invalid date format: " + e.getMessage()));
        }
    }

    private AlgorithmFamily parseFamily(String family) {
        if (family == null) {
            throw new CryptoRotateException("INVALID_FAMILY", "Algorithm family is required");
        }
        try {
            return AlgorithmFamily.valueOf(family.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CryptoRotateException("INVALID_FAMILY",
                    "Unknown algorithm family: " + family);
        }
    }

    /**
     * 轮换提示 API 请求体。
     * 线程安全：record 不可变，线程安全。
     */
    public record RotationHintApiRequest(
            String family,
            Integer keySize,
            String curveName,
            String creationDate
    ) {}
}
