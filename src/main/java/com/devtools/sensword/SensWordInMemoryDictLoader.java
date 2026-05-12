package com.devtools.sensword;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SensWordInMemoryDictLoader implements SensWordDictLoader {

    private static final String ERROR_CODE_DICT_NOT_FOUND = "DICT_NOT_FOUND";

    private final Map<String, List<String>> versionedWords;
    private final SensWordCasePolicy casePolicy;
    private final SensWordMatchMode matchMode;
    private final SensWordOverlapStrategy overlapStrategy;
    private final int maxWordCount;
    private final int maxTextByteLength;

    public SensWordInMemoryDictLoader(
            Map<String, List<String>> versionedWords,
            SensWordCasePolicy casePolicy,
            SensWordMatchMode matchMode,
            SensWordOverlapStrategy overlapStrategy,
            int maxWordCount,
            int maxTextByteLength
    ) {
        this.versionedWords = new ConcurrentHashMap<>();
        for (Map.Entry<String, List<String>> entry : versionedWords.entrySet()) {
            this.versionedWords.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        this.casePolicy = casePolicy;
        this.matchMode = matchMode;
        this.overlapStrategy = overlapStrategy;
        this.maxWordCount = maxWordCount;
        this.maxTextByteLength = maxTextByteLength;
    }

    /**
     * 构建成本：O(total_chars) 用于 AC 自动机构建；
     * 增量更新策略：本实现不支持运行时增量，通过版本号切换快照；
     * 最坏情况扫描复杂度：O(total_chars)，与词表总字符数同阶。
     * 
     * 线程安全与词表热换读一致性：
     * - 本加载器内部只读，构造时完成不可变快照写入；
     * - 多线程 load 返回不同版本互不影响；
     * - 与全角半角或 Unicode 规范化相关的契约：
     *   - 返回的 words 保持调用方传入为准；
     *   - 畸形词项由 SensWordAcAutomaton 在编译阶段校验。
     */
    @Override
    public SensWordCompiledDict load(String version) {
        if (version == null || version.isBlank()) {
            throw new SensWordException(ERROR_CODE_DICT_NOT_FOUND, "词表版本不能为空");
        }
        List<String> words = versionedWords.get(version);
        if (words == null) {
            throw new SensWordException(ERROR_CODE_DICT_NOT_FOUND, "词表版本不可用: " + version);
        }
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(words, maxWordCount);
        return new SensWordCompiledDict(
                version,
                casePolicy,
                matchMode,
                overlapStrategy,
                words,
                automaton
        );
    }

    @Override
    public int maxWordCount() {
        return maxWordCount;
    }

    @Override
    public int maxTextByteLength() {
        return maxTextByteLength;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private final Map<String, List<String>> versionedWords = new HashMap<>();
        private SensWordCasePolicy casePolicy = SensWordCasePolicy.INSENSITIVE_LOWER;
        private SensWordMatchMode matchMode = SensWordMatchMode.SUBSTRING;
        private SensWordOverlapStrategy overlapStrategy = SensWordOverlapStrategy.MERGE_LONGEST;
        private int maxWordCount = 10000;
        private int maxTextByteLength = 64 * 1024;

        public Builder words(String version, List<String> words) {
            versionedWords.put(version, words);
            return this;
        }

        public Builder casePolicy(SensWordCasePolicy casePolicy) {
            this.casePolicy = casePolicy;
            return this;
        }

        public Builder matchMode(SensWordMatchMode matchMode) {
            this.matchMode = matchMode;
            return this;
        }

        public Builder overlapStrategy(SensWordOverlapStrategy overlapStrategy) {
            this.overlapStrategy = overlapStrategy;
            return this;
        }

        public Builder maxWordCount(int maxWordCount) {
            this.maxWordCount = maxWordCount;
            return this;
        }

        public Builder maxTextByteLength(int maxTextByteLength) {
            this.maxTextByteLength = maxTextByteLength;
            return this;
        }

        public SensWordInMemoryDictLoader build() {
            return new SensWordInMemoryDictLoader(
                    versionedWords,
                    casePolicy,
                    matchMode,
                    overlapStrategy,
                    maxWordCount,
                    maxTextByteLength
            );
        }
    }
}
