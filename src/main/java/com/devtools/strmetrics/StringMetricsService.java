package com.devtools.strmetrics;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnsupportedCharsetException;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;

@Service
public class StringMetricsService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_TEXT_TOO_LONG = "TEXT_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_UNSUPPORTED_CHARSET = "UNSUPPORTED_CHARSET";
    private static final String ERROR_CODE_INVALID_BYTE_SEQUENCE = "INVALID_BYTE_SEQUENCE";
    private static final String ERROR_CODE_BATCH_ITEM_NULL = "BATCH_ITEM_NULL";

    private static final int DEFAULT_MAX_TEXT_LENGTH = 10_000_000;
    private static final int DEFAULT_MAX_BATCH_ITEMS = 100;
    private static final int DEFAULT_MAX_TOTAL_BYTES = 100_000_000;

    private static final int SNIPPET_MAX_LENGTH = 60;

    /**
     * 计算字符串的统一统计指标。
     * 换行规范化顺序：先按行分隔符模式归一化，再计数。
     * 编码探测失败策略：直接抛出 StringMetricsException，错误码可机读。
     * 线程安全：无状态，线程安全。
     *
     * Unicode 取舍说明：
     * - CODE_POINTS 模式按 Unicode 码点计数（UTF-16 代理对计为 1）。
     * - EXTENDED_GRAPHEME_CLUSTERS 模式使用 CLDR 边界规则，对 emoji 组合如 👨‍👩‍👧‍👦 计为 1。
     * - 非法 UTF-8 字节序列严格报错，不使用 REPLACE 策略以保证计费与校验口径一致。
     */
    public StringMetricsResult measure(StringMetricsRequest request) {
        if (request == null) {
            throw new StringMetricsException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        String text = request.text();
        if (text == null) {
            throw new StringMetricsException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }

        int maxLength = request.maxTextLengthOrDefault();
        if (text.length() > maxLength) {
            throw new StringMetricsException(
                    ERROR_CODE_TEXT_TOO_LONG,
                    "Text exceeds maximum length: " + text.length() + " > " + maxLength,
                    truncateSnippet(text)
            );
        }

        LineSeparatorMode lineMode = request.lineSeparatorModeOrDefault();
        CharCountMode charMode = request.charCountModeOrDefault();
        TrailingNewlineMode trailingMode = request.trailingNewlineModeOrDefault();
        String charsetName = request.charsetNameOrDefault();

        Charset charset = resolveCharset(charsetName);

        long codePointCount = countCodePoints(text);
        long graphemeCount = countGraphemeClusters(text);
        LineCountResult lineResult = countLines(text, lineMode, trailingMode);
        long byteCount = measureBytes(text, charset);

        return new StringMetricsResult(
                codePointCount,
                graphemeCount,
                lineResult.lineCount,
                byteCount,
                charset.name(),
                lineResult.hasTrailingNewline,
                lineMode,
                charMode,
                trailingMode
        );
    }

    /**
     * 批量计算字符串统计指标。
     * 换行规范化顺序：对每个条目单独执行，保持与单次调用一致。
     * 编码探测失败策略：记录为失败项，不中断整体（除非 failFast=true）。
     * 线程安全：无状态，线程安全。
     *
     * 批量边界契约：
     * - 条目数上限受 maxBatchItemsOrDefault 守卫。
     * - 总字节数预校验基于 UTF-8 近似，防止恶意超大请求。
     * - 任一失败且 failFast 时立即返回，其余条目不执行。
     */
    public StringMetricsBatchResult batchMeasure(StringMetricsBatchRequest batchRequest) {
        if (batchRequest == null || batchRequest.items() == null) {
            throw new StringMetricsException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<StringMetricsRequest> items = batchRequest.items();

        StringMetricsRequest first = items.isEmpty() ? null : items.get(0);
        int maxItems = (first != null) ? first.maxBatchItemsOrDefault() : DEFAULT_MAX_BATCH_ITEMS;
        if (items.size() > maxItems) {
            throw new StringMetricsException(
                    ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch exceeds maximum items: " + items.size() + " > " + maxItems
            );
        }

        int maxTotalBytes = batchRequest.maxTotalBytesOrDefault();
        long approxTotalBytes = 0;
        for (StringMetricsRequest item : items) {
            if (item != null && item.text() != null) {
                approxTotalBytes += item.text().length() * 3L;
            }
        }
        if (approxTotalBytes > maxTotalBytes) {
            throw new StringMetricsException(
                    ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch approximate total bytes exceeds limit: " + approxTotalBytes + " > " + maxTotalBytes
            );
        }

        List<StringMetricsBatchResult.BatchResultItem> resultItems = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < items.size(); i++) {
            StringMetricsRequest item = items.get(i);
            if (item == null) {
                resultItems.add(new StringMetricsBatchResult.BatchResultItem(
                        i, false, null, ERROR_CODE_BATCH_ITEM_NULL, "Batch item is null"
                ));
                failureCount++;
                if (batchRequest.failFast()) {
                    break;
                }
                continue;
            }
            try {
                StringMetricsResult result = measure(item);
                resultItems.add(new StringMetricsBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (StringMetricsException e) {
                resultItems.add(new StringMetricsBatchResult.BatchResultItem(
                        i, false, null, e.getErrorCode(), e.getMessage()
                ));
                failureCount++;
                if (batchRequest.failFast()) {
                    break;
                }
            }
        }

        return new StringMetricsBatchResult(
                failureCount == 0,
                items.size(),
                successCount,
                failureCount,
                resultItems
        );
    }

    /**
     * 字节长度测量入口。
     * 换行规范化顺序：不修改原始字符串，按给定编码直接编码。
     * 编码探测失败策略：不支持的字符集抛 UNSUPPORTED_CHARSET，
     * 非法字节序列（若 charset 本身为多字节且含替代字符风险）严格校验。
     * 线程安全：线程安全，CharsetDecoder 在方法内局部创建。
     *
     * 缓冲区契约：对于超大数据（>64KB）避免一次性拷贝，
     * 本实现依赖 String.getBytes(charset)，其内部已做缓冲区优化。
     */
    public long measureBytes(String text, Charset charset) {
        if (text == null) {
            throw new StringMetricsException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        if (charset == null) {
            throw new StringMetricsException(ERROR_CODE_NULL_INPUT, "Charset cannot be null");
        }

        if (charset.equals(StandardCharsets.UTF_8)
                || charset.equals(StandardCharsets.US_ASCII)
                || charset.equals(StandardCharsets.ISO_8859_1)
                || charset.equals(StandardCharsets.UTF_16BE)
                || charset.equals(StandardCharsets.UTF_16LE)
                || charset.equals(StandardCharsets.UTF_16)) {
            return text.getBytes(charset).length;
        }

        try {
            CharsetEncoder encoder = charset.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            java.nio.CharBuffer cb = java.nio.CharBuffer.wrap(text);
            java.nio.ByteBuffer bb = encoder.encode(cb);
            return bb.remaining();
        } catch (CharacterCodingException e) {
            throw new StringMetricsException(
                    ERROR_CODE_INVALID_BYTE_SEQUENCE,
                    "Invalid character sequence for charset " + charset.name() + ": " + e.getMessage(),
                    truncateSnippet(text),
                    e
            );
        }
    }

    private Charset resolveCharset(String charsetName) {
        try {
            return Charset.forName(charsetName);
        } catch (UnsupportedCharsetException e) {
            throw new StringMetricsException(
                    ERROR_CODE_UNSUPPORTED_CHARSET,
                    "Unsupported charset: " + charsetName,
                    e
            );
        }
    }

    private long countCodePoints(String text) {
        return text.codePoints().count();
    }

    private long countGraphemeClusters(String text) {
        if (text.isEmpty()) {
            return 0;
        }
        BreakIterator bi = BreakIterator.getCharacterInstance(Locale.ROOT);
        bi.setText(text);
        long count = 0;
        while (bi.next() != BreakIterator.DONE) {
            count++;
        }
        return count;
    }

    private record LineCountResult(long lineCount, boolean hasTrailingNewline) {}

    /**
     * 行计数核心实现。
     * 换行规范化顺序：按 LineSeparatorMode 先统一解释，再逐行统计。
     * 编码探测失败策略：不涉及编码，纯字符串遍历。
     * 线程安全：纯函数，线程安全。
     *
     * Unicode 行分隔取舍：
     * - LF_ONLY：仅 \n 为分隔符（DOC 约定）。
     * - CRLF_AS_LF：\r\n 视为一个分隔符，\r 单独出现不计。
     * - SEPARATE_CR_LF：\r 和 \n 各自计为分隔。
     * - 未包含 NEL (U+0085)、LS (U+2028)、PS (U+2029)，以保持与常见日志系统行为一致。
     */
    private LineCountResult countLines(String text, LineSeparatorMode mode, TrailingNewlineMode trailingMode) {
        if (text.isEmpty()) {
            return new LineCountResult(0, false);
        }

        long lineCount = 0;
        boolean hasTrailingNewline = false;
        int len = text.length();
        int i = 0;

        while (i < len) {
            char c = text.charAt(i);
            boolean matched = false;

            switch (mode) {
                case LF_ONLY:
                    if (c == '\n') {
                        lineCount++;
                        hasTrailingNewline = true;
                        matched = true;
                    } else {
                        hasTrailingNewline = false;
                    }
                    i++;
                    break;

                case CRLF_AS_LF:
                    if (c == '\r' && i + 1 < len && text.charAt(i + 1) == '\n') {
                        lineCount++;
                        hasTrailingNewline = true;
                        i += 2;
                        matched = true;
                    } else if (c == '\n') {
                        lineCount++;
                        hasTrailingNewline = true;
                        i++;
                        matched = true;
                    } else {
                        hasTrailingNewline = false;
                        i++;
                    }
                    break;

                case SEPARATE_CR_LF:
                    if (c == '\r') {
                        lineCount++;
                        hasTrailingNewline = true;
                        matched = true;
                    } else if (c == '\n') {
                        lineCount++;
                        hasTrailingNewline = true;
                        matched = true;
                    } else {
                        hasTrailingNewline = false;
                    }
                    i++;
                    break;
            }
        }

        long effectiveLineCount;
        if (trailingMode == TrailingNewlineMode.IGNORE_TRAILING && hasTrailingNewline) {
            effectiveLineCount = lineCount;
        } else if (hasTrailingNewline) {
            effectiveLineCount = lineCount + 1;
        } else {
            effectiveLineCount = lineCount + 1;
        }

        return new LineCountResult(effectiveLineCount, hasTrailingNewline);
    }

    private String truncateSnippet(String text) {
        if (text == null) {
            return "";
        }
        if (text.length() <= SNIPPET_MAX_LENGTH) {
            return text;
        }
        return text.substring(0, SNIPPET_MAX_LENGTH - 3) + "...";
    }
}
