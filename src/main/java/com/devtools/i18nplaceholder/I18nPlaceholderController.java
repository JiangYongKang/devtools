package com.devtools.i18nplaceholder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/i18nplaceholder")
public class I18nPlaceholderController {

    private final I18nPlaceholderService service;

    @Autowired
    public I18nPlaceholderController(I18nPlaceholderService service) {
        this.service = service;
    }

    /**
     * 执行批量国际化占位符替换。
     * 
     * 实参转字符串边界：
     * - 请求中 arguments 为 JSON 原生类型，数字保持 JSON 数值语义
     * - 服务层直接使用 toString()，不做额外本地化格式化
     * 
     * 批量短路策略：
     * - 首个键语法错误或批量超限立即返回 400
     * - 运行时诊断累积到 diagnostics 列表
     * 
     * @param apiRequest HTTP API 请求
     * @return HTTP 响应
     */
    @PostMapping("/resolve")
    public ResponseEntity<I18nPlaceholderApiResponse> resolve(
            @RequestBody I18nPlaceholderApiRequest apiRequest) {
        try {
            I18nPlaceholderSnapshot snapshot = buildSnapshot(apiRequest);
            I18nPlaceholderRequest request = new I18nPlaceholderRequest(
                    apiRequest.locale(),
                    apiRequest.keys(),
                    apiRequest.arguments(),
                    snapshot,
                    apiRequest.resourceVersion()
            );

            I18nPlaceholderResult result = service.resolve(request);

            I18nPlaceholderApiResponse.Data data = new I18nPlaceholderApiResponse.Data(
                    result.effectiveLocale(),
                    result.resolvedMessages(),
                    result.missingKeys(),
                    result.extraArguments(),
                    result.policyVersion(),
                    result.resourceVersion(),
                    result.success()
            );

            return ResponseEntity.ok(I18nPlaceholderApiResponse.success(data, result.diagnostics()));

        } catch (I18nPlaceholderException e) {
            return ResponseEntity.badRequest()
                    .body(I18nPlaceholderApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getErrorDetail(),
                            e.getDiagnostics()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(I18nPlaceholderApiResponse.error(
                            I18nPlaceholderPolicy.ERROR_CODE_INVALID_PARAMETER,
                            e.getMessage(),
                            null,
                            null
                    ));
        }
    }

    /**
     * 获取策略元信息。
     * 
     * 线程安全：
     * - 策略常量静态定义，不可修改
     * - 多线程并发查询安全
     * 
     * @return 策略元信息响应
     */
    @GetMapping("/policy")
    public ResponseEntity<I18nPlaceholderPolicyApiResponse> getPolicy() {
        I18nPlaceholderPolicy policy = new I18nPlaceholderPolicy();
        I18nPlaceholderPolicyApiResponse response = new I18nPlaceholderPolicyApiResponse(
                I18nPlaceholderPolicy.POLICY_VERSION,
                I18nPlaceholderPolicy.SYNTAX_VERSION,
                policy.getMaxBatchKeys(),
                policy.getMaxMessageLength(),
                policy.getMaxNestingDepth(),
                policy.getMissingKeysReportLimit(),
                List.of(I18nPlaceholderPolicy.SELECTOR_PLURAL, I18nPlaceholderPolicy.SELECTOR_GENDER),
                List.of(
                        I18nPlaceholderPolicy.PLURAL_KEY_ZERO,
                        I18nPlaceholderPolicy.PLURAL_KEY_ONE,
                        I18nPlaceholderPolicy.PLURAL_KEY_TWO,
                        I18nPlaceholderPolicy.PLURAL_KEY_FEW,
                        I18nPlaceholderPolicy.PLURAL_KEY_MANY,
                        I18nPlaceholderPolicy.PLURAL_KEY_OTHER
                ),
                List.of(
                        I18nPlaceholderPolicy.GENDER_KEY_MALE,
                        I18nPlaceholderPolicy.GENDER_KEY_FEMALE,
                        I18nPlaceholderPolicy.GENDER_KEY_OTHER,
                        I18nPlaceholderPolicy.GENDER_KEY_NEUTRAL
                )
        );
        return ResponseEntity.ok(response);
    }

    private I18nPlaceholderSnapshot buildSnapshot(I18nPlaceholderApiRequest apiRequest) {
        I18nPlaceholderSnapshot snapshot = new I18nPlaceholderSnapshot();
        if (apiRequest.resources() != null) {
            for (Map.Entry<String, Map<String, String>> localeEntry : apiRequest.resources().entrySet()) {
                String locale = localeEntry.getKey();
                Map<String, String> messages = localeEntry.getValue();
                if (messages != null) {
                    for (Map.Entry<String, String> msgEntry : messages.entrySet()) {
                        snapshot.addMessage(locale, msgEntry.getKey(), msgEntry.getValue());
                    }
                }
            }
        }
        if (apiRequest.keyVersions() != null) {
            for (Map.Entry<String, String> entry : apiRequest.keyVersions().entrySet()) {
                snapshot.addKeyVersion(entry.getKey(), entry.getValue());
            }
        }
        return snapshot.freeze();
    }

    public record I18nPlaceholderPolicyApiResponse(
            boolean success,
            Data data,
            String errorCode,
            String errorMessage
    ) {
        public I18nPlaceholderPolicyApiResponse(String policyVersion, String syntaxVersion,
                                                int maxBatchKeys, int maxMessageLength,
                                                int maxNestingDepth, int missingKeysReportLimit,
                                                List<String> supportedSelectors,
                                                List<String> pluralBranchKeys,
                                                List<String> genderBranchKeys) {
            this(true, new Data(policyVersion, syntaxVersion, maxBatchKeys, maxMessageLength,
                    maxNestingDepth, missingKeysReportLimit, supportedSelectors,
                    pluralBranchKeys, genderBranchKeys), null, null);
        }

        public record Data(
                String policyVersion,
                String syntaxVersion,
                int maxBatchKeys,
                int maxMessageLength,
                int maxNestingDepth,
                int missingKeysReportLimit,
                List<String> supportedSelectors,
                List<String> pluralBranchKeys,
                List<String> genderBranchKeys
        ) {
        }
    }
}
