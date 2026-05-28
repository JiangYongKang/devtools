package com.devtools.richtextsanitize;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 富文本标签白名单策略表。
 * 职责单源：定义允许的 HTML 标签子集、属性子集与 URL 属性列表。
 * 禁止在 Controller 或适配层复制第二套标签相等语义。
 *
 * 与 DOMPurify 联调说明（写在 DOC）：
 * - 生产环境若需浏览器端联调，应使用 DOMPurify 配置与本策略表对齐；
 * - 本包不依赖真实浏览器渲染引擎，仅使用 jsoup 做静态解析。
 *
 * 剔除与整文拒绝差异：
 * - 剔除：危险标签/属性被移除，文档剩余部分继续消毒，返回 sanitizedHtml 带剥离计数；
 * - 整文拒绝：嵌套超限或字节超限导致无法安全处理，返回空 sanitizedHtml，标记整体失败。
 */
public final class TagWhitelist {

    /** 中文说明：允许的块级标签集合。 */
    private static final Set<String> BLOCK_TAGS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "p", "div", "h1", "h2", "h3", "h4", "h5", "h6",
            "ul", "ol", "li", "blockquote", "pre", "hr",
            "table", "thead", "tbody", "tr", "th", "td"
    )));

    /** 中文说明：允许的行内标签集合。 */
    private static final Set<String> INLINE_TAGS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "a", "span", "b", "strong", "i", "em", "u", "s", "del",
            "code", "sub", "sup", "br", "img"
    )));

    /** 中文说明：所有允许的标签集合（块级 + 行内）。 */
    private static final Set<String> ALL_ALLOWED_TAGS;

    static {
        Set<String> all = new HashSet<>();
        all.addAll(BLOCK_TAGS);
        all.addAll(INLINE_TAGS);
        ALL_ALLOWED_TAGS = Collections.unmodifiableSet(all);
    }

    /** 中文说明：全局允许的属性（所有标签通用）。 */
    private static final Set<String> GLOBAL_ATTRIBUTES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "class", "id", "title", "style"
    )));

    /** 中文说明：特定标签允许的属性映射。 */
    private static final Map<String, Set<String>> TAG_SPECIFIC_ATTRIBUTES;

    static {
        Map<String, Set<String>> m = new HashMap<>();
        m.put("a", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("href", "target", "rel"))));
        m.put("img", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("src", "alt", "width", "height"))));
        m.put("td", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("colspan", "rowspan"))));
        m.put("th", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("colspan", "rowspan"))));
        TAG_SPECIFIC_ATTRIBUTES = Collections.unmodifiableMap(m);
    }

    /** 中文说明：包含 URL 的属性列表，需要进行协议校验。 */
    private static final Map<String, Set<String>> URL_ATTRIBUTES;

    static {
        Map<String, Set<String>> m = new HashMap<>();
        m.put("a", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("href"))));
        m.put("img", Collections.unmodifiableSet(new HashSet<>(Arrays.asList("src"))));
        URL_ATTRIBUTES = Collections.unmodifiableMap(m);
    }

    /** 中文说明：危险标签集合（发现即剥离并记录 HIGH 级别 witness）。 */
    private static final Set<String> DANGEROUS_TAGS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "script", "style", "iframe", "object", "embed", "applet",
            "form", "input", "button", "select", "textarea",
            "video", "audio", "canvas", "svg", "math",
            "meta", "link", "base", "frameset", "frame", "noscript"
    )));

    /** 中文说明：危险属性集合（发现即剥离，包括事件处理器与可执行属性）。 */
    private static final Set<String> DANGEROUS_ATTRIBUTES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "onclick", "ondblclick", "onmousedown", "onmouseup", "onmouseover",
            "onmousemove", "onmouseout", "onkeydown", "onkeypress", "onkeyup",
            "onload", "onunload", "onerror", "onfocus", "onblur", "onchange",
            "onsubmit", "onreset", "onselect", "onabort", "onresize",
            "javascript", "vbscript", "expression", "behavior", "srcdoc",
            "data", "formaction", "ping", "ontoggle", "onpointerdown"
    )));

    private TagWhitelist() {
    }

    /**
     * 中文说明：判断标签是否在允许列表中。
     * 嵌套深度上界：调用方负责追踪嵌套深度，本方法仅判断标签名是否合法。
     * URL 协议占位：本方法不检查属性，调用后需单独校验 URL 属性。
     * witness 截断：调用方负责 witness 计数与截断。
     * 最坏情况标签数上界：调用方在解析阶段已拒绝超限文档。
     *
     * @param tagName 标签名（小写）
     * @return true 表示允许
     */
    public static boolean isTagAllowed(String tagName) {
        return tagName != null && ALL_ALLOWED_TAGS.contains(tagName.toLowerCase());
    }

    /**
     * 中文说明：判断标签是否为危险标签。
     * 用于快速识别 script/iframe 等高危标签，直接剥离并记录 HIGH witness。
     */
    public static boolean isDangerousTag(String tagName) {
        return tagName != null && DANGEROUS_TAGS.contains(tagName.toLowerCase());
    }

    /**
     * 中文说明：判断某标签的某属性是否允许。
     * 先检查全局属性，再检查标签特定属性。
     * URL 协议占位：允许后需额外调用 isUrlAttribute 检查是否需要协议校验。
     */
    public static boolean isAttributeAllowed(String tagName, String attrName) {
        if (tagName == null || attrName == null) {
            return false;
        }
        String t = tagName.toLowerCase();
        String a = attrName.toLowerCase();
        if (DANGEROUS_ATTRIBUTES.contains(a)) {
            return false;
        }
        if (GLOBAL_ATTRIBUTES.contains(a)) {
            return true;
        }
        Set<String> tagAttrs = TAG_SPECIFIC_ATTRIBUTES.get(t);
        return tagAttrs != null && tagAttrs.contains(a);
    }

    /**
     * 中文说明：判断某标签的某属性是否为 URL 类型，需要协议校验。
     * URL 协议占位：仅允许 http:/https:/mailto: 协议。
     */
    public static boolean isUrlAttribute(String tagName, String attrName) {
        if (tagName == null || attrName == null) {
            return false;
        }
        Set<String> urlAttrs = URL_ATTRIBUTES.get(tagName.toLowerCase());
        return urlAttrs != null && urlAttrs.contains(attrName.toLowerCase());
    }

    /**
     * 中文说明：判断 URL 值的协议是否安全。
     * URL 协议占位：仅允许 http:/https:/mailto:，相对路径（不以协议开头）也允许。
     */
    public static boolean isUrlSchemeSafe(String url) {
        if (url == null || url.isEmpty()) {
            return true;
        }
        String trimmed = url.trim().toLowerCase();
        if (trimmed.startsWith("/") || trimmed.startsWith("#") || trimmed.startsWith("?")) {
            return true;
        }
        for (String scheme : RichTextSanitizeLimits.ALLOWED_URL_SCHEMES) {
            if (trimmed.startsWith(scheme)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 中文说明：返回白名单版本号，用于审计对齐。
     */
    public static String getVersion() {
        return RichTextSanitizeLimits.WHITELIST_VERSION;
    }

    /**
     * 中文说明：返回所有允许的标签集合（只读）。
     * 用于 DOC 生成与调试输出。
     */
    public static Set<String> getAllAllowedTags() {
        return ALL_ALLOWED_TAGS;
    }

    /**
     * 中文说明：返回所有危险标签集合（只读）。
     * 用于 witness 类型判定。
     */
    public static Set<String> getDangerousTags() {
        return DANGEROUS_TAGS;
    }
}
