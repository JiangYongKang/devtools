package com.devtools.mimehint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * MIME 类型与扩展名映射表注册中心。
 * 
 * 契约：
 * - 映射表只读内嵌，加载后冻结，不可修改
 * - 扩展名字典序排序确保多候选结果确定
 * - 版本号固定，便于多实例对齐回归
 * 
 * 线程安全与只读假设：
 * - 所有内部 Map 加载完成后不可变
 * - 无状态，多线程并发查询安全
 * - 表版本为静态常量，不可运行时变更
 * 
 * 已知限制：
 * - 表覆盖常见文件类型，非完整 IANA 数据库
 * - 更新节奏与 IANA 注册库不同步，存在已知遗漏风险
 */
public final class MimeTypeRegistry {

    private static final String TABLE_VERSION = "1.0.0";

    private static final int MAX_KEY_COUNT = 200;
    private static final int MAX_KEY_LENGTH = 256;

    private static final Map<String, String[]> EXTENSION_TO_MIME_PRIMARY;
    private static final Map<String, String[]> EXTENSION_TO_MIME_ALL;
    private static final Map<String, String[]> MIME_TO_EXTENSION_PRIMARY;
    private static final Map<String, String[]> MIME_TO_EXTENSION_ALL;
    private static final Map<String, String> MIME_NORMALIZED;

    static {
        Map<String, List<String>> extToMime = new HashMap<>();
        Map<String, List<String>> mimeToExt = new HashMap<>();
        Map<String, String> mimeNormalized = new HashMap<>();

        addMapping(extToMime, mimeToExt, mimeNormalized, "html", "text/html");
        addMapping(extToMime, mimeToExt, mimeNormalized, "htm", "text/html");
        addMapping(extToMime, mimeToExt, mimeNormalized, "css", "text/css");
        addMapping(extToMime, mimeToExt, mimeNormalized, "js", "text/javascript");
        addMapping(extToMime, mimeToExt, mimeNormalized, "mjs", "text/javascript");
        addMapping(extToMime, mimeToExt, mimeNormalized, "json", "application/json");
        addMapping(extToMime, mimeToExt, mimeNormalized, "jsonld", "application/ld+json");
        addMapping(extToMime, mimeToExt, mimeNormalized, "xml", "application/xml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "xsl", "application/xml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "rss", "application/rss+xml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "atom", "application/atom+xml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "txt", "text/plain");
        addMapping(extToMime, mimeToExt, mimeNormalized, "log", "text/plain");
        addMapping(extToMime, mimeToExt, mimeNormalized, "md", "text/markdown");
        addMapping(extToMime, mimeToExt, mimeNormalized, "markdown", "text/markdown");
        addMapping(extToMime, mimeToExt, mimeNormalized, "yaml", "application/x-yaml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "yml", "application/x-yaml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ini", "text/plain");
        addMapping(extToMime, mimeToExt, mimeNormalized, "properties", "text/x-java-properties");
        addMapping(extToMime, mimeToExt, mimeNormalized, "csv", "text/csv");
        addMapping(extToMime, mimeToExt, mimeNormalized, "tsv", "text/tab-separated-values");

        addMapping(extToMime, mimeToExt, mimeNormalized, "gif", "image/gif");
        addMapping(extToMime, mimeToExt, mimeNormalized, "jpg", "image/jpeg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "jpg", "image/pjpeg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "jpeg", "image/jpeg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "png", "image/png");
        addMapping(extToMime, mimeToExt, mimeNormalized, "svg", "image/svg+xml");
        addMapping(extToMime, mimeToExt, mimeNormalized, "webp", "image/webp");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ico", "image/x-icon");
        addMapping(extToMime, mimeToExt, mimeNormalized, "bmp", "image/bmp");
        addMapping(extToMime, mimeToExt, mimeNormalized, "tif", "image/tiff");
        addMapping(extToMime, mimeToExt, mimeNormalized, "tiff", "image/tiff");
        addMapping(extToMime, mimeToExt, mimeNormalized, "avif", "image/avif");
        addMapping(extToMime, mimeToExt, mimeNormalized, "heic", "image/heic");
        addMapping(extToMime, mimeToExt, mimeNormalized, "heif", "image/heif");

        addMapping(extToMime, mimeToExt, mimeNormalized, "mp3", "audio/mpeg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "wav", "audio/wav");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ogg", "audio/ogg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "oga", "audio/ogg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "m4a", "audio/mp4");
        addMapping(extToMime, mimeToExt, mimeNormalized, "aac", "audio/aac");
        addMapping(extToMime, mimeToExt, mimeNormalized, "flac", "audio/flac");
        addMapping(extToMime, mimeToExt, mimeNormalized, "opus", "audio/opus");
        addMapping(extToMime, mimeToExt, mimeNormalized, "weba", "audio/webm");

        addMapping(extToMime, mimeToExt, mimeNormalized, "mp4", "video/mp4");
        addMapping(extToMime, mimeToExt, mimeNormalized, "webm", "video/webm");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ogv", "video/ogg");
        addMapping(extToMime, mimeToExt, mimeNormalized, "avi", "video/x-msvideo");
        addMapping(extToMime, mimeToExt, mimeNormalized, "mov", "video/quicktime");
        addMapping(extToMime, mimeToExt, mimeNormalized, "wmv", "video/x-ms-wmv");
        addMapping(extToMime, mimeToExt, mimeNormalized, "flv", "video/x-flv");
        addMapping(extToMime, mimeToExt, mimeNormalized, "mkv", "video/x-matroska");

        addMapping(extToMime, mimeToExt, mimeNormalized, "pdf", "application/pdf");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ps", "application/postscript");
        addMapping(extToMime, mimeToExt, mimeNormalized, "eps", "application/postscript");

        addMapping(extToMime, mimeToExt, mimeNormalized, "zip", "application/zip");
        addMapping(extToMime, mimeToExt, mimeNormalized, "7z", "application/x-7z-compressed");
        addMapping(extToMime, mimeToExt, mimeNormalized, "tar", "application/x-tar");
        addMapping(extToMime, mimeToExt, mimeNormalized, "gz", "application/gzip");
        addMapping(extToMime, mimeToExt, mimeNormalized, "bz2", "application/x-bzip2");
        addMapping(extToMime, mimeToExt, mimeNormalized, "xz", "application/x-xz");
        addMapping(extToMime, mimeToExt, mimeNormalized, "rar", "application/vnd.rar");

        addMapping(extToMime, mimeToExt, mimeNormalized, "doc", "application/msword");
        addMapping(extToMime, mimeToExt, mimeNormalized, "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        addMapping(extToMime, mimeToExt, mimeNormalized, "xls", "application/vnd.ms-excel");
        addMapping(extToMime, mimeToExt, mimeNormalized, "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ppt", "application/vnd.ms-powerpoint");
        addMapping(extToMime, mimeToExt, mimeNormalized, "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation");

        addMapping(extToMime, mimeToExt, mimeNormalized, "otf", "font/otf");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ttf", "font/ttf");
        addMapping(extToMime, mimeToExt, mimeNormalized, "woff", "font/woff");
        addMapping(extToMime, mimeToExt, mimeNormalized, "woff2", "font/woff2");

        addMapping(extToMime, mimeToExt, mimeNormalized, "jar", "application/java-archive");
        addMapping(extToMime, mimeToExt, mimeNormalized, "class", "application/java-vm");
        addMapping(extToMime, mimeToExt, mimeNormalized, "java", "text/x-java-source");

        addMapping(extToMime, mimeToExt, mimeNormalized, "exe", "application/vnd.microsoft.portable-executable");
        addMapping(extToMime, mimeToExt, mimeNormalized, "dll", "application/vnd.microsoft.portable-executable");
        addMapping(extToMime, mimeToExt, mimeNormalized, "msi", "application/x-msdownload");

        addMapping(extToMime, mimeToExt, mimeNormalized, "apk", "application/vnd.android.package-archive");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ipa", "application/x-ios-app");

        addMapping(extToMime, mimeToExt, mimeNormalized, "sql", "application/sql");
        addMapping(extToMime, mimeToExt, mimeNormalized, "db", "application/x-sqlite3");
        addMapping(extToMime, mimeToExt, mimeNormalized, "sqlite", "application/x-sqlite3");
        addMapping(extToMime, mimeToExt, mimeNormalized, "sqlite3", "application/x-sqlite3");

        addMapping(extToMime, mimeToExt, mimeNormalized, "php", "application/x-httpd-php");
        addMapping(extToMime, mimeToExt, mimeNormalized, "py", "text/x-python");
        addMapping(extToMime, mimeToExt, mimeNormalized, "pyc", "application/x-python-code");
        addMapping(extToMime, mimeToExt, mimeNormalized, "rb", "text/x-ruby");
        addMapping(extToMime, mimeToExt, mimeNormalized, "go", "text/x-go");
        addMapping(extToMime, mimeToExt, mimeNormalized, "rs", "text/x-rust");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ts", "text/typescript");
        addMapping(extToMime, mimeToExt, mimeNormalized, "tsx", "text/typescript-jsx");
        addMapping(extToMime, mimeToExt, mimeNormalized, "jsx", "text/jsx");
        addMapping(extToMime, mimeToExt, mimeNormalized, "vue", "text/vue");
        addMapping(extToMime, mimeToExt, mimeNormalized, "svelte", "text/svelte");

        addMapping(extToMime, mimeToExt, mimeNormalized, "sh", "text/x-shellscript");
        addMapping(extToMime, mimeToExt, mimeNormalized, "bat", "text/x-bat");
        addMapping(extToMime, mimeToExt, mimeNormalized, "cmd", "text/x-cmd");
        addMapping(extToMime, mimeToExt, mimeNormalized, "ps1", "text/x-powershell");

        addMapping(extToMime, mimeToExt, mimeNormalized, "wasm", "application/wasm");
        addMapping(extToMime, mimeToExt, mimeNormalized, "crt", "application/x-x509-ca-cert");
        addMapping(extToMime, mimeToExt, mimeNormalized, "pem", "application/x-pem-file");
        addMapping(extToMime, mimeToExt, mimeNormalized, "key", "application/x-pkcs8");

        Map<String, String[]> extToMimePrimary = new HashMap<>();
        Map<String, String[]> extToMimeAll = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : extToMime.entrySet()) {
            List<String> sorted = new ArrayList<>(entry.getValue());
            Collections.sort(sorted);
            String[] all = sorted.toArray(new String[0]);
            String[] primary = new String[]{sorted.get(0)};
            extToMimeAll.put(entry.getKey(), all);
            extToMimePrimary.put(entry.getKey(), primary);
        }

        Map<String, String[]> mimeToExtPrimary = new HashMap<>();
        Map<String, String[]> mimeToExtAll = new HashMap<>();
        for (Map.Entry<String, List<String>> entry : mimeToExt.entrySet()) {
            List<String> sorted = new ArrayList<>(entry.getValue());
            Collections.sort(sorted);
            String[] all = sorted.toArray(new String[0]);
            String[] primary = new String[]{sorted.get(0)};
            mimeToExtAll.put(entry.getKey(), all);
            mimeToExtPrimary.put(entry.getKey(), primary);
        }

        EXTENSION_TO_MIME_PRIMARY = Collections.unmodifiableMap(extToMimePrimary);
        EXTENSION_TO_MIME_ALL = Collections.unmodifiableMap(extToMimeAll);
        MIME_TO_EXTENSION_PRIMARY = Collections.unmodifiableMap(mimeToExtPrimary);
        MIME_TO_EXTENSION_ALL = Collections.unmodifiableMap(mimeToExtAll);
        MIME_NORMALIZED = Collections.unmodifiableMap(mimeNormalized);
    }

    private static void addMapping(
            Map<String, List<String>> extToMime,
            Map<String, List<String>> mimeToExt,
            Map<String, String> mimeNormalized,
            String extension,
            String mimeType
    ) {
        String extLower = extension.toLowerCase(Locale.ROOT);
        String mimeLower = mimeType.toLowerCase(Locale.ROOT);

        extToMime.computeIfAbsent(extLower, k -> new ArrayList<>()).add(mimeType);
        mimeToExt.computeIfAbsent(mimeLower, k -> new ArrayList<>()).add(extension);
        mimeNormalized.put(mimeLower, mimeType);
    }

    private MimeTypeRegistry() {
    }

    /**
     * 按扩展名查询 MIME 类型。
     * 大小写规范化：扩展名先去除前导点，再转小写
     * 最坏情况复杂度：O(1) 哈希查询
     * 
     * @param extension 扩展名（可带或不带前导点）
     * @return MIME 类型数组，未找到返回 null
     */
    public static String[] getMimeTypesByExtension(String extension, MimeHintRequest.AmbiguityStrategy strategy) {
        if (extension == null) {
            return null;
        }
        String normalized = normalizeExtension(extension);
        if (normalized == null) {
            return null;
        }
        Map<String, String[]> map = (strategy == MimeHintRequest.AmbiguityStrategy.ALL)
                ? EXTENSION_TO_MIME_ALL
                : EXTENSION_TO_MIME_PRIMARY;
        return map.get(normalized);
    }

    /**
     * 按 MIME 类型查询扩展名。
     * 大小写规范化：先去除参数部分（;charset=xxx 等），再转小写
     * 最坏情况复杂度：O(1) 哈希查询
     * 
     * @param mimeType MIME 类型字符串
     * @param stripParameters 是否剥离参数部分
     * @return 扩展名数组，未找到返回 null
     */
    public static String[] getExtensionsByMimeType(String mimeType, boolean stripParameters, MimeHintRequest.AmbiguityStrategy strategy) {
        if (mimeType == null) {
            return null;
        }
        String normalized = normalizeMimeType(mimeType, stripParameters);
        if (normalized == null) {
            return null;
        }
        Map<String, String[]> map = (strategy == MimeHintRequest.AmbiguityStrategy.ALL)
                ? MIME_TO_EXTENSION_ALL
                : MIME_TO_EXTENSION_PRIMARY;
        return map.get(normalized);
    }

    /**
     * 获取规范化后的 MIME 类型（用于恢复原始大小写形式）。
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static String getCanonicalMimeType(String normalized) {
        if (normalized == null) {
            return null;
        }
        return MIME_NORMALIZED.get(normalized.toLowerCase(Locale.ROOT));
    }

    /**
     * 判断扩展名字典序是否存在歧义。
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static boolean isExtensionAmbiguous(String extension) {
        String normalized = normalizeExtension(extension);
        if (normalized == null) {
            return false;
        }
        String[] all = EXTENSION_TO_MIME_ALL.get(normalized);
        return all != null && all.length > 1;
    }

    /**
     * 判断 MIME 类型是否存在歧义。
     * 最坏情况复杂度：O(1) 哈希查询
     */
    public static boolean isMimeAmbiguous(String mimeType, boolean stripParameters) {
        String normalized = normalizeMimeType(mimeType, stripParameters);
        if (normalized == null) {
            return false;
        }
        String[] all = MIME_TO_EXTENSION_ALL.get(normalized);
        return all != null && all.length > 1;
    }

    /**
     * 规范化扩展名。
     * 处理顺序：去除空白 -> 去除前导点 -> 转小写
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
     * 处理顺序：去除空白 -> 按分号截断参数（可选） -> 转小写
     * 最坏情况复杂度：O(N)，N 为字符串长度
     */
    public static String normalizeMimeType(String mimeType, boolean stripParameters) {
        if (mimeType == null) {
            return null;
        }
        String trimmed = mimeType.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (stripParameters) {
            int semicolon = trimmed.indexOf(';');
            if (semicolon >= 0) {
                trimmed = trimmed.substring(0, semicolon).trim();
            }
        }
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    public static String getTableVersion() {
        return TABLE_VERSION;
    }

    public static int getMaxKeyCount() {
        return MAX_KEY_COUNT;
    }

    public static int getMaxKeyLength() {
        return MAX_KEY_LENGTH;
    }

    public static List<String> listExtensions() {
        return Collections.unmodifiableList(new ArrayList<>(EXTENSION_TO_MIME_ALL.keySet()));
    }

    public static List<String> listMimeTypes() {
        return Collections.unmodifiableList(new ArrayList<>(MIME_NORMALIZED.values()));
    }
}
