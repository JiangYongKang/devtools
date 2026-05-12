package com.devtools.sensword;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Service;

@Service
public class SensWordService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_TEXT = "EMPTY_TEXT";
    private static final String ERROR_CODE_TEXT_TOO_LONG = "TEXT_TOO_LONG";
    private static final String ERROR_CODE_INVALID_VERSION = "INVALID_VERSION";
    private static final String ERROR_CODE_INVALID_REPLACE_MODE = "INVALID_REPLACE_MODE";
    private static final String ERROR_CODE_MISSING_REPLACE_CHAR = "MISSING_REPLACE_CHAR";
    private static final String ERROR_CODE_MISSING_TEMPLATE = "MISSING_TEMPLATE";

    private static final SensWordReplaceMode DEFAULT_REPLACE_MODE = SensWordReplaceMode.CHARACTER;
    private static final char DEFAULT_REPLACE_CHAR = '*';
    private static final String DEFAULT_TEMPLATE = "***";

    private static final String DEFAULT_VERSION = "default";

    private final SensWordDictLoader dictLoader;
    private final AtomicReference<SensWordCompiledDict> currentDict;

    public SensWordService() {
        this.dictLoader = SensWordInMemoryDictLoader.builder()
                .words(DEFAULT_VERSION, Collections.emptyList())
                .build();
        this.currentDict = new AtomicReference<>(null);
    }

    public SensWordService(SensWordDictLoader dictLoader) {
        this.dictLoader = dictLoader;
        this.currentDict = new AtomicReference<>(null);
    }

    /**
     * 构建成本：单次 load 取决于词表规模；此处通过 AtomicReference 做简单快照缓存；
     * 增量更新策略：当前版本只支持按请求版本全量加载，不做增量词表合并；
     * 最坏情况扫描复杂度：AC 匹配 O(n + z)，整词/重叠后处理 O(z * log z)。
     * 
     * 线程安全与词表热换读一致性：
     * - 使用 AtomicReference 承载当前字典快照；
     * - 单个请求的 detect/replace 操作在同一快照上完成；
     * - 多线程并发调用互不影响。
     * 
     * 与全角半角或 Unicode 规范化相关的契约：
     * - 本服务不主动做全角半角映射，匹配以词表加载器返回的词项与输入文本原文为准；
     * - 大小写策略通过词表编译阶段的预处理决定；
     * - 命中偏移按代码点序列（UTF-16 字符索引）计算，便于上层与原文对齐。
     */
    public SensWordDetectResult detect(SensWordDetectRequest request) {
        validateDetectRequest(request);
        String text = request.text();
        validateTextNotEmpty(text);
        validateTextLength(text);

        SensWordCompiledDict dict = resolveDict(request.dictVersion());

        List<SensWordHit> rawHits = dict.automaton().match(text);
        List<SensWordHit> filtered = applyMatchMode(rawHits, text, dict.matchMode());
        List<SensWordHit> merged = applyOverlapStrategy(filtered, dict.overlapStrategy());

        return new SensWordDetectResult(
                !merged.isEmpty(),
                dict.version(),
                text.getBytes(StandardCharsets.UTF_8).length,
                merged
        );
    }

    /**
     * 构建成本、增量更新策略、最坏情况扫描复杂度同 detect；
     * 替换阶段额外一次字符串扫描构建结果，时间复杂度仍为 O(n + z)。
     * 
     * 线程安全与词表热换读一致性：
     * - 同 detect，在单个快照上完成匹配与替换。
     */
    public SensWordReplaceResult replace(SensWordReplaceRequest request) {
        validateReplaceRequest(request);
        String text = request.text();
        validateTextNotEmpty(text);
        validateTextLength(text);

        SensWordCompiledDict dict = resolveDict(request.dictVersion());

        List<SensWordHit> rawHits = dict.automaton().match(text);
        List<SensWordHit> filtered = applyMatchMode(rawHits, text, dict.matchMode());
        List<SensWordHit> merged = applyOverlapStrategy(filtered, dict.overlapStrategy());

        SensWordReplaceMode mode = (request.replaceMode() != null) ? request.replaceMode() : DEFAULT_REPLACE_MODE;
        Character replaceChar = (request.replaceChar() != null) ? request.replaceChar() : DEFAULT_REPLACE_CHAR;
        String template = (request.replaceTemplate() != null) ? request.replaceTemplate() : DEFAULT_TEMPLATE;

        String replaced = buildReplacedText(text, merged, mode, replaceChar, template);

        return new SensWordReplaceResult(
                !merged.isEmpty(),
                dict.version(),
                text.getBytes(StandardCharsets.UTF_8).length,
                text,
                replaced,
                merged
        );
    }

    private void validateDetectRequest(SensWordDetectRequest request) {
        if (request == null) {
            throw new SensWordException(ERROR_CODE_NULL_INPUT, "请求对象不能为空");
        }
    }

    private void validateReplaceRequest(SensWordReplaceRequest request) {
        if (request == null) {
            throw new SensWordException(ERROR_CODE_NULL_INPUT, "请求对象不能为空");
        }
        SensWordReplaceMode mode = (request.replaceMode() != null) ? request.replaceMode() : DEFAULT_REPLACE_MODE;
        if (mode == SensWordReplaceMode.CHARACTER && request.replaceChar() == null) {
            // 默认字符已在 replace 方法中兜底，此处不强制要求
        }
        if (mode == SensWordReplaceMode.TEMPLATE && (request.replaceTemplate() == null || request.replaceTemplate().isEmpty())) {
            // 默认模板已兜底，此处不强制
        }
    }

    private void validateTextNotEmpty(String text) {
        if (text == null) {
            throw new SensWordException(ERROR_CODE_NULL_INPUT, "文本不能为空");
        }
        if (text.isEmpty()) {
            throw new SensWordException(ERROR_CODE_EMPTY_TEXT, "文本不能为空");
        }
    }

    private void validateTextLength(String text) {
        int byteLen = text.getBytes(StandardCharsets.UTF_8).length;
        if (byteLen > dictLoader.maxTextByteLength()) {
            throw new SensWordException(ERROR_CODE_TEXT_TOO_LONG,
                    "文本字节长度超过上限: " + byteLen + " > " + dictLoader.maxTextByteLength());
        }
    }

    private SensWordCompiledDict resolveDict(String version) {
        String v = (version == null || version.isBlank()) ? DEFAULT_VERSION : version;
        SensWordCompiledDict existing = currentDict.get();
        if (existing != null && v.equals(existing.version())) {
            return existing;
        }
        SensWordCompiledDict loaded = dictLoader.load(v);
        currentDict.set(loaded);
        return loaded;
    }

    private List<SensWordHit> applyMatchMode(List<SensWordHit> rawHits, String text, SensWordMatchMode matchMode) {
        if (matchMode == SensWordMatchMode.SUBSTRING) {
            return new ArrayList<>(rawHits);
        }
        List<SensWordHit> result = new ArrayList<>();
        for (SensWordHit hit : rawHits) {
            if (isWholeWord(text, hit.startIndex(), hit.endIndex())) {
                result.add(hit);
            }
        }
        return result;
    }

    private boolean isWholeWord(String text, int start, int end) {
        boolean leftOk = start == 0 || !isWordChar(text.charAt(start - 1));
        boolean rightOk = end == text.length() || !isWordChar(text.charAt(end));
        return leftOk && rightOk;
    }

    private boolean isWordChar(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '_';
    }

    private List<SensWordHit> applyOverlapStrategy(List<SensWordHit> hits, SensWordOverlapStrategy strategy) {
        if (strategy == SensWordOverlapStrategy.ALL) {
            return new ArrayList<>(hits);
        }
        List<SensWordHit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparingInt(SensWordHit::startIndex)
                .thenComparingInt(h -> -(h.endIndex() - h.startIndex())));
        List<SensWordHit> merged = new ArrayList<>();
        for (SensWordHit hit : sorted) {
            if (merged.isEmpty()) {
                merged.add(hit);
                continue;
            }
            SensWordHit last = merged.get(merged.size() - 1);
            if (hit.startIndex() >= last.endIndex()) {
                merged.add(hit);
            }
        }
        return merged;
    }

    private String buildReplacedText(String text, List<SensWordHit> hits, SensWordReplaceMode mode, Character replaceChar, String template) {
        if (hits.isEmpty()) {
            return text;
        }
        List<SensWordHit> sorted = new ArrayList<>(hits);
        sorted.sort(Comparator.comparingInt(SensWordHit::startIndex));
        StringBuilder sb = new StringBuilder();
        int cursor = 0;
        for (SensWordHit hit : sorted) {
            sb.append(text, cursor, hit.startIndex());
            int len = hit.endIndex() - hit.startIndex();
            if (mode == SensWordReplaceMode.CHARACTER) {
                char c = (replaceChar != null) ? replaceChar : DEFAULT_REPLACE_CHAR;
                sb.append(String.valueOf(c).repeat(len));
            } else {
                String t = (template != null && !template.isEmpty()) ? template : DEFAULT_TEMPLATE;
                sb.append(t);
            }
            cursor = hit.endIndex();
        }
        sb.append(text, cursor, text.length());
        return sb.toString();
    }
}
