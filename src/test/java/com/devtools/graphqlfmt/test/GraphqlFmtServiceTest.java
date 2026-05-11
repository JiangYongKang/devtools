package com.devtools.graphqlfmt.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.graphqlfmt.GraphqlCompressRequest;
import com.devtools.graphqlfmt.GraphqlFormatRequest;
import com.devtools.graphqlfmt.GraphqlFmtException;
import com.devtools.graphqlfmt.GraphqlFmtResult;
import com.devtools.graphqlfmt.GraphqlFmtService;

class GraphqlFmtServiceTest {

    private GraphqlFmtService service;

    @BeforeEach
    void setUp() {
        service = new GraphqlFmtService();
    }

    @Test
    void testBasicQueryFormat() {
        String input = "query{user(id:1){name age}}";
        GraphqlFormatRequest request = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result = service.format(request);
        
        assertNotNull(result);
        assertEquals(GraphqlFmtResult.Mode.FORMAT, result.mode());
        assertTrue(result.output().contains("query"));
        assertTrue(result.output().contains("user"));
        assertTrue(result.output().contains("name"));
        assertTrue(result.output().contains("age"));
        assertTrue(result.outputSize() >= result.originalSize());
    }

    @Test
    void testQueryWithVariablesAndDirectives() {
        String input = "query GetUser($id:ID!,$includeName:Boolean!){user(id:$id){id name @include(if:$includeName) email}}";
        GraphqlFormatRequest request = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result = service.format(request);
        
        assertNotNull(result);
        assertTrue(result.output().contains("$id"));
        assertTrue(result.output().contains("$includeName"));
        assertTrue(result.output().contains("@include"));
    }

    @Test
    void testFragmentAndInlineFragment() {
        String input = "query{...UserFields ...on User{email}}fragment UserFields on User{id name}";
        GraphqlFormatRequest request = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result = service.format(request);
        
        assertNotNull(result);
        assertTrue(result.output().contains("...UserFields"));
        assertTrue(result.output().contains("...on User"));
        assertTrue(result.output().contains("fragment UserFields"));
    }

    @Test
    void testCompress() {
        String input = "query {\n  user(id: 1) {\n    name\n    age\n  }\n}";
        GraphqlCompressRequest request = GraphqlCompressRequest.withDefaults(input);
        GraphqlFmtResult result = service.compress(request);
        
        assertNotNull(result);
        assertEquals(GraphqlFmtResult.Mode.COMPRESS, result.mode());
        assertTrue(result.outputSize() <= result.originalSize());
        assertTrue(result.output().contains("query"));
        assertTrue(result.output().contains("user"));
        assertFalse(result.output().contains("\n"));
    }

    @Test
    void testCommentPolicy() {
        String input = "# This is a comment\nquery{user{id}}";
        
        GraphqlFormatRequest keepComments = new GraphqlFormatRequest(
                input,
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtResult resultKeep = service.format(keepComments);
        assertTrue(resultKeep.output().contains("# This is a comment"));
        
        GraphqlFormatRequest removeComments = new GraphqlFormatRequest(
                input,
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.REMOVE_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtResult resultRemove = service.format(removeComments);
        assertFalse(resultRemove.output().contains("# This is a comment"));
    }

    @Test
    void testIndentOptions() {
        String input = "query{user{id}}";
        
        GraphqlFormatRequest space2 = new GraphqlFormatRequest(
                input,
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtResult resultSpace = service.format(space2);
        assertTrue(resultSpace.output().contains("  id"));
        
        GraphqlFormatRequest tab = new GraphqlFormatRequest(
                input,
                GraphqlFormatRequest.IndentType.TAB,
                1,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtResult resultTab = service.format(tab);
        assertTrue(resultTab.output().contains("\tid"));
    }

    @Test
    void testStringsAndNumbers() {
        String input = "query{user(name:\"John\",age:30,score:95.5){id}}";
        GraphqlFormatRequest request = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result = service.format(request);
        
        assertNotNull(result);
        assertTrue(result.output().contains("\"John\""));
        assertTrue(result.output().contains("30"));
        assertTrue(result.output().contains("95.5"));
    }

    @Test
    void testBlockString() {
        String input = "mutation{createUser(input:{name:\"\"\"John\nDoe\"\"\"}){id}}";
        GraphqlFormatRequest request = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result = service.format(request);
        
        assertNotNull(result);
        assertTrue(result.output().contains("John"));
        assertTrue(result.output().contains("Doe"));
    }

    @Test
    void testErrorConditions() {
        GraphqlFormatRequest nullRequest = new GraphqlFormatRequest(
                null,
                null, 0, null, null, 0, 0
        );
        GraphqlFmtException e1 = assertThrows(GraphqlFmtException.class, () -> service.format(nullRequest));
        assertEquals("NULL_INPUT", e1.getErrorCode());
        
        GraphqlFormatRequest emptyRequest = new GraphqlFormatRequest(
                "   \n\t  ",
                null, 0, null, null, 0, 0
        );
        GraphqlFmtException e2 = assertThrows(GraphqlFmtException.class, () -> service.format(emptyRequest));
        assertEquals("EMPTY_INPUT", e2.getErrorCode());
        
        GraphqlFormatRequest invalidIndent = new GraphqlFormatRequest(
                "query{user{id}}",
                GraphqlFormatRequest.IndentType.SPACE,
                0,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtException e3 = assertThrows(GraphqlFmtException.class, () -> service.format(invalidIndent));
        assertEquals("INVALID_INDENT", e3.getErrorCode());
        
        String largeGraphql = "query{" + "a".repeat(2000) + "}";
        GraphqlFormatRequest tooLarge = new GraphqlFormatRequest(
                largeGraphql,
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1,
                64
        );
        GraphqlFmtException e4 = assertThrows(GraphqlFmtException.class, () -> service.format(tooLarge));
        assertEquals("INPUT_TOO_LARGE", e4.getErrorCode());
        
        GraphqlFormatRequest unterminatedString = new GraphqlFormatRequest(
                "query{user(name:\"John}",
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtException e5 = assertThrows(GraphqlFmtException.class, () -> service.format(unterminatedString));
        assertEquals("TRUNCATED_INPUT", e5.getErrorCode());
        
        GraphqlFormatRequest invalidChar = new GraphqlFormatRequest(
                "query{user^id}",
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                64
        );
        GraphqlFmtException e6 = assertThrows(GraphqlFmtException.class, () -> service.format(invalidChar));
        assertEquals("INVALID_CHARACTER", e6.getErrorCode());
    }

    @Test
    void testNestingDepthLimit() {
        String deepNesting = "query" + "{a".repeat(70) + "}".repeat(70);
        
        GraphqlFormatRequest request = new GraphqlFormatRequest(
                deepNesting.toString(),
                GraphqlFormatRequest.IndentType.SPACE,
                2,
                GraphqlFormatRequest.CommentPolicy.KEEP_ALL,
                GraphqlFormatRequest.DescriptionPolicy.KEEP,
                1024,
                50
        );
        GraphqlFmtException e = assertThrows(GraphqlFmtException.class, () -> service.format(request));
        assertEquals("NESTING_TOO_DEEP", e.getErrorCode());
    }

    @Test
    void testDeterministicOutput() {
        String input = "query{user(id:1){name age email}}";
        
        GraphqlFormatRequest request1 = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result1 = service.format(request1);
        
        GraphqlFormatRequest request2 = GraphqlFormatRequest.withDefaults(input);
        GraphqlFmtResult result2 = service.format(request2);
        
        assertEquals(result1.output(), result2.output());
    }
}
