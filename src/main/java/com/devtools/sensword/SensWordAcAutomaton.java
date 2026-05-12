package com.devtools.sensword;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

public class SensWordAcAutomaton {

    private static final String ERROR_CODE_INVALID_WORD = "INVALID_WORD";
    private static final String ERROR_CODE_WORD_COUNT_EXCEEDED = "WORD_COUNT_EXCEEDED";

    private final AcNode root;

    private SensWordAcAutomaton(AcNode root) {
        this.root = root;
    }

    /**
     * 构建成本：O(total_chars)，其中 total_chars 为所有词项字符总数；
     * 增量更新策略：不支持增量编译，必须全量重建，由调用方通过版本号切换快照；
     * 最坏情况扫描复杂度：BFS 构建失败链路 O(total_nodes)，与词项总字符数同阶。
     * 
     * 线程安全与词表热换读一致性：
     * - 编译产物（本对象）为不可变结构；
     * - 多线程可安全共享同一实例进行只读匹配；
     * - 热换时替换外层引用即可，正在执行的匹配不会感知版本切换。
     * 
     * 与全角半角或 Unicode 规范化相关的契约：
     * - 输入 words 必须已按服务层约定完成归一化（如半角化、小写化）；
     * - 本引擎不进行二次归一化，以保证匹配偏移与原文一致；
     * - 畸形词项（空串、空白）不允许静默忽略，将抛出异常。
     */
    public static SensWordAcAutomaton compile(List<String> words, int maxWordCount) {
        if (words == null || words.isEmpty()) {
            return new SensWordAcAutomaton(new AcNode());
        }
        if (words.size() > maxWordCount) {
            throw new SensWordException(ERROR_CODE_WORD_COUNT_EXCEEDED,
                    "词表条数超过上限: " + words.size() + " > " + maxWordCount);
        }
        AcNode root = new AcNode();
        for (String word : words) {
            if (word == null || word.isEmpty()) {
                throw new SensWordException(ERROR_CODE_INVALID_WORD, "词表包含空项");
            }
            if (word.isBlank()) {
                throw new SensWordException(ERROR_CODE_INVALID_WORD, "词表包含空白项");
            }
            insertWord(root, word);
        }
        buildFailureLinks(root);
        return new SensWordAcAutomaton(root);
    }

    private static void insertWord(AcNode root, String word) {
        AcNode current = root;
        for (int i = 0; i < word.length(); i++) {
            char ch = word.charAt(i);
            current = current.children.computeIfAbsent(ch, k -> new AcNode());
        }
        current.outputs.add(word);
    }

    private static void buildFailureLinks(AcNode root) {
        Queue<AcNode> queue = new LinkedList<>();
        for (AcNode child : root.children.values()) {
            child.fail = root;
            queue.add(child);
        }
        while (!queue.isEmpty()) {
            AcNode current = queue.poll();
            for (Map.Entry<Character, AcNode> entry : current.children.entrySet()) {
                char ch = entry.getKey();
                AcNode child = entry.getValue();
                AcNode failNode = current.fail;
                while (failNode != null && !failNode.children.containsKey(ch)) {
                    failNode = failNode.fail;
                }
                child.fail = (failNode == null) ? root : failNode.children.get(ch);
                child.outputs.addAll(child.fail.outputs);
                queue.add(child);
            }
        }
    }

    /**
     * 构建成本：编译阶段已完成，匹配阶段为纯运行时扫描；
     * 增量更新策略：匹配过程不修改结构，不涉及增量更新；
     * 最坏情况扫描复杂度：O(n + z)，其中 n 为文本长度，z 为命中数。
     * 
     * 线程安全与词表热换读一致性：
     * - 本方法为只读操作，无共享可变状态；
     * - 可被多个线程并发调用。
     */
    public List<SensWordHit> match(String text) {
        List<SensWordHit> hits = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return hits;
        }
        AcNode current = root;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            while (current != root && !current.children.containsKey(ch)) {
                current = current.fail;
            }
            if (current.children.containsKey(ch)) {
                current = current.children.get(ch);
            } else {
                current = root;
            }
            for (String output : current.outputs) {
                int start = i - output.length() + 1;
                hits.add(new SensWordHit(start, i + 1, text.substring(start, i + 1), output));
            }
        }
        return hits;
    }

    private static class AcNode {
        final Map<Character, AcNode> children = new HashMap<>();
        AcNode fail = null;
        final List<String> outputs = new ArrayList<>();
    }
}
