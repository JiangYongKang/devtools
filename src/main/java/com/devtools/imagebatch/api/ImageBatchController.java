package com.devtools.imagebatch.api;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.devtools.imagebatch.BudgetConfig;
import com.devtools.imagebatch.ImageBatchException;
import com.devtools.imagebatch.ImageBatchService;
import com.devtools.imagebatch.ItemProgress;
import com.devtools.imagebatch.JobProgress;
import com.devtools.imagebatch.JobStatus;
import com.devtools.imagebatch.ProcessingPolicy;

/**
 * 图片批处理 HTTP 控制器。
 * 
 * 契约：
 * - 仅做参数转换和响应封装
 * - 业务逻辑全部委托给 ImageBatchService
 * - 错误体与 DOC_081 一致
 * 
 * 线程安全：无状态，多线程安全
 */
@RestController
@RequestMapping("/api/imagebatch")
public class ImageBatchController {

    private final ImageBatchService service;

    @Autowired
    public ImageBatchController(ImageBatchService service) {
        this.service = service != null ? service : new ImageBatchService();
    }

    /**
     * 提交批处理任务。
     * 
     * 像素与内存假设：
     * - 仅 JSON 解析，无像素分配
     * - 水印 Base64 解码后仅用于大小校验
     * 
     * 线程安全边界：
     * - 无状态，并发安全
     * 
     * 取消协作语义：
     * - 返回任务 ID，后续可通过 cancel 端点取消
     * 
     * 最坏情况复杂度：O(N)，N 为输入数
     */
    @PostMapping("/submit")
    public ResponseEntity<ImageBatchApiResponse<ImageBatchApiResponse.SubmitResult>> submit(
            @RequestBody ImageBatchApiRequest request
    ) {
        try {
            String jobId = service.submit(request);
            JobProgress progress = service.getProgress(jobId);

            ImageBatchApiResponse.SubmitResult result = new ImageBatchApiResponse.SubmitResult(
                    jobId,
                    progress.policyFingerprint(),
                    progress.totalItems(),
                    progress.totalPixels()
            );

            return ResponseEntity.ok(ImageBatchApiResponse.success(result));
        } catch (ImageBatchException e) {
            return ResponseEntity.badRequest()
                    .body(ImageBatchApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getErrorDetail(),
                            e.getPolicyFingerprint(),
                            e.isRetryable()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ImageBatchApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 查询任务进度。
     * 最坏情况复杂度：O(N)
     */
    @GetMapping("/progress/{jobId}")
    public ResponseEntity<ImageBatchApiResponse<ImageBatchApiResponse.ProgressResult>> getProgress(
            @PathVariable String jobId
    ) {
        try {
            JobProgress progress = service.getProgress(jobId);
            ImageBatchApiResponse.ProgressResult result = convertProgress(progress);
            return ResponseEntity.ok(ImageBatchApiResponse.success(result));
        } catch (ImageBatchException e) {
            return ResponseEntity.badRequest()
                    .body(ImageBatchApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        }
    }

    /**
     * 取消任务。
     * 最坏情况复杂度：O(1)
     */
    @PostMapping("/cancel/{jobId}")
    public ResponseEntity<ImageBatchApiResponse<ImageBatchApiResponse.CancelResult>> cancel(
            @PathVariable String jobId
    ) {
        try {
            boolean cancelled = service.cancel(jobId);
            JobProgress progress = service.getProgress(jobId);

            ImageBatchApiResponse.CancelResult result = new ImageBatchApiResponse.CancelResult(
                    jobId,
                    cancelled,
                    progress.status() != null ? progress.status().name() : null
            );

            return ResponseEntity.ok(ImageBatchApiResponse.success(result));
        } catch (ImageBatchException e) {
            return ResponseEntity.badRequest()
                    .body(ImageBatchApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        }
    }

    /**
     * 获取预算元信息。
     * 最坏情况复杂度：O(1)
     */
    @GetMapping("/budget")
    public ResponseEntity<ImageBatchApiResponse<ImageBatchApiResponse.BudgetMeta>> getBudget() {
        BudgetConfig config = service.getBudgetConfig();
        ImageBatchApiResponse.BudgetMeta meta = new ImageBatchApiResponse.BudgetMeta(
                config.maxItemsPerJob(),
                config.maxPixelsPerItem(),
                config.maxTotalPixelsPerJob(),
                config.maxWatermarkAssetBytes(),
                config.maxContainerProbeDepth(),
                ProcessingPolicy.DEFAULT_POLICY_VERSION
        );
        return ResponseEntity.ok(ImageBatchApiResponse.success(meta));
    }

    /**
     * 转换进度。
     * 最坏情况复杂度：O(N)
     */
    private ImageBatchApiResponse.ProgressResult convertProgress(JobProgress progress) {
        List<ImageBatchApiResponse.ItemProgressResult> items = new ArrayList<>();
        if (progress.itemProgresses() != null) {
            for (ItemProgress ip : progress.itemProgresses()) {
                items.add(new ImageBatchApiResponse.ItemProgressResult(
                        ip.itemId(),
                        ip.inputDigest(),
                        ip.status() != null ? ip.status().name() : null,
                        ip.processedPixels(),
                        ip.totalPixels(),
                        ip.outputStorageRef(),
                        ip.outputDigest(),
                        ip.errorCode(),
                        ip.errorMessage()
                ));
            }
        }

        return new ImageBatchApiResponse.ProgressResult(
                progress.jobId(),
                progress.policyFingerprint(),
                progress.status() != null ? progress.status().name() : null,
                progress.totalItems(),
                progress.queuedItems(),
                progress.processingItems(),
                progress.succeededItems(),
                progress.failedItems(),
                progress.skippedItems(),
                progress.cancelledItems(),
                progress.processedPixels(),
                progress.totalPixels(),
                items,
                progress.createdAtMs(),
                progress.startedAtMs(),
                progress.completedAtMs()
        );
    }
}
