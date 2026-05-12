package com.devtools.mimehint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * MIME 类型映射查询核心服务。
 * 
 * 契约：
 * - 查表逻辑与 HTTP 门面同源，歧义消解规则统一实现
 * - 空查询列表返回空结果，不虚构映射
 * - 相同表版本与歧义策略下结果确定，便于多实例对齐回归
 * 
 * 线程安全与表加载：
 * - 服务无状态，所有方法只读
 * - 底层映射表静态初始化后冻结，不可修改
 * - 多线程并发调用安全
 * 
 * 最坏情况复杂度说明：
 * - 单键查询：O(1) 哈希表查找
 * - 批量查询：O(K)，K 为键数量
 */
@Service
public class MimeHintService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_KEYS = "EMPTY_KEYS";
    private static final String ERROR_CODE_NULL_DIRECTION = "NULL_DIRECTION";
    private static final String ERROR_CODE_TOO_MANY_KEYS = "TOO_MANY_KEYS";
    private static final String ERROR_CODE_KEY_TOO_LONG = "KEY_TOO_LONG";
    private static final String ERROR_CODE_INVALID_KEY = "INVALID_KEY";
    private static final String ERROR_CODE_INVALID_DIRECTION = "INVALID_DIRECTION";
    private static final String ERROR_CODE_INVALID_AMBIGUITY_STRATEGY = "INVALID_AMBIGUITY_STRATEGY";

    /**
     * 执行 MIME 映射查询。
     * 大小写折叠规则：扩展名/类型先规范化再查询
     * 参数剥离顺序：MIME 类型先按分号截断再查表
     * 最坏情况复杂度：O(K)，K 为键数量
     * 
     * @param request 查询请求
     * @return 查询结果
     */
    public MimeHintResult query(MimeHintRequest request) {
        validateRequest(request);

        List<String> keys = request.keys();
        MimeHintRequest.QueryDirection direction = request.direction();
        MimeHintRequest.AmbiguityStrategy strategy = request.ambiguityStrategyOrDefault();
        boolean stripParams = request.stripParametersOrDefault();

        int maxKeyCount = request.maxKeyCount() != null
                ? request.maxKeyCount()
                : MimeTypeRegistry.getMaxKeyCount();
        int maxKeyLength = request.maxKeyLength() != null
                ? request.maxKeyLength()
                : MimeTypeRegistry.getMaxKeyLength();

        validateKeyConstraints(keys, maxKeyCount, maxKeyLength);

        List<MimeHintResult.KeyResult> results = new ArrayList<>(keys.size());
        int matchedCount = 0;
        int unknownCount = 0;

        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            MimeHintResult.KeyResult keyResult;

            if (key == null || key.trim().isEmpty()) {
                keyResult = new MimeHintResult.KeyResult(
                        key, i, false, false,
                        Collections.emptyList(), null,
                        "Key is null or empty"
                );
            } else if (direction == MimeHintRequest.QueryDirection.EXTENSION_TO_MIME) {
                keyResult = queryExtension(key, i, strategy, stripParams);
            } else {
                keyResult = queryMimeType(key, i, strategy, stripParams);
            }

            if (keyResult.found()) {
                matchedCount++;
            } else if (keyResult.unknownReason() != null && !keyResult.unknownReason().isEmpty()) {
                unknownCount++;
            }

            results.add(keyResult);
        }

        return new MimeHintResult(
                MimeTypeRegistry.getTableVersion(),
                keys.size(),
                matchedCount,
                unknownCount,
                Collections.unmodifiableList(results)
        );
    }

    /**
     * 按扩展名查询 MIME 类型。
     * 大小写折叠：去除前导点后转小写
     * 最坏情况复杂度：O(1) 哈希查询
     */
    private MimeHintResult.KeyResult queryExtension(
            String extension,
            int index,
            MimeHintRequest.AmbiguityStrategy strategy,
            boolean stripParams
    ) {
        boolean ambiguous = MimeTypeRegistry.isExtensionAmbiguous(extension);
        String[] mimes = MimeTypeRegistry.getMimeTypesByExtension(extension, strategy);

        if (mimes == null || mimes.length == 0) {
            return new MimeHintResult.KeyResult(
                    extension, index, false, ambiguous,
                    Collections.emptyList(), null,
                    "Unknown extension"
            );
        }

        List<String> values = Arrays.asList(mimes);
        String primary = values.get(0);

        return new MimeHintResult.KeyResult(
                extension, index, true, ambiguous,
                Collections.unmodifiableList(values),
                primary,
                null
        );
    }

    /**
     * 按 MIME 类型查询扩展名。
     * 参数剥离顺序：先按分号截断参数，再转小写规范化
     * 最坏情况复杂度：O(1) 哈希查询
     */
    private MimeHintResult.KeyResult queryMimeType(
            String mimeType,
            int index,
            MimeHintRequest.AmbiguityStrategy strategy,
            boolean stripParams
    ) {
        boolean ambiguous = MimeTypeRegistry.isMimeAmbiguous(mimeType, stripParams);
        String[] exts = MimeTypeRegistry.getExtensionsByMimeType(mimeType, stripParams, strategy);

        if (exts == null || exts.length == 0) {
            return new MimeHintResult.KeyResult(
                    mimeType, index, false, ambiguous,
                    Collections.emptyList(), null,
                    "Unknown MIME type"
            );
        }

        List<String> values = Arrays.asList(exts);
        String primary = values.get(0);

        return new MimeHintResult.KeyResult(
                mimeType, index, true, ambiguous,
                Collections.unmodifiableList(values),
                primary,
                null
        );
    }

    /**
     * 验证请求输入。
     * 短路策略：任一非法条件触发即抛出异常
     * 最坏情况复杂度：O(1)
     */
    private void validateRequest(MimeHintRequest request) {
        if (request == null) {
            throw new MimeHintException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.direction() == null) {
            throw new MimeHintException(ERROR_CODE_NULL_DIRECTION, "Query direction cannot be null");
        }
        if (request.keys() == null) {
            throw new MimeHintException(ERROR_CODE_NULL_INPUT, "Keys list cannot be null");
        }
    }

    /**
     * 验证键列表约束。
     * 乘积守卫：条数与长度分别校验
     * 最坏情况复杂度：O(K)，K 为键数量
     */
    private void validateKeyConstraints(List<String> keys, int maxKeyCount, int maxKeyLength) {
        if (keys.size() > maxKeyCount) {
            throw new MimeHintException(
                    ERROR_CODE_TOO_MANY_KEYS,
                    "Key count exceeds limit: " + keys.size() + " > " + maxKeyCount,
                    "Maximum key count is " + maxKeyCount
            );
        }

        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            if (key != null && key.length() > maxKeyLength) {
                throw new MimeHintException(
                        ERROR_CODE_KEY_TOO_LONG,
                        "Key at index " + i + " exceeds length limit: " + key.length() + " > " + maxKeyLength,
                        "Maximum key length is " + maxKeyLength
                );
            }
        }
    }

    public static int getDefaultMaxKeyCount() {
        return MimeTypeRegistry.getMaxKeyCount();
    }

    public static int getDefaultMaxKeyLength() {
        return MimeTypeRegistry.getMaxKeyLength();
    }

    public static String getTableVersion() {
        return MimeTypeRegistry.getTableVersion();
    }
}
