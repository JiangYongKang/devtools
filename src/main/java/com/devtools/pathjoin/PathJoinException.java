package com.devtools.pathjoin;

public class PathJoinException extends RuntimeException {

    private final String errorCode;
    private final String snippet;
    private final Integer segmentIndex;

    /**
     * 路径拼接异常。
     * 
     * 绝对片段覆盖顺序：与错误发生位置相关，不影响覆盖策略本身；
     * 编码往返边界：错误发生时不进行任何编码转换，保留原始片段用于 snippet；
     * 最坏情况片段数线性上界：异常创建与片段数无关，恒定开销。
     * 
     * 线程安全：无状态，异常对象本身不可变；
     * 是否分配临时缓冲：snippet 截断时可能分配 StringBuilder，最长 63 字符。
     * 
     * @param errorCode 错误码
     * @param message 错误消息
     */
    public PathJoinException(String errorCode, String message) {
        this(errorCode, message, null, null);
    }

    /**
     * 路径拼接异常（带 snippet 信息）。
     * 
     * 绝对片段覆盖顺序：不影响；
     * 编码往返边界：snippet 取自原始输入片段，不做编码转换；
     * 最坏情况片段数线性上界：恒定开销。
     * 
     * 线程安全：无状态；
     * 是否分配临时缓冲：snippet 截断时可能分配 StringBuilder。
     */
    public PathJoinException(String errorCode, String message, String snippet) {
        this(errorCode, message, snippet, null);
    }

    /**
     * 路径拼接异常（带片段信息）。
     * 
     * 绝对片段覆盖顺序：segmentIndex 指向触发错误的片段位置；
     * 编码往返边界：snippet 取自原始输入片段，不做编码转换；
     * 最坏情况片段数线性上界：与 segmentIndex 无关，恒定开销。
     * 
     * 线程安全：无状态；
     * 是否分配临时缓冲：snippet 截断时可能分配 StringBuilder。
     */
    public PathJoinException(String errorCode, String message, String snippet, Integer segmentIndex) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = truncateSnippet(snippet);
        this.segmentIndex = segmentIndex;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getSnippet() {
        return snippet;
    }

    public Integer getSegmentIndex() {
        return segmentIndex;
    }

    private String truncateSnippet(String input) {
        if (input == null) {
            return "";
        }
        if (input.length() <= 60) {
            return input;
        }
        return input.substring(0, 57) + "...";
    }
}
