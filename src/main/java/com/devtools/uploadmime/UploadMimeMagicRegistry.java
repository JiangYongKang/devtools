package com.devtools.uploadmime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

/**
 * 上传文件魔数表注册中心。
 * 
 * 契约：
 * - 魔数表只读内嵌，加载后冻结，不可修改
 * - 相同字节头切片与策略版本下判定结果确定
 * - 魔数优先，声明不可信，冲突显式报告
 * 
 * 线程安全与只读快照：
 * - 所有内部 Map 加载完成后不可变
 * - 无状态，多线程并发查询安全
 * - 魔数表版本为静态常量，不可运行时变更
 */
public final class UploadMimeMagicRegistry {

    /**
     * 魔数表版本。
     * 便于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    private static final String MAGIC_TABLE_VERSION = "2024.01";

    /**
     * 魔数探测所需最小头切片长度。
     * 小于此长度无法进行有效魔数匹配
     * 最坏情况复杂度：O(1)
     */
    private static final int MIN_HEADER_LENGTH = 4;

    /**
     * 魔数表：魔数字节序列 -> MIME 类型列表。
     * 按魔数长度降序排列，优先匹配更长的魔数
     * 线程安全：静态初始化后冻结
     */
    private static final List<MagicEntry> MAGIC_TABLE;

    /**
     * MIME -> 扩展名映射。
     * 用于验证声明扩展名与类型一致性
     * 线程安全：静态初始化后冻结
     */
    private static final Map<String, String[]> MIME_TO_EXTENSIONS;

    /**
     * 扩展名 -> MIME 映射。
     * 用于扩展名校验
     * 线程安全：静态初始化后冻结
     */
    private static final Map<String, String[]> EXTENSION_TO_MIMES;

    /**
     * 允许的扩展名集合。
     * 白名单校验用
     * 线程安全：静态初始化后冻结
     */
    private static final Set<String> ALLOWED_EXTENSIONS;

    /**
     * 允许的 MIME 类型集合。
     * 白名单校验用
     * 线程安全：静态初始化后冻结
     */
    private static final Set<String> ALLOWED_MIME_TYPES;

    /**
     * 魔数条目。
     * 不可变，用于常量时间前缀比较
     */
    private record MagicEntry(
            byte[] magic,
            String mimeType,
            String description
    ) {
    }

    static {
        List<MagicEntry> entries = new ArrayList<>();
        Map<String, List<String>> mimeToExt = new HashMap<>();
        Map<String, List<String>> extToMime = new HashMap<>();

        addMagic(entries, mimeToExt, extToMime, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}, "image/png", "png");
        addMagic(entries, mimeToExt, extToMime, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "image/jpeg", "jpg", "jpeg");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x47, 0x49, 0x46, 0x38}, "image/gif", "gif");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x52, 0x49, 0x46, 0x46}, "image/webp", "webp");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x42, 0x4D}, "image/bmp", "bmp");

        addMagic(entries, mimeToExt, extToMime, new byte[]{0x25, 0x50, 0x44, 0x46}, "application/pdf", "pdf");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x50, 0x4B, 0x03, 0x04}, "application/zip", "zip", "docx", "xlsx", "pptx");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x1F, (byte) 0x8B, 0x08}, "application/gzip", "gz", "tgz");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x37, 0x7A, (byte) 0xBC, (byte) 0xAF, 0x27, 0x1C}, "application/x-7z-compressed", "7z");

        addMagic(entries, mimeToExt, extToMime, new byte[]{0x49, 0x44, 0x33}, "audio/mpeg", "mp3");
        addMagic(entries, mimeToExt, extToMime, new byte[]{(byte) 0xFF, (byte) 0xFB}, "audio/mpeg", "mp3");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x52, 0x49, 0x46, 0x46}, "audio/wav", "wav");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x4F, 0x67, 0x67, 0x53}, "audio/ogg", "ogg", "oga");

        addMagic(entries, mimeToExt, extToMime, new byte[]{0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70}, "video/mp4", "mp4", "m4v");
        addMagic(entries, mimeToExt, extToMime, new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3}, "video/webm", "webm");

        entries.sort((a, b) -> Integer.compare(b.magic.length, a.magic.length));
        MAGIC_TABLE = Collections.unmodifiableList(entries);

        Map<String, String[]> mimeToExtArr = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : mimeToExt.entrySet()) {
            List<String> sorted = new ArrayList<>(entry.getValue());
            Collections.sort(sorted);
            mimeToExtArr.put(entry.getKey(), sorted.toArray(new String[0]));
        }
        MIME_TO_EXTENSIONS = Collections.unmodifiableMap(mimeToExtArr);

        Map<String, String[]> extToMimeArr = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : extToMime.entrySet()) {
            List<String> sorted = new ArrayList<>(entry.getValue());
            Collections.sort(sorted);
            extToMimeArr.put(entry.getKey(), sorted.toArray(new String[0]));
        }
        EXTENSION_TO_MIMES = Collections.unmodifiableMap(extToMimeArr);

        Set<String> allowedExt = new HashSet<>();
        allowedExt.addAll(extToMime.keySet());
        ALLOWED_EXTENSIONS = Collections.unmodifiableSet(allowedExt);

        Set<String> allowedMime = new HashSet<>();
        allowedMime.addAll(mimeToExt.keySet());
        ALLOWED_MIME_TYPES = Collections.unmodifiableSet(allowedMime);
    }

    /**
     * 添加魔数映射。
     * 静态初始化阶段调用，不影响运行时
     * 最坏情况复杂度：O(1)
     */
    private static void addMagic(
            List<MagicEntry> entries,
            Map<String, List<String>> mimeToExt,
            Map<String, List<String>> extToMime,
            byte[] magic,
            String mimeType,
            String... extensions
    ) {
        entries.add(new MagicEntry(magic, mimeType, mimeType));

        mimeToExt.computeIfAbsent(mimeType, k -> new ArrayList<>());
        for (String ext : extensions) {
            String extLower = ext.toLowerCase(Locale.ROOT);
            mimeToExt.get(mimeType).add(extLower);
            extToMime.computeIfAbsent(extLower, k -> new ArrayList<>()).add(mimeType);
        }
    }

    private UploadMimeMagicRegistry() {
    }

    /**
     * 按字节头探测 MIME 类型。
     * 魔数优先，最长前缀匹配，相同魔数表版本下结果确定
     * 头切片长度假设：headerBytes 长度至少为 4 字节
     * 最坏情况复杂度：O(M)，M 为魔数表条目数，约 15 条，近似常量时间
     * 
     * @param headerBytes 文件头字节切片
     * @return 探测到的 MIME 类型，未匹配返回 null
     */
    public static String detectMimeType(byte[] headerBytes) {
        if (headerBytes == null || headerBytes.length < MIN_HEADER_LENGTH) {
            return null;
        }

        for (MagicEntry entry : MAGIC_TABLE) {
            if (matchesMagic(headerBytes, entry.magic)) {
                return entry.mimeType;
            }
        }
        return null;
    }

    /**
     * 魔数前缀匹配。
     * 按字节逐个比较，短路返回
     * 头切片长度假设：header 长度 >= magic 长度
     * 最坏情况复杂度：O(L)，L 为魔数字节长度（最多 8 字节，常量时间）
     */
    private static boolean matchesMagic(byte[] header, byte[] magic) {
        if (header.length < magic.length) {
            return false;
        }
        for (int i = 0; i < magic.length; i++) {
            if (header[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 获取扩展名对应的 MIME 类型列表。
     * 扩展名大小写不敏感，自动规范化
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static String[] getMimeTypesByExtension(String extension) {
        if (extension == null) {
            return null;
        }
        String normalized = normalizeExtension(extension);
        if (normalized == null) {
            return null;
        }
        return EXTENSION_TO_MIMES.get(normalized);
    }

    /**
     * 获取 MIME 类型对应的扩展名列表。
     * 用于验证声明一致性
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static String[] getExtensionsByMimeType(String mimeType) {
        if (mimeType == null) {
            return null;
        }
        String normalized = normalizeMimeType(mimeType);
        if (normalized == null) {
            return null;
        }
        return MIME_TO_EXTENSIONS.get(normalized);
    }

    /**
     * 检查扩展名是否在白名单中。
     * 大小写不敏感
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static boolean isExtensionAllowed(String extension) {
        if (extension == null) {
            return false;
        }
        String normalized = normalizeExtension(extension);
        if (normalized == null) {
            return false;
        }
        return ALLOWED_EXTENSIONS.contains(normalized);
    }

    /**
     * 检查 MIME 类型是否在白名单中。
     * 大小写不敏感，参数部分自动剥离
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static boolean isMimeTypeAllowed(String mimeType) {
        if (mimeType == null) {
            return false;
        }
        String normalized = normalizeMimeType(mimeType);
        if (normalized == null) {
            return false;
        }
        return ALLOWED_MIME_TYPES.contains(normalized);
    }

    /**
     * 规范化扩展名。
     * 去除前导点，转小写
     * 最坏情况复杂度：O(N)，N 为字符串长度
     */
    public static String normalizeExtension(String extension) {
        if (extension == null) {
            return null;
        }
        String trimmed = extension.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith(".")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /**
     * 规范化 MIME 类型。
     * 去除参数部分，转小写
     * 最坏情况复杂度：O(N)，N 为字符串长度
     */
    public static String normalizeMimeType(String mimeType) {
        if (mimeType == null) {
            return null;
        }
        String trimmed = mimeType.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int semicolon = trimmed.indexOf(';');
        if (semicolon >= 0) {
            trimmed = trimmed.substring(0, semicolon).trim();
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /**
     * 从文件名提取扩展名。
     * 查找最后一个点号之后的部分
     * 最坏情况复杂度：O(N)，N 为文件名长度
     */
    public static String extractExtension(String filename) {
        if (filename == null) {
            return null;
        }
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return null;
        }
        return filename.substring(lastDot + 1);
    }

    /**
     * 获取魔数表版本。
     * 便于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    public static String getMagicTableVersion() {
        return MAGIC_TABLE_VERSION;
    }

    /**
     * 获取允许的扩展名集合。
     * 只读快照，不可修改
     * 最坏情况复杂度：O(1)
     */
    public static Set<String> getAllowedExtensions() {
        return ALLOWED_EXTENSIONS;
    }

    /**
     * 获取允许的 MIME 类型集合。
     * 只读快照，不可修改
     * 最坏情况复杂度：O(1)
     */
    public static Set<String> getAllowedMimeTypes() {
        return ALLOWED_MIME_TYPES;
    }

    /**
     * 验证 MIME 类型与扩展名是否一致。
     * 用于冲突仲裁
     * 最坏情况复杂度：O(K)，K 为扩展名候选列表长度，通常 1-3
     */
    public static boolean areMimeAndExtensionConsistent(String mimeType, String extension) {
        String normalizedMime = normalizeMimeType(mimeType);
        String normalizedExt = normalizeExtension(extension);

        if (normalizedMime == null || normalizedExt == null) {
            return false;
        }

        String[] extCandidates = getExtensionsByMimeType(normalizedMime);
        if (extCandidates != null) {
            for (String ext : extCandidates) {
                if (normalizedExt.equals(ext)) {
                    return true;
                }
            }
        }

        String[] mimeCandidates = getMimeTypesByExtension(normalizedExt);
        if (mimeCandidates != null) {
            for (String mime : mimeCandidates) {
                if (normalizedMime.equals(mime)) {
                    return true;
                }
            }
        }

        return false;
    }
}
