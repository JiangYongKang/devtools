package com.devtools.optlock;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 只读版本字段路径配置记录类，线程安全。
 * 固定路径切片：默认 ["version"]，可传入自定义嵌套路径（如 ["data", "meta", "version"]）。
 * 字段路径为只读快照，运行时不可修改。
 *
 * @param versionPath 版本字段路径列表
 */
public record VersionPathConfig(
        List<String> versionPath
) {

    public static final String DEFAULT_VERSION_PATH = "version";
    public static final int DEFAULT_MAX_BATCH_SIZE = 100;
    public static final int MAX_ENTITY_PAYLOAD_SIZE = 1024 * 1024;

    private static final List<String> DEFAULT_VERSION_PATHS = Collections.unmodifiableList(
            Arrays.asList(DEFAULT_VERSION_PATH)
    );

    /**
     * 自定义路径构造方法（通过 record 紧凑构造函数规范化）。
     * 线程安全：构造完成后不可变，路径列表会被复制为不可变快照。
     * 固定路径切片：传入的路径列表会被规范化处理，去除空元素。
     */
    public VersionPathConfig {
        if (versionPath == null || versionPath.isEmpty()) {
            versionPath = DEFAULT_VERSION_PATHS;
        } else {
            List<String> normalized = versionPath.stream()
                    .filter(s -> s != null && !s.isBlank())
                    .toList();
            versionPath = normalized.isEmpty() ? DEFAULT_VERSION_PATHS : 
                    Collections.unmodifiableList(normalized);
        }
    }

    /**
     * 默认构造方法。
     * 线程安全：构造完成后不可变。
     * 固定路径切片：使用默认路径 ["version"]。
     */
    public VersionPathConfig() {
        this(DEFAULT_VERSION_PATHS);
    }

    /**
     * 获取版本字段路径列表。
     * 线程安全：返回只读快照。
     * 固定路径切片：返回不可修改的路径列表。
     *
     * @return 版本字段路径列表
     */
    public List<String> getVersionPath() {
        return versionPath();
    }

    public static int getDefaultMaxBatchSize() {
        return DEFAULT_MAX_BATCH_SIZE;
    }

    public static int getMaxEntityPayloadSize() {
        return MAX_ENTITY_PAYLOAD_SIZE;
    }

    public static List<String> getDefaultPaths() {
        return DEFAULT_VERSION_PATHS;
    }
}
