package com.devtools.richtextsanitize.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.richtextsanitize.RichTextSanitizeLimits;
import com.devtools.richtextsanitize.TagWhitelist;

/**
 * 富文本消毒边界与白名单单测。
 * 覆盖：白名单标签/属性校验、URL 协议校验、边界值测试。
 * 禁止使用 @DisplayName。
 */
class RichTextSanitizeBoundaryTest {

    /** 中文说明：白名单块级标签校验——p/div/h1 等应返回 true。 */
    @Test
    void testBlockTagsAllowed() {
        assertTrue(TagWhitelist.isTagAllowed("p"));
        assertTrue(TagWhitelist.isTagAllowed("div"));
        assertTrue(TagWhitelist.isTagAllowed("h1"));
        assertTrue(TagWhitelist.isTagAllowed("h6"));
        assertTrue(TagWhitelist.isTagAllowed("ul"));
        assertTrue(TagWhitelist.isTagAllowed("li"));
        assertTrue(TagWhitelist.isTagAllowed("blockquote"));
        assertTrue(TagWhitelist.isTagAllowed("pre"));
    }

    /** 中文说明：白名单行内标签校验——a/span/strong 等应返回 true。 */
    @Test
    void testInlineTagsAllowed() {
        assertTrue(TagWhitelist.isTagAllowed("a"));
        assertTrue(TagWhitelist.isTagAllowed("span"));
        assertTrue(TagWhitelist.isTagAllowed("strong"));
        assertTrue(TagWhitelist.isTagAllowed("em"));
        assertTrue(TagWhitelist.isTagAllowed("code"));
        assertTrue(TagWhitelist.isTagAllowed("br"));
        assertTrue(TagWhitelist.isTagAllowed("img"));
    }

    /** 中文说明：危险标签校验——script/iframe 等应返回 true。 */
    @Test
    void testDangerousTags() {
        assertTrue(TagWhitelist.isDangerousTag("script"));
        assertTrue(TagWhitelist.isDangerousTag("style"));
        assertTrue(TagWhitelist.isDangerousTag("iframe"));
        assertTrue(TagWhitelist.isDangerousTag("object"));
        assertTrue(TagWhitelist.isDangerousTag("embed"));
        assertTrue(TagWhitelist.isDangerousTag("form"));
        assertTrue(TagWhitelist.isDangerousTag("video"));
        assertTrue(TagWhitelist.isDangerousTag("canvas"));
        assertTrue(TagWhitelist.isDangerousTag("svg"));
        assertFalse(TagWhitelist.isDangerousTag("p"));
        assertFalse(TagWhitelist.isDangerousTag("div"));
    }

    /** 中文说明：未知标签校验——不在白名单也不在危险列表的应返回 false。 */
    @Test
    void testUnknownTags() {
        assertFalse(TagWhitelist.isTagAllowed("script"));
        assertFalse(TagWhitelist.isTagAllowed("custom-tag"));
        assertFalse(TagWhitelist.isTagAllowed("foo"));
        assertFalse(TagWhitelist.isTagAllowed("bar"));
        assertFalse(TagWhitelist.isTagAllowed(null));
    }

    /** 中文说明：全局属性校验——class/id/title/style 应返回 true。 */
    @Test
    void testGlobalAttributesAllowed() {
        assertTrue(TagWhitelist.isAttributeAllowed("p", "class"));
        assertTrue(TagWhitelist.isAttributeAllowed("div", "id"));
        assertTrue(TagWhitelist.isAttributeAllowed("span", "title"));
        assertTrue(TagWhitelist.isAttributeAllowed("strong", "style"));
    }

    /** 中文说明：标签特定属性校验——a 的 href/img 的 src 应返回 true。 */
    @Test
    void testTagSpecificAttributesAllowed() {
        assertTrue(TagWhitelist.isAttributeAllowed("a", "href"));
        assertTrue(TagWhitelist.isAttributeAllowed("a", "target"));
        assertTrue(TagWhitelist.isAttributeAllowed("a", "rel"));
        assertTrue(TagWhitelist.isAttributeAllowed("img", "src"));
        assertTrue(TagWhitelist.isAttributeAllowed("img", "alt"));
        assertTrue(TagWhitelist.isAttributeAllowed("img", "width"));
        assertTrue(TagWhitelist.isAttributeAllowed("img", "height"));
        assertTrue(TagWhitelist.isAttributeAllowed("td", "colspan"));
        assertTrue(TagWhitelist.isAttributeAllowed("th", "rowspan"));
    }

    /** 中文说明：危险属性校验——onclick/onload 等应返回 false。 */
    @Test
    void testDangerousAttributesRejected() {
        assertFalse(TagWhitelist.isAttributeAllowed("p", "onclick"));
        assertFalse(TagWhitelist.isAttributeAllowed("div", "onload"));
        assertFalse(TagWhitelist.isAttributeAllowed("a", "onmouseover"));
        assertFalse(TagWhitelist.isAttributeAllowed("img", "onerror"));
        assertFalse(TagWhitelist.isAttributeAllowed("span", "javascript"));
        assertFalse(TagWhitelist.isAttributeAllowed(null, null));
        assertFalse(TagWhitelist.isAttributeAllowed("p", null));
    }

    /** 中文说明：URL 属性识别——a.href/img.src 应返回 true。 */
    @Test
    void testUrlAttributes() {
        assertTrue(TagWhitelist.isUrlAttribute("a", "href"));
        assertTrue(TagWhitelist.isUrlAttribute("img", "src"));
        assertFalse(TagWhitelist.isUrlAttribute("p", "class"));
        assertFalse(TagWhitelist.isUrlAttribute("a", "target"));
        assertFalse(TagWhitelist.isUrlAttribute(null, null));
    }

    /** 中文说明：安全 URL 协议——http/https/mailto/相对路径应返回 true。 */
    @Test
    void testSafeUrlSchemes() {
        assertTrue(TagWhitelist.isUrlSchemeSafe("http://example.com"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("https://example.com"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("mailto:user@example.com"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("/path/to/page"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("#anchor"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("?query=1"));
        assertTrue(TagWhitelist.isUrlSchemeSafe(""));
        assertTrue(TagWhitelist.isUrlSchemeSafe(null));
    }

    /** 中文说明：不安全 URL 协议——javascript/vbscript/data 应返回 false。 */
    @Test
    void testUnsafeUrlSchemes() {
        assertFalse(TagWhitelist.isUrlSchemeSafe("javascript:alert('xss')"));
        assertFalse(TagWhitelist.isUrlSchemeSafe("vbscript:msgbox('xss')"));
        assertFalse(TagWhitelist.isUrlSchemeSafe("data:text/html,<script>alert</script>"));
        assertFalse(TagWhitelist.isUrlSchemeSafe("ftp://example.com"));
        assertFalse(TagWhitelist.isUrlSchemeSafe("file:///etc/passwd"));
    }

    /** 中文说明：白名单版本号——应与常量一致。 */
    @Test
    void testWhitelistVersion() {
        assertEquals(RichTextSanitizeLimits.WHITELIST_VERSION, TagWhitelist.getVersion());
        assertNotNull(TagWhitelist.getVersion());
        assertFalse(TagWhitelist.getVersion().isEmpty());
    }

    /** 中文说明：白名单标签集合——应包含所有允许的标签，不可修改。 */
    @Test
    void testAllAllowedTagsImmutable() {
        assertNotNull(TagWhitelist.getAllAllowedTags());
        assertTrue(TagWhitelist.getAllAllowedTags().size() > 0);
        assertThrows(UnsupportedOperationException.class,
                () -> TagWhitelist.getAllAllowedTags().add("new-tag"));
    }

    /** 中文说明：危险标签集合——应包含所有危险标签，不可修改。 */
    @Test
    void testDangerousTagsImmutable() {
        assertNotNull(TagWhitelist.getDangerousTags());
        assertTrue(TagWhitelist.getDangerousTags().size() > 0);
        assertThrows(UnsupportedOperationException.class,
                () -> TagWhitelist.getDangerousTags().add("new-danger"));
    }

    /** 中文说明：常量边界值——应符合 DOC 声明。 */
    @Test
    void testLimitConstants() {
        assertEquals(65536, RichTextSanitizeLimits.MAX_DOCUMENT_BYTES);
        assertEquals(16, RichTextSanitizeLimits.MAX_NESTING_DEPTH);
        assertEquals(64, RichTextSanitizeLimits.MAX_WITNESS_COUNT);
        assertEquals(16, RichTextSanitizeLimits.MAX_BATCH_ITEMS);
        assertEquals(200, RichTextSanitizeLimits.MAX_SUMMARY_LENGTH);
        assertNotNull(RichTextSanitizeLimits.POLICY_VERSION);
        assertNotNull(RichTextSanitizeLimits.WHITELIST_VERSION);
        assertEquals(3, RichTextSanitizeLimits.ALLOWED_URL_SCHEMES.length);
    }

    /** 中文说明：标签名大小写不敏感——大写标签名也能正确识别。 */
    @Test
    void testTagNameCaseInsensitive() {
        assertTrue(TagWhitelist.isTagAllowed("P"));
        assertTrue(TagWhitelist.isTagAllowed("DIV"));
        assertTrue(TagWhitelist.isTagAllowed("A"));
        assertTrue(TagWhitelist.isDangerousTag("SCRIPT"));
        assertTrue(TagWhitelist.isDangerousTag("IFRAME"));
    }

    /** 中文说明：属性名大小写不敏感——大写属性名也能正确识别。 */
    @Test
    void testAttributeNameCaseInsensitive() {
        assertTrue(TagWhitelist.isAttributeAllowed("p", "CLASS"));
        assertTrue(TagWhitelist.isAttributeAllowed("a", "HREF"));
        assertFalse(TagWhitelist.isAttributeAllowed("p", "ONCLICK"));
        assertTrue(TagWhitelist.isUrlAttribute("A", "HREF"));
    }

    /** 中文说明：URL 协议大小写不敏感——大写协议也能正确识别。 */
    @Test
    void testUrlSchemeCaseInsensitive() {
        assertTrue(TagWhitelist.isUrlSchemeSafe("HTTP://example.com"));
        assertTrue(TagWhitelist.isUrlSchemeSafe("HTTPS://example.com"));
        assertFalse(TagWhitelist.isUrlSchemeSafe("JAVASCRIPT:alert('xss')"));
    }
}
