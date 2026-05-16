package com.devtools.mailtemplate.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.mailtemplate.MailTemplateConfig;
import com.devtools.mailtemplate.MailTemplateException;
import com.devtools.mailtemplate.MailTemplateParser;
import com.devtools.mailtemplate.MailTemplateParser.ConditionalNode;
import com.devtools.mailtemplate.MailTemplateParser.ParsedTemplate;
import com.devtools.mailtemplate.MailTemplateParser.PluralNode;
import com.devtools.mailtemplate.MailTemplateParser.TemplateNode;
import com.devtools.mailtemplate.MailTemplateParser.TextNode;
import com.devtools.mailtemplate.MailTemplateParser.VariableNode;

class MailTemplateParserTest {

    @Test
    void testParse_EmptyTemplate() {
        ParsedTemplate result = MailTemplateParser.parse("", "test-001");
        assertNotNull(result);
        assertTrue(result.nodes().isEmpty());
    }

    @Test
    void testParse_TextOnly() {
        ParsedTemplate result = MailTemplateParser.parse("Hello World", "test-002");
        assertEquals(1, result.nodes().size());
        TextNode textNode = assertInstanceOf(TextNode.class, result.nodes().get(0));
        assertEquals("Hello World", textNode.text());
    }

    @Test
    void testParse_Variable() {
        ParsedTemplate result = MailTemplateParser.parse("Hello {{ name }}!", "test-003");
        assertEquals(3, result.nodes().size());
        VariableNode varNode = assertInstanceOf(VariableNode.class, result.nodes().get(1));
        assertEquals("name", varNode.name());
    }

    @Test
    void testParse_ConditionalTrue() {
        ParsedTemplate result = MailTemplateParser.parse(
                "A{% if flag %}B{% endif %}C", "test-004");
        assertEquals(3, result.nodes().size());
        ConditionalNode cond = assertInstanceOf(ConditionalNode.class, result.nodes().get(1));
        assertEquals("flag", cond.condition());
        assertNotNull(cond.trueBranch());
        assertNull(cond.falseBranch());
    }

    @Test
    void testParse_ConditionalWithElse() {
        ParsedTemplate result = MailTemplateParser.parse(
                "{% if show %}Yes{% else %}No{% endif %}", "test-005");
        assertEquals(1, result.nodes().size());
        ConditionalNode cond = assertInstanceOf(ConditionalNode.class, result.nodes().get(0));
        assertNotNull(cond.trueBranch());
        assertNotNull(cond.falseBranch());
    }

    @Test
    void testParse_NestedConditional() {
        ParsedTemplate result = MailTemplateParser.parse(
                "{% if a %}{% if b %}Nest{% endif %}{% endif %}", "test-006");
        assertEquals(1, result.nodes().size());
        assertInstanceOf(ConditionalNode.class, result.nodes().get(0));
        assertEquals(2, result.maxConditionalDepth());
    }

    @Test
    void testParse_Plural() {
        ParsedTemplate result = MailTemplateParser.parse(
                "{% plural count %}{% case zero %}0{% case one %}1{% case other %}n{% endplural %}",
                "test-007");
        assertEquals(1, result.nodes().size());
        PluralNode plural = assertInstanceOf(PluralNode.class, result.nodes().get(0));
        assertEquals("count", plural.countVar());
        assertEquals(3, plural.branches().size());
    }

    @Test
    void testParse_ErrorUnclosedVariable() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("Hello {{ name", "test-008"));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorUnclosedConditional() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("{% if x %}Test", "test-009"));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorUnknownDirective() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("{% unknown %}", "test-010"));
        assertEquals("UNKNOWN_DIRECTIVE", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorUnexpectedEndIf() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("Test{% endif %}", "test-011"));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorUnclosedPlural() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("{% plural x %}{% case one %}1", "test-012"));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorEmptyPlural() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse("{% plural x %}{% endplural %}", "test-013"));
        assertEquals("SYNTAX_ERROR", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorTooManyPluralBranches() {
        StringBuilder sb = new StringBuilder("{% plural x %}");
        for (int i = 0; i < MailTemplateConfig.MAX_PLURAL_BRANCHES + 5; i++) {
            sb.append("{% case b").append(i).append(" %}text");
        }
        sb.append("{% endplural %}");

        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse(sb.toString(), "test-014"));
        assertEquals("PLURAL_BRANCHES_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testParse_ErrorNullTemplate() {
        MailTemplateException ex = assertThrows(MailTemplateException.class,
                () -> MailTemplateParser.parse(null, "test-015"));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testParse_MixedContent() {
        ParsedTemplate result = MailTemplateParser.parse(
                "Hi {{ user }}, {% if hasItems %}You have {{ count }} items{% else %}No items{% endif %}Bye",
                "test-016");
        assertTrue(result.nodes().size() > 3);
    }

    @Test
    void testParse_PluralCaseValue() {
        ParsedTemplate result = MailTemplateParser.parse(
                "{% plural n %}{% case zero %}Z{% case one %}O{% case other %}M{% endplural %}",
                "test-017");
        PluralNode plural = (PluralNode) result.nodes().get(0);
        assertEquals("zero", plural.branches().get(0).value());
        assertEquals("one", plural.branches().get(1).value());
        assertEquals("other", plural.branches().get(2).value());
    }
}
