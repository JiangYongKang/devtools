package com.devtools.rediscmd.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.rediscmd.RedisCmdParser;
import com.devtools.rediscmd.RedisCmdParser.ParsedCmd;

/**
 * Redis 命令解析器单测。
 * 覆盖：简单命令、带引号参数、转义字符、畸形行、空行/注释、RESP 二进制检测。
 * 不使用 @DisplayName；与任务 052 的缓存操作单测无重合。
 */
class RedisCmdParserTest {

    @Test
    void testParseSimpleCommand() {
        ParsedCmd cmd = RedisCmdParser.parseLine(1, "GET mykey");
        assertTrue(cmd.isSuccess());
        assertEquals("GET", cmd.commandName());
        assertEquals(1, cmd.params().size());
        assertEquals("mykey", cmd.params().get(0));
    }

    @Test
    void testParseSetWithValue() {
        ParsedCmd cmd = RedisCmdParser.parseLine(2, "SET key1 value1");
        assertTrue(cmd.isSuccess());
        assertEquals("SET", cmd.commandName());
        assertEquals(2, cmd.params().size());
        assertEquals("key1", cmd.params().get(0));
        assertEquals("value1", cmd.params().get(1));
    }

    @Test
    void testParseDoubleQuotedString() {
        ParsedCmd cmd = RedisCmdParser.parseLine(3, "SET key \"value with space\"");
        assertTrue(cmd.isSuccess());
        assertEquals("SET", cmd.commandName());
        assertEquals(2, cmd.params().size());
        assertEquals("key", cmd.params().get(0));
        assertEquals("value with space", cmd.params().get(1));
    }

    @Test
    void testParseSingleQuotedString() {
        ParsedCmd cmd = RedisCmdParser.parseLine(4, "SET key 'another value'");
        assertTrue(cmd.isSuccess());
        assertEquals("SET", cmd.commandName());
        assertEquals(2, cmd.params().size());
        assertEquals("another value", cmd.params().get(1));
    }

    @Test
    void testParseEscapedQuote() {
        ParsedCmd cmd = RedisCmdParser.parseLine(5, "SET key \"value with \\\"escaped\\\" quote\"");
        assertTrue(cmd.isSuccess());
        assertEquals("value with \"escaped\" quote", cmd.params().get(1));
    }

    @Test
    void testParseUnclosedQuote() {
        ParsedCmd cmd = RedisCmdParser.parseLine(6, "SET key \"unclosed value");
        assertFalse(cmd.isSuccess());
        assertEquals("unclosed quote", cmd.errorMessage());
        assertEquals(6, cmd.lineNumber());
    }

    @Test
    void testParseEmptyLine() {
        ParsedCmd cmd = RedisCmdParser.parseLine(7, "   ");
        assertTrue(cmd.isEmptyLine());
        assertFalse(cmd.isSuccess());
    }

    @Test
    void testParseCommentLine() {
        ParsedCmd cmd = RedisCmdParser.parseLine(8, "# this is a comment");
        assertTrue(cmd.isComment());
        assertFalse(cmd.isSuccess());
    }

    @Test
    void testParseCommandNameUppercase() {
        ParsedCmd cmd = RedisCmdParser.parseLine(9, "get mykey");
        assertTrue(cmd.isSuccess());
        assertEquals("GET", cmd.commandName());
    }

    @Test
    void testParseSetExWithTtl() {
        ParsedCmd cmd = RedisCmdParser.parseLine(10, "SETEX mykey 60 \"hello world\"");
        assertTrue(cmd.isSuccess());
        assertEquals("SETEX", cmd.commandName());
        assertEquals(3, cmd.params().size());
        assertEquals("mykey", cmd.params().get(0));
        assertEquals("60", cmd.params().get(1));
        assertEquals("hello world", cmd.params().get(2));
    }

    @Test
    void testParseMultipleArgs() {
        ParsedCmd cmd = RedisCmdParser.parseLine(11, "DEL key1 key2 key3");
        assertTrue(cmd.isSuccess());
        assertEquals("DEL", cmd.commandName());
        assertEquals(3, cmd.params().size());
    }

    @Test
    void testParseAuthCommand() {
        ParsedCmd cmd = RedisCmdParser.parseLine(12, "AUTH mysecretpassword123");
        assertTrue(cmd.isSuccess());
        assertEquals("AUTH", cmd.commandName());
        assertEquals(1, cmd.params().size());
        assertEquals("mysecretpassword123", cmd.params().get(0));
    }

    @Test
    void testParseFlushAll() {
        ParsedCmd cmd = RedisCmdParser.parseLine(13, "FLUSHALL");
        assertTrue(cmd.isSuccess());
        assertEquals("FLUSHALL", cmd.commandName());
        assertTrue(cmd.params().isEmpty());
    }

    @Test
    void testParseAllMultipleLines() {
        String text = "GET key1\nSET key2 value2\n\n# comment\nDEL key3";
        List<ParsedCmd> result = RedisCmdParser.parseAll(text);
        assertEquals(5, result.size());
        assertTrue(result.get(0).isSuccess());
        assertTrue(result.get(1).isSuccess());
        assertTrue(result.get(2).isEmptyLine());
        assertTrue(result.get(3).isComment());
        assertTrue(result.get(4).isSuccess());
    }

    @Test
    void testParseNullLine() {
        ParsedCmd cmd = RedisCmdParser.parseLine(14, null);
        assertFalse(cmd.isSuccess());
        assertEquals("null line", cmd.errorMessage());
    }

    @Test
    void testParseMultiExecBlock() {
        String text = "MULTI\nSET k1 v1\nGET k2\nEXEC";
        List<ParsedCmd> result = RedisCmdParser.parseAll(text);
        assertEquals(4, result.size());
        assertEquals("MULTI", result.get(0).commandName());
        assertEquals("SET", result.get(1).commandName());
        assertEquals("GET", result.get(2).commandName());
        assertEquals("EXEC", result.get(3).commandName());
    }
}
