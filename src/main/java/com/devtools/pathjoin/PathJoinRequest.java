package com.devtools.pathjoin;

import java.util.List;

public record PathJoinRequest(
        List<String> segments,
        PathMode mode,
        Boolean allowAbsoluteOverride,
        Boolean rejectDotDot,
        Boolean preserveTrailingSlash,
        EncodingPolicy encodingPolicy,
        Integer maxSegments,
        Integer maxTotalLength
) {

    public static final int DEFAULT_MAX_SEGMENTS = 50;
    public static final int DEFAULT_MAX_TOTAL_LENGTH = 2048;

    /**
     * 路径拼接请求。
     * 
     * 绝对片段覆盖顺序：allowAbsoluteOverride 决定最后一个绝对片段是否覆盖之前的路径；
     * 编码往返边界：encodingPolicy 决定百分号编码的处理方式；
     * 最坏情况片段数线性上界：maxSegments 或 DEFAULT_MAX_SEGMENTS 决定。
     * 
     * 双斜杠折叠与空片段：由服务层统一处理，Request 仅承载原始输入；
     * 线程安全：Record 类型不可变，天然线程安全；
     * 是否分配临时缓冲：创建时不分配额外缓冲，仅持有引用。
     */
    public PathJoinRequest(List<String> segments) {
        this(segments, null, null, null, null, null, null, null);
    }

    public PathMode modeOrDefault() {
        return mode != null ? mode : PathMode.URL;
    }

    public boolean allowAbsoluteOverrideOrDefault() {
        return allowAbsoluteOverride != null ? allowAbsoluteOverride : true;
    }

    public boolean rejectDotDotOrDefault() {
        return rejectDotDot != null ? rejectDotDot : true;
    }

    public boolean preserveTrailingSlashOrDefault() {
        return preserveTrailingSlash != null ? preserveTrailingSlash : false;
    }

    public EncodingPolicy encodingPolicyOrDefault() {
        return encodingPolicy != null ? encodingPolicy : EncodingPolicy.PRESERVE;
    }

    public int maxSegmentsOrDefault() {
        return maxSegments != null ? maxSegments : DEFAULT_MAX_SEGMENTS;
    }

    public int maxTotalLengthOrDefault() {
        return maxTotalLength != null ? maxTotalLength : DEFAULT_MAX_TOTAL_LENGTH;
    }
}
