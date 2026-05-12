package com.devtools.sensword;

import java.util.List;

public interface SensWordDictLoader {

    /**
     * 构建成本：取决于数据源网络或磁盘 I/O，非 CPU 密集；
     * 增量更新策略：通过 version 识别不同快照，由调用方决定是否热替换；
     * 最坏情况扫描复杂度：加载过程 O(total_chars)，取决于词表总字符数。
     * 
     * 线程安全与词表热换读一致性：
     * - 加载器本身不维护可变状态；
     * - 加载结果通过不可变快照（CompiledDict）承载；
     * - 热换时通过 volatile 引用或原子引用切换快照；
     * - 读操作始终在单个快照上完成，不会出现半旧半新词表。
     * 
     * 与全角半角或 Unicode 规范化相关的契约：
     * - 本接口不负责归一化，归一化由上层服务层统一执行；
     * - 返回的词项应与服务层归一化口径一致（如已小写化、半角化）；
     * - 畸形词项（空串、空白、仅控制字符）不得静默忽略，加载失败需抛出异常。
     */
    SensWordCompiledDict load(String version);

    /**
     * 声明词表上界，与 DOC 及错误语义保持一致。
     */
    default int maxWordCount() {
        return 10000;
    }

    /**
     * 文本字节长度上界，与 DOC 及错误语义保持一致。
     */
    default int maxTextByteLength() {
        return 64 * 1024;
    }
}
