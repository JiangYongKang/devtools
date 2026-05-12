package com.devtools.idstyle;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class IdStyleService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LONG = "INPUT_TOO_LONG";
    private static final String ERROR_CODE_INVALID_CHARACTER = "INVALID_CHARACTER";
    private static final String ERROR_CODE_INVALID_STYLE = "INVALID_STYLE";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_TOO_LONG = "BATCH_TOO_LONG";

    /**
     * 将单个标识符从源风格转换为目标风格。
     * 连续大写窗口：检测驼峰边界时，使用窗口大小为 3 的滑动窗口识别连续大写缩写的末尾（如 XMLParser -> XML + Parser）。
     * 数字附着规则：数字直接附着在相邻字母或数字上，不单独分词（如 http200 -> http200）。
     * 最坏情况线性扫描上界：O(n)，单次线性扫描即可完成分词与渲染。
     * Unicode 标识符支持：本实现仅支持 ASCII 范围内的标识符，不支持 Unicode 字符。
     * 线程安全：本类为无状态服务类，所有方法线程安全。
     */
    public IdStyleConvertResult convert(IdStyleConvertRequest request) {
        if (request == null) {
            throw new IdStyleException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }

        String identifier = request.identifier();
        IdStyle sourceStyle = request.sourceStyle();
        IdStyle targetStyle = request.targetStyle();

        if (identifier == null) {
            throw new IdStyleException(ERROR_CODE_NULL_INPUT, "Identifier cannot be null");
        }
        if (sourceStyle == null) {
            throw new IdStyleException(ERROR_CODE_NULL_INPUT, "Source style cannot be null");
        }
        if (targetStyle == null) {
            throw new IdStyleException(ERROR_CODE_NULL_INPUT, "Target style cannot be null");
        }

        IdTokenizer.TokenizeResult tokenizeResult = IdTokenizer.tokenize(identifier);
        String result = IdTokenizer.render(tokenizeResult, targetStyle);

        return new IdStyleConvertResult(
                identifier,
                sourceStyle,
                targetStyle,
                result,
                tokenizeResult.tokens().size()
        );
    }

    /**
     * 批量转换标识符风格。
     * 连续大写窗口：与单次转换相同，使用窗口大小为 3 的滑动窗口识别连续大写缩写。
     * 数字附着规则：与单次转换相同，数字直接附着在相邻字母或数字上。
     * 最坏情况线性扫描上界：O(m)，其中 m 为所有标识符总长度；批量顺序保持。
     * Unicode 标识符支持：本实现仅支持 ASCII 范围内的标识符，不支持 Unicode 字符。
     * 线程安全：本类为无状态服务类，所有方法线程安全。
     * 批量顺序保持：结果列表的顺序与输入列表的顺序严格一致。
     */
    public IdStyleBatchResult batchConvert(IdStyleBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new IdStyleException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<IdStyleConvertRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > IdTokenizer.MAX_BATCH_SIZE) {
            throw new IdStyleException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + IdTokenizer.MAX_BATCH_SIZE + ")");
        }

        int totalLength = 0;
        for (IdStyleConvertRequest item : items) {
            if (item != null && item.identifier() != null) {
                totalLength += item.identifier().length();
            }
        }

        if (totalLength > IdTokenizer.MAX_BATCH_TOTAL_LENGTH) {
            throw new IdStyleException(ERROR_CODE_BATCH_TOO_LONG,
                    "Total input length (" + totalLength + ") exceeds batch limit (" + IdTokenizer.MAX_BATCH_TOTAL_LENGTH + ")");
        }

        boolean failFast = Boolean.TRUE.equals(request.failFast());
        List<IdStyleBatchResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            IdStyleConvertRequest item = items.get(i);
            try {
                IdStyleConvertResult result = convert(item);
                results.add(new IdStyleBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (IdStyleException e) {
                results.add(new IdStyleBatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new IdStyleBatchResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    public static int getMaxSingleIdLength() {
        return IdTokenizer.MAX_SINGLE_ID_LENGTH;
    }

    public static int getMaxBatchSize() {
        return IdTokenizer.MAX_BATCH_SIZE;
    }

    public static int getMaxBatchTotalLength() {
        return IdTokenizer.MAX_BATCH_TOTAL_LENGTH;
    }
}
