package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.xml.XmlCompressRequest;
import com.devtools.service.xml.XmlFormatRequest;
import com.devtools.service.xml.XmlStructureResult;
import com.devtools.service.xml.XmlToolException;
import com.devtools.service.xml.XmlToolResult;
import com.devtools.service.xml.XmlToolService;

class XmlToolServiceTest {

    private XmlToolService service;

    @BeforeEach
    void setUp() {
        service = new XmlToolService();
    }

    @Test
    void testFormatSimpleXmlWithSpaces() {
        String input = "<root><name>Alice</name><age>30</age></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("\n"));
        assertTrue(result.output().contains("<name>Alice</name>"));
        assertTrue(result.output().contains("<age>30</age>"));
        assertNull(result.structure());
    }

    @Test
    void testFormatSimpleXmlWithTab() {
        String input = "<root><name>Alice</name></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.TAB,
                1,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("\n"));
    }

    @Test
    void testFormatWithDifferentIndentWidths() {
        String input = "<root><a><b>1</b></a></root>";

        XmlFormatRequest request4 = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                4,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );
        XmlToolResult result4 = service.format(request4);
        assertTrue(result4.output().contains("\n"));

        XmlFormatRequest request2 = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );
        XmlToolResult result2 = service.format(request2);
        assertTrue(result2.output().contains("\n"));
    }

    @Test
    void testFormatNestedStructure() {
        String input = "<root><outer><inner><deep>value</deep></inner></outer></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<root>"));
        assertTrue(result.output().contains("<outer>"));
        assertTrue(result.output().contains("<inner>"));
        assertTrue(result.output().contains("<deep>value</deep>"));
    }

    @Test
    void testCompressRemovesWhitespace() {
        String formatted = """
                <root>
                  <name>Alice</name>
                  <age>30</age>
                </root>
                """;
        XmlCompressRequest request = new XmlCompressRequest(
                formatted,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.compress(request);

        assertFalse(result.output().contains("\n"));
    }

    @Test
    void testCompressEmptyElement() {
        String input = "<root><empty/><data>test</data></root>";
        XmlCompressRequest request = new XmlCompressRequest(
                input,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("<empty/>"));
        assertTrue(result.output().contains("<data>test</data>"));
    }

    @Test
    void testFormatWithCdata() {
        String input = "<root><content><![CDATA[<html><body>test</body></html>]]></content></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<![CDATA["));
        assertTrue(result.output().contains("<html><body>test</body></html>"));
    }

    @Test
    void testCompressWithCdata() {
        String input = "<root><data><![CDATA[special <>& chars]]></data></root>";
        XmlCompressRequest request = new XmlCompressRequest(
                input,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("<![CDATA[special <>& chars]]>"));
    }

    @Test
    void testFormatWithEntityReferences() {
        String input = "<root><text>price &lt; 100 &amp; &gt; 50</text></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("&lt;"));
        assertTrue(result.output().contains("&amp;"));
        assertTrue(result.output().contains("&gt;"));
    }

    @Test
    void testFormatWithNamespaces() {
        String input = "<ns:root xmlns:ns=\"http://example.com\"><ns:child>value</ns:child></ns:root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("ns:root"));
        assertTrue(result.output().contains("ns:child"));
        assertTrue(result.output().contains("xmlns:ns=\"http://example.com\""));
    }

    @Test
    void testFormatWithDeclarationPolicyKeep() {
        String input = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><root/>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<?xml"));
    }

    @Test
    void testFormatWithDeclarationPolicyRemove() {
        String input = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><root/>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.REMOVE,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertFalse(result.output().contains("<?xml"));
    }

    @Test
    void testFormatWithCommentPolicyKeep() {
        String input = "<root><!-- this is a comment --><data>test</data></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<!--"));
        assertTrue(result.output().contains("this is a comment"));
    }

    @Test
    void testFormatWithCommentPolicyRemove() {
        String input = "<root><!-- this is a comment --><data>test</data></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.REMOVE,
                false
        );

        XmlToolResult result = service.format(request);

        assertFalse(result.output().contains("<!--"));
    }

    @Test
    void testCompressWithCommentPolicyRemove() {
        String input = "<root><!-- comment --><a>1</a><!-- another --></root>";
        XmlCompressRequest request = new XmlCompressRequest(
                input,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.REMOVE,
                false
        );

        XmlToolResult result = service.compress(request);

        assertFalse(result.output().contains("<!--"));
    }

    @Test
    void testFormatIncludeStructure() {
        String input = "<root><a><b>1</b><c>2</c></a><d/></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                true
        );

        XmlToolResult result = service.format(request);

        assertNotNull(result.structure());
        assertEquals("root", result.structure().rootElementName());
        assertTrue(result.structure().totalElements() >= 4);
        assertTrue(result.structure().maxDepth() >= 2);
        assertTrue(result.structure().elementPaths().contains("/root"));
        assertTrue(result.structure().elementPaths().contains("/root/a"));
        assertTrue(result.structure().elementPaths().contains("/root/a/b"));
    }

    @Test
    void testCompressIncludeStructure() {
        String input = "<root><items><item>1</item><item>2</item></items></root>";
        XmlCompressRequest request = new XmlCompressRequest(
                input,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                true
        );

        XmlToolResult result = service.compress(request);

        assertNotNull(result.structure());
        assertTrue(result.structure().elementPaths().contains("/root/items/item"));
    }

    @Test
    void testStructureWithNamespaces() {
        String input = "<ns:root xmlns:ns=\"http://test.com\"><ns:child>x</ns:child></ns:root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                true
        );

        XmlToolResult result = service.format(request);

        assertNotNull(result.structure());
        assertTrue(result.structure().elementPaths().contains("/ns:root"));
        assertTrue(result.structure().elementPaths().contains("/ns:root/ns:child"));
    }

    @Test
    void testParseErrorInvalidXml() {
        String invalid = "<root><name></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
    }

    @Test
    void testParseErrorMissingClosingTag() {
        String invalid = "<root><a>text</root>";
        XmlCompressRequest request = new XmlCompressRequest(
                invalid,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.compress(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
    }

    @Test
    void testParseErrorInNestedElement() {
        String invalid = "<root><a><b>ok</b><bad></c><d>good</d></a></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
        assertTrue(exception.getNodePath().startsWith("/"));
    }

    @Test
    void testParseErrorRootLevel() {
        String invalid = "this is not xml at all";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertEquals("/", exception.getNodePath());
    }

    @Test
    void testNullInputThrowsException() {
        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testEmptyXmlStringThrowsException() {
        XmlFormatRequest request = new XmlFormatRequest(
                "   ",
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testNullXmlStringThrowsException() {
        XmlFormatRequest request = new XmlFormatRequest(
                null,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooSmall() {
        XmlFormatRequest request = new XmlFormatRequest(
                "<root/>",
                XmlFormatRequest.IndentType.SPACE,
                0,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooLarge() {
        XmlFormatRequest request = new XmlFormatRequest(
                "<root/>",
                XmlFormatRequest.IndentType.SPACE,
                9,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testValidIndentWidthBoundaries() {
        String xml = "<root><a>1</a></root>";

        XmlFormatRequest requestMin = new XmlFormatRequest(
                xml,
                XmlFormatRequest.IndentType.SPACE,
                1,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );
        assertDoesNotThrow(() -> service.format(requestMin));

        XmlFormatRequest requestMax = new XmlFormatRequest(
                xml,
                XmlFormatRequest.IndentType.SPACE,
                8,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );
        assertDoesNotThrow(() -> service.format(requestMax));
    }

    @Test
    void testNullIndentTypeThrowsException() {
        XmlFormatRequest request = new XmlFormatRequest(
                "<root/>",
                null,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testFormatWithAttributes() {
        String input = "<root id=\"1\" name=\"test\"><item attr=\"value\">data</item></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("id=\"1\""));
        assertTrue(result.output().contains("name=\"test\""));
        assertTrue(result.output().contains("attr=\"value\""));
    }

    @Test
    void testCompressPreservesAttributes() {
        String input = "<root a=\"1\" b=\"2\"><item x=\"y\">text</item></root>";
        XmlCompressRequest request = new XmlCompressRequest(
                input,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.compress(request);

        assertTrue(result.output().contains("a=\"1\""));
        assertTrue(result.output().contains("b=\"2\""));
        assertTrue(result.output().contains("x=\"y\""));
    }

    @Test
    void testFormatWithSelfClosingElement() {
        String input = "<root><empty/><self closing=\"true\"/><data>content</data></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<empty/>") || result.output().contains("<empty />"));
    }

    @Test
    void testFormatProcessingInstruction() {
        String input = "<?xml version=\"1.0\"?><?pi target?><root/>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<?xml"));
    }

    @Test
    void testCompressNullInput() {
        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.compress(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testCompressEmptyInput() {
        XmlCompressRequest request = new XmlCompressRequest(
                "  \t\n  ",
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.compress(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testParseErrorUnclosedTagInMiddle() {
        String invalid = "<root><level1><level2>text<level3>deep</root>";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
        assertTrue(exception.getNodePath().startsWith("/root"));
    }

    @Test
    void testParseErrorInvalidCharacter() {
        String invalid = "<root>\u0000invalid</root>";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
    }

    @Test
    void testNullDeclarationPolicyThrows() {
        XmlFormatRequest request = new XmlFormatRequest(
                "<root/>",
                XmlFormatRequest.IndentType.SPACE,
                2,
                null,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullCommentPolicyThrows() {
        XmlFormatRequest request = new XmlFormatRequest(
                "<root/>",
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                null,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testFormatWithSpecialCharactersInText() {
        String input = "<root><text>price: 100 EUR with special chars: &lt;tag&gt; &amp; more</text></root>";
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<text>"));
        assertTrue(result.output().contains("&amp;"));
        assertTrue(result.output().contains("&lt;"));
        assertTrue(result.output().contains("&gt;"));
    }

    @Test
    void testMultipleRootElementsError() {
        String invalid = "<root1/><root2/>";
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
    }

    @Test
    void testDeeplyNestedStructure() {
        StringBuilder sb = new StringBuilder();
        sb.append("<root>");
        for (int i = 0; i < 5; i++) {
            sb.append("<level").append(i).append(">");
        }
        sb.append("<deep>value</deep>");
        for (int i = 4; i >= 0; i--) {
            sb.append("</level").append(i).append(">");
        }
        sb.append("</root>");

        String xml = sb.toString();
        XmlFormatRequest request = new XmlFormatRequest(
                xml,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                true
        );

        XmlToolResult result = service.format(request);

        assertTrue(result.output().contains("<deep>value</deep>"));
        assertNotNull(result.structure());
        assertTrue(result.structure().maxDepth() >= 6);
    }

    @Test
    void testStructureCountsElementsCorrectly() {
        String input = """
                <root>
                    <a>
                        <b>1</b>
                        <c>
                            <d>2</d>
                        </c>
                    </a>
                    <e/>
                </root>
                """;
        XmlFormatRequest request = new XmlFormatRequest(
                input,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                true
        );

        XmlToolResult result = service.format(request);

        XmlStructureResult structure = result.structure();
        assertNotNull(structure);
        assertEquals(6, structure.totalElements());
        assertEquals(4, structure.maxDepth());
        assertTrue(structure.elementPaths().contains("/root/a/c/d"));
    }

    @Test
    void testErrorLocationLineAndColumn() {
        String invalid = """
                <root>
                    <good>ok</good>
                    <bad>
                        <unclosed>text
                    </bad>
                </root>
                """;
        XmlFormatRequest request = new XmlFormatRequest(
                invalid,
                XmlFormatRequest.IndentType.SPACE,
                2,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );

        XmlToolException exception = assertThrows(
                XmlToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getLineNumber());
        assertTrue(exception.getLineNumber() > 0);
        assertNotNull(exception.getNodePath());
    }
}
