package com.devtools.jsfmt;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class JsToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_TRUNCATED_INPUT = "TRUNCATED_INPUT";
    private static final String ERROR_CODE_NESTING_TOO_DEEP = "NESTING_TOO_DEEP";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;
    private static final int DEFAULT_MAX_NESTING_DEPTH = 64;

    private static final Set<String> LICENSE_KEYWORDS = Set.of(
            "license", "copyright", "mit", "gpl", "apache", "bsd", "mpl", "lgpl", "(c)", "©", "author"
    );

    private static final Set<String> RESERVED_KEYWORDS = Set.of(
            "break", "case", "catch", "class", "const", "continue", "debugger", "default",
            "delete", "do", "else", "export", "extends", "finally", "for", "function",
            "if", "import", "in", "instanceof", "new", "return", "super", "switch",
            "this", "throw", "try", "typeof", "var", "void", "while", "with", "yield",
            "enum", "implements", "interface", "let", "package", "private", "protected",
            "public", "static", "await", "async", "of"
    );

    public JsToolResult format(JsFormatRequest request) {
        validateFormatRequest(request);
        validateInputSize(request.jsString(), request.maxInputSizeKbOrDefault());

        String js = request.jsString();
        String indent = buildIndent(request.indentTypeOrDefault(), request.indentWidthOrDefault());

        try {
            List<JsToken> tokens = tokenize(js, request.commentPolicyOrDefault());
            String output = formatTokens(tokens, indent, request.quoteStyleOrDefault(), request.quoteProperties());
            return new JsToolResult(output, js.length(), output.length(), JsToolResult.Mode.FORMAT);
        } catch (JsToolException e) {
            throw e;
        } catch (Exception e) {
            throw new JsToolException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to format JavaScript: " + e.getMessage(),
                    truncateForError(js),
                    e
            );
        }
    }

    public JsToolResult compress(JsCompressRequest request) {
        validateCompressRequest(request);
        validateInputSize(request.jsString(), request.maxInputSizeKbOrDefault());

        String js = request.jsString();

        try {
            List<JsToken> tokens = tokenize(js, request.commentPolicyOrDefault());
            String output = compressTokens(tokens, request.quoteStyleOrDefault(), request.aggressiveOptionsOrDefault());
            return new JsToolResult(output, js.length(), output.length(), JsToolResult.Mode.COMPRESS);
        } catch (JsToolException e) {
            throw e;
        } catch (Exception e) {
            throw new JsToolException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to compress JavaScript: " + e.getMessage(),
                    truncateForError(js),
                    e
            );
        }
    }

    private void validateFormatRequest(JsFormatRequest request) {
        if (request == null) {
            throw new JsToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.jsString() == null) {
            throw new JsToolException(ERROR_CODE_NULL_INPUT, "JavaScript string cannot be null", "");
        }
        if (request.jsString().isBlank()) {
            throw new JsToolException(ERROR_CODE_EMPTY_INPUT, "JavaScript string cannot be empty", "");
        }
        if (request.indentType() != null) {
            int indentWidth = request.indentWidth();
            if (indentWidth < MIN_INDENT_WIDTH || indentWidth > MAX_INDENT_WIDTH) {
                throw new JsToolException(
                        ERROR_CODE_INVALID_INDENT,
                        "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                        ""
                );
            }
        }
    }

    private void validateCompressRequest(JsCompressRequest request) {
        if (request == null) {
            throw new JsToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.jsString() == null) {
            throw new JsToolException(ERROR_CODE_NULL_INPUT, "JavaScript string cannot be null", "");
        }
        if (request.jsString().isBlank()) {
            throw new JsToolException(ERROR_CODE_EMPTY_INPUT, "JavaScript string cannot be empty", "");
        }
    }

    private void validateInputSize(String jsString, int maxInputSizeKb) {
        int sizeInBytes = jsString.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int maxBytes = maxInputSizeKb * 1024;
        if (sizeInBytes > maxBytes) {
            throw new JsToolException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + sizeInBytes + " bytes > " + maxBytes + " bytes",
                    truncateForError(jsString)
            );
        }
    }

    private String buildIndent(JsFormatRequest.IndentType type, int width) {
        if (type == JsFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    private String truncateForError(String input) {
        if (input == null) {
            return "";
        }
        if (input.length() <= 60) {
            return input;
        }
        return input.substring(0, 57) + "...";
    }

    private List<JsToken> tokenize(
            String js,
            JsFormatRequest.CommentPolicy commentPolicy
    ) {
        List<JsToken> tokens = new ArrayList<>();
        int pos = 0;
        int len = js.length();
        int line = 1;
        int col = 1;
        int nestingDepth = 0;

        while (pos < len) {
            char c = js.charAt(pos);

            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                boolean hasNewline = false;
                while (pos < len) {
                    char wc = js.charAt(pos);
                    if (wc == '\n') {
                        hasNewline = true;
                        line++;
                        col = 1;
                        pos++;
                    } else if (wc == '\r') {
                        hasNewline = true;
                        if (pos + 1 < len && js.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                        pos++;
                    } else if (wc == ' ' || wc == '\t') {
                        col++;
                        pos++;
                    } else {
                        break;
                    }
                }
                tokens.add(new JsToken(JsTokenType.WHITESPACE, " ", line, col, hasNewline));
                continue;
            }

            if (c == '/' && pos + 1 < len && js.charAt(pos + 1) == '/') {
                int commentStart = pos;
                int commentLine = line;
                int commentCol = col;
                pos += 2;
                col += 2;

                while (pos < len) {
                    char cc = js.charAt(pos);
                    if (cc == '\n' || cc == '\r') {
                        break;
                    }
                    col++;
                    pos++;
                }

                String commentText = js.substring(commentStart, pos);
                if (shouldKeepComment(commentPolicy, true, commentText)) {
                    tokens.add(new JsToken(JsTokenType.LINE_COMMENT, commentText, commentLine, commentCol, false));
                }
                continue;
            }

            if (c == '/' && pos + 1 < len && js.charAt(pos + 1) == '*') {
                int commentStart = pos;
                int commentLine = line;
                int commentCol = col;
                pos += 2;
                col += 2;
                boolean terminated = false;

                while (pos < len) {
                    char cc = js.charAt(pos);
                    if (cc == '*' && pos + 1 < len && js.charAt(pos + 1) == '/') {
                        pos += 2;
                        col += 2;
                        terminated = true;
                        break;
                    }
                    if (cc == '\n') {
                        line++;
                        col = 1;
                    } else if (cc == '\r') {
                        if (pos + 1 < len && js.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                if (!terminated) {
                    throw new JsToolException(
                            ERROR_CODE_TRUNCATED_INPUT,
                            "Unterminated block comment at line " + commentLine,
                            truncateForError(js.substring(commentStart, Math.min(commentStart + 50, js.length())))
                    );
                }

                String commentText = js.substring(commentStart, pos);
                if (shouldKeepComment(commentPolicy, false, commentText)) {
                    tokens.add(new JsToken(JsTokenType.BLOCK_COMMENT, commentText, commentLine, commentCol, false));
                }
                continue;
            }

            if (c == '\'' || c == '"') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                char quoteChar = c;
                pos++;
                col++;
                boolean terminated = false;

                while (pos < len) {
                    char sc = js.charAt(pos);
                    if (sc == '\\') {
                        pos++;
                        col++;
                        if (pos < len) {
                            if (js.charAt(pos) == '\n') {
                                line++;
                                col = 1;
                            } else {
                                col++;
                            }
                            pos++;
                        }
                        continue;
                    }
                    if (sc == quoteChar) {
                        pos++;
                        col++;
                        terminated = true;
                        break;
                    }
                    if (sc == '\n') {
                        throw new JsToolException(
                                ERROR_CODE_TRUNCATED_INPUT,
                                "Unterminated string literal at line " + strLine,
                                truncateForError(js.substring(strStart, Math.min(strStart + 50, js.length())))
                        );
                    }
                    if (sc == '\r') {
                        throw new JsToolException(
                                ERROR_CODE_TRUNCATED_INPUT,
                                "Unterminated string literal at line " + strLine,
                                truncateForError(js.substring(strStart, Math.min(strStart + 50, js.length())))
                        );
                    }
                    col++;
                    pos++;
                }

                if (!terminated) {
                    throw new JsToolException(
                            ERROR_CODE_TRUNCATED_INPUT,
                            "Unterminated string literal at line " + strLine,
                            truncateForError(js.substring(strStart, Math.min(strStart + 50, js.length())))
                    );
                }

                tokens.add(new JsToken(JsTokenType.STRING, js.substring(strStart, pos), strLine, strCol, quoteChar, false));
                continue;
            }

            if (c == '`') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;
                boolean terminated = false;

                while (pos < len) {
                    char sc = js.charAt(pos);
                    if (sc == '\\') {
                        pos++;
                        col++;
                        if (pos < len) {
                            if (js.charAt(pos) == '\n') {
                                line++;
                                col = 1;
                            } else {
                                col++;
                            }
                            pos++;
                        }
                        continue;
                    }
                    if (sc == '`') {
                        pos++;
                        col++;
                        terminated = true;
                        break;
                    }
                    if (sc == '$' && pos + 1 < len && js.charAt(pos + 1) == '{') {
                        nestingDepth++;
                        if (nestingDepth > DEFAULT_MAX_NESTING_DEPTH) {
                            throw new JsToolException(
                                    ERROR_CODE_NESTING_TOO_DEEP,
                                    "Template literal nesting depth exceeds maximum of " + DEFAULT_MAX_NESTING_DEPTH + " at line " + line,
                                    ""
                            );
                        }
                        pos += 2;
                        col += 2;
                        parseTemplateExpression(js, pos, line, col, nestingDepth);
                    }
                    if (sc == '\n') {
                        line++;
                        col = 1;
                    } else if (sc == '\r') {
                        if (pos + 1 < len && js.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                if (!terminated) {
                    throw new JsToolException(
                            ERROR_CODE_TRUNCATED_INPUT,
                            "Unterminated template literal at line " + strLine,
                            truncateForError(js.substring(strStart, Math.min(strStart + 50, js.length())))
                    );
                }

                tokens.add(new JsToken(JsTokenType.TEMPLATE, js.substring(strStart, pos), strLine, strCol, '`', false));
                continue;
            }

            if (c == '0' && pos + 1 < len && (js.charAt(pos + 1) == 'x' || js.charAt(pos + 1) == 'X')) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;
                pos += 2;
                col += 2;
                while (pos < len && isHexDigit(js.charAt(pos))) {
                    col++;
                    pos++;
                }
                if (pos < len && (js.charAt(pos) == 'n')) {
                    pos++;
                    col++;
                }
                tokens.add(new JsToken(JsTokenType.NUMBER, js.substring(numStart, pos), numLine, numCol, false));
                continue;
            }

            if (c == '0' && pos + 1 < len && (js.charAt(pos + 1) == 'o' || js.charAt(pos + 1) == 'O')) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;
                pos += 2;
                col += 2;
                while (pos < len && js.charAt(pos) >= '0' && js.charAt(pos) <= '7') {
                    col++;
                    pos++;
                }
                if (pos < len && (js.charAt(pos) == 'n')) {
                    pos++;
                    col++;
                }
                tokens.add(new JsToken(JsTokenType.NUMBER, js.substring(numStart, pos), numLine, numCol, false));
                continue;
            }

            if (c == '0' && pos + 1 < len && (js.charAt(pos + 1) == 'b' || js.charAt(pos + 1) == 'B')) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;
                pos += 2;
                col += 2;
                while (pos < len && (js.charAt(pos) == '0' || js.charAt(pos) == '1')) {
                    col++;
                    pos++;
                }
                if (pos < len && (js.charAt(pos) == 'n')) {
                    pos++;
                    col++;
                }
                tokens.add(new JsToken(JsTokenType.NUMBER, js.substring(numStart, pos), numLine, numCol, false));
                continue;
            }

            if (c >= '0' && c <= '9' || (c == '.' && pos + 1 < len && js.charAt(pos + 1) >= '0' && js.charAt(pos + 1) <= '9')) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;
                boolean hasDot = false;
                boolean hasExp = false;

                while (pos < len) {
                    char nc = js.charAt(pos);
                    if (nc >= '0' && nc <= '9') {
                        col++;
                        pos++;
                    } else if (nc == '.' && !hasDot && !hasExp) {
                        hasDot = true;
                        col++;
                        pos++;
                    } else if ((nc == 'e' || nc == 'E') && !hasExp) {
                        hasExp = true;
                        col++;
                        pos++;
                        if (pos < len && (js.charAt(pos) == '+' || js.charAt(pos) == '-')) {
                            col++;
                            pos++;
                        }
                    } else if (nc == 'n' && !hasDot && !hasExp) {
                        pos++;
                        col++;
                        break;
                    } else if (nc == '_' && pos > numStart + 1 && pos < len - 1) {
                        col++;
                        pos++;
                    } else {
                        break;
                    }
                }

                tokens.add(new JsToken(JsTokenType.NUMBER, js.substring(numStart, pos), numLine, numCol, false));
                continue;
            }

            if (isIdentifierStart(c)) {
                int idStart = pos;
                int idLine = line;
                int idCol = col;

                while (pos < len && isIdentifierChar(js.charAt(pos))) {
                    char ic = js.charAt(pos);
                    if (ic == '\n') {
                        line++;
                        col = 1;
                    } else if (ic == '\r') {
                        if (pos + 1 < len && js.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }

                String identifier = js.substring(idStart, pos);
                boolean isKeyword = RESERVED_KEYWORDS.contains(identifier);
                tokens.add(new JsToken(
                        isKeyword ? JsTokenType.KEYWORD : JsTokenType.IDENTIFIER,
                        identifier,
                        idLine,
                        idCol,
                        false
                ));
                continue;
            }

            if (c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}') {
                if (c == '(' || c == '[' || c == '{') {
                    nestingDepth++;
                    if (nestingDepth > DEFAULT_MAX_NESTING_DEPTH) {
                        throw new JsToolException(
                                ERROR_CODE_NESTING_TOO_DEEP,
                                "Nesting depth exceeds maximum of " + DEFAULT_MAX_NESTING_DEPTH + " at line " + line,
                                ""
                        );
                    }
                } else {
                    nestingDepth = Math.max(0, nestingDepth - 1);
                }
                tokens.add(new JsToken(JsTokenType.PUNCTUATION, String.valueOf(c), line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == ';') {
                tokens.add(new JsToken(JsTokenType.SEMICOLON, ";", line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == ',' || c == ':' || c == '.' || c == '?') {
                tokens.add(new JsToken(JsTokenType.PUNCTUATION, String.valueOf(c), line, col, false));
                col++;
                pos++;
                continue;
            }

            if (c == '=') {
                if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "===", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "==", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '>') {
                    tokens.add(new JsToken(JsTokenType.ARROW, "=>", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "=", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '!') {
                if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "!==", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "!=", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "!", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '+') {
                if (pos + 1 < len && js.charAt(pos + 1) == '+') {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "++", line, col, false));
                    pos += 2;
                    col += 2;
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "+=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "+", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '-') {
                if (pos + 1 < len && js.charAt(pos + 1) == '-') {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "--", line, col, false));
                    pos += 2;
                    col += 2;
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "-=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "-", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '*') {
                if (pos + 1 < len && js.charAt(pos + 1) == '*') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.ASSIGN, "**=", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "**", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "*=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "*", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '/') {
                if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "/=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "/", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '%') {
                if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "%=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "%", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '<') {
                if (pos + 1 < len && js.charAt(pos + 1) == '<') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.ASSIGN, "<<=", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "<<", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "<=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "<", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '>') {
                if (pos + 1 < len && js.charAt(pos + 1) == '>') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.ASSIGN, ">>=", line, col, false));
                        pos += 3;
                        col += 3;
                    } else if (pos + 2 < len && js.charAt(pos + 2) == '>' && js.charAt(pos + 1) == '>') {
                        if (pos + 3 < len && js.charAt(pos + 3) == '=') {
                            tokens.add(new JsToken(JsTokenType.ASSIGN, ">>>=", line, col, false));
                            pos += 4;
                            col += 4;
                        } else {
                            tokens.add(new JsToken(JsTokenType.OPERATOR, ">>>", line, col, false));
                            pos += 3;
                            col += 3;
                        }
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, ">>", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, ">=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, ">", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '&') {
                if (pos + 1 < len && js.charAt(pos + 1) == '&') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.ASSIGN, "&&=", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "&&", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "&=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "&", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '|') {
                if (pos + 1 < len && js.charAt(pos + 1) == '|') {
                    if (pos + 2 < len && js.charAt(pos + 2) == '=') {
                        tokens.add(new JsToken(JsTokenType.ASSIGN, "||=", line, col, false));
                        pos += 3;
                        col += 3;
                    } else {
                        tokens.add(new JsToken(JsTokenType.OPERATOR, "||", line, col, false));
                        pos += 2;
                        col += 2;
                    }
                } else if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "|=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "|", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '^') {
                if (pos + 1 < len && js.charAt(pos + 1) == '=') {
                    tokens.add(new JsToken(JsTokenType.ASSIGN, "^=", line, col, false));
                    pos += 2;
                    col += 2;
                } else {
                    tokens.add(new JsToken(JsTokenType.OPERATOR, "^", line, col, false));
                    pos++;
                    col++;
                }
                continue;
            }

            if (c == '~') {
                tokens.add(new JsToken(JsTokenType.OPERATOR, "~", line, col, false));
                pos++;
                col++;
                continue;
            }

            tokens.add(new JsToken(JsTokenType.PUNCTUATION, String.valueOf(c), line, col, false));
            col++;
            pos++;
        }

        return tokens;
    }

    private void parseTemplateExpression(
            String js,
            int startPos,
            int startLine,
            int startCol,
            int nestingDepth
    ) {
        int pos = startPos;
        int line = startLine;
        int col = startCol;

        while (pos < js.length()) {
            char c = js.charAt(pos);

            if (c == '{') {
                nestingDepth++;
                if (nestingDepth > DEFAULT_MAX_NESTING_DEPTH) {
                    throw new JsToolException(
                            ERROR_CODE_NESTING_TOO_DEEP,
                            "Template expression nesting depth exceeds maximum of " + DEFAULT_MAX_NESTING_DEPTH + " at line " + line,
                            ""
                    );
                }
                pos++;
                col++;
            } else if (c == '}') {
                nestingDepth--;
                if (nestingDepth <= 0) {
                    return;
                }
                pos++;
                col++;
            } else if (c == '\n') {
                line++;
                col = 1;
                pos++;
            } else if (c == '\r') {
                if (pos + 1 < js.length() && js.charAt(pos + 1) == '\n') {
                    pos++;
                }
                line++;
                col = 1;
                pos++;
            } else {
                col++;
                pos++;
            }
        }

        throw new JsToolException(
                ERROR_CODE_TRUNCATED_INPUT,
                "Unterminated template expression at line " + startLine,
                ""
        );
    }

    private boolean shouldKeepComment(
            JsFormatRequest.CommentPolicy policy,
            boolean isLineComment,
            String commentText
    ) {
        switch (policy) {
            case KEEP_ALL:
                return true;
            case REMOVE_ALL:
                return false;
            case KEEP_LICENSE:
                return isLicenseComment(commentText);
            case KEEP_SOURCEMAP:
                return isSourcemapComment(commentText);
            case KEEP_LICENSE_AND_SOURCEMAP:
            default:
                return isLicenseComment(commentText) || isSourcemapComment(commentText);
        }
    }

    private boolean isLicenseComment(String comment) {
        if (comment.startsWith("/*!")) {
            return true;
        }
        String lower = comment.toLowerCase(Locale.ROOT);
        for (String keyword : LICENSE_KEYWORDS) {
            if (lower.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private boolean isSourcemapComment(String comment) {
        String trimmed = comment.trim();
        return trimmed.contains("# sourceMappingURL=") || trimmed.contains("sourceMappingURL=");
    }

    private boolean isIdentifierStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c == '$' || c >= 0x80;
    }

    private boolean isIdentifierChar(char c) {
        return isIdentifierStart(c) || (c >= '0' && c <= '9');
    }

    private boolean isHexDigit(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f')
                || (c >= 'A' && c <= 'F');
    }

    private String formatTokens(
            List<JsToken> tokens,
            String indent,
            JsFormatRequest.QuoteStyle quoteStyle,
            boolean quoteProperties
    ) {
        StringBuilder output = new StringBuilder();
        int depth = 0;
        boolean atLineStart = true;

        for (int i = 0; i < tokens.size(); i++) {
            JsToken token = tokens.get(i);
            JsToken prevToken = i > 0 ? tokens.get(i - 1) : null;
            JsToken nextToken = i + 1 < tokens.size() ? tokens.get(i + 1) : null;

            if (token.type() == JsTokenType.WHITESPACE) {
                continue;
            }

            if (token.type() == JsTokenType.LINE_COMMENT) {
                if (!atLineStart) {
                    output.append("\n");
                }
                output.append(indent.repeat(depth));
                output.append(token.text());
                output.append("\n");
                atLineStart = true;
                continue;
            }

            if (token.type() == JsTokenType.BLOCK_COMMENT) {
                if (!atLineStart) {
                    output.append("\n");
                }
                output.append(indent.repeat(depth));
                String[] commentLines = token.text().split("\n");
                for (int j = 0; j < commentLines.length; j++) {
                    output.append(commentLines[j]);
                    if (j < commentLines.length - 1) {
                        output.append("\n");
                    }
                }
                output.append("\n");
                atLineStart = true;
                continue;
            }

            String tokenText = getTokenText(token, quoteStyle, quoteProperties, false);

            switch (token.type()) {
                case PUNCTUATION:
                    if (token.text().equals("{")) {
                        if (!atLineStart) {
                            output.append(" ");
                        }
                        output.append("{");
                        depth++;
                        output.append("\n");
                        atLineStart = true;
                    } else if (token.text().equals("}")) {
                        if (!atLineStart) {
                            output.append("\n");
                        }
                        depth = Math.max(0, depth - 1);
                        output.append(indent.repeat(depth));
                        output.append("}");
                        atLineStart = false;
                    } else if (token.text().equals("[")) {
                        output.append("[");
                    } else if (token.text().equals("]")) {
                        output.append("]");
                    } else if (token.text().equals("(")) {
                        output.append("(");
                    } else if (token.text().equals(")")) {
                        output.append(")");
                    } else if (token.text().equals(":")) {
                        output.append(": ");
                        atLineStart = false;
                    } else if (token.text().equals(",")) {
                        output.append(",\n");
                        atLineStart = true;
                    } else if (token.text().equals(".")) {
                        output.append(".");
                    } else if (token.text().equals("?")) {
                        output.append(" ? ");
                    }
                    break;

                case SEMICOLON:
                    output.append(";");
                    if (nextToken != null && nextToken.type() != JsTokenType.PUNCTUATION
                            && !nextToken.text().equals("}")) {
                        output.append("\n");
                        atLineStart = true;
                    }
                    break;

                case OPERATOR:
                case ASSIGN:
                case ARROW:
                    if (!atLineStart && prevToken != null
                            && prevToken.type() != JsTokenType.WHITESPACE
                            && prevToken.type() != JsTokenType.LINE_COMMENT
                            && prevToken.type() != JsTokenType.BLOCK_COMMENT) {
                        output.append(" ");
                    }
                    output.append(tokenText);
                    if (nextToken != null && nextToken.type() != JsTokenType.WHITESPACE
                            && nextToken.type() != JsTokenType.LINE_COMMENT
                            && nextToken.type() != JsTokenType.BLOCK_COMMENT) {
                        output.append(" ");
                    }
                    atLineStart = false;
                    break;

                case STRING:
                case TEMPLATE:
                case NUMBER:
                case IDENTIFIER:
                case KEYWORD:
                    if (atLineStart) {
                        output.append(indent.repeat(depth));
                        atLineStart = false;
                    } else if (needsFormatSpaceBefore(token, prevToken, nextToken)) {
                        output.append(" ");
                    }
                    output.append(tokenText);
                    break;

                default:
                    if (atLineStart) {
                        output.append(indent.repeat(depth));
                        atLineStart = false;
                    }
                    output.append(tokenText);
                    break;
            }
        }

        return output.toString().trim();
    }

    private boolean needsFormatSpaceBefore(
            JsToken current,
            JsToken prev,
            JsToken next
    ) {
        if (prev == null) {
            return false;
        }

        JsTokenType prevType = prev.type();
        String prevText = prev.text();
        JsTokenType currType = current.type();
        String currText = current.text();

        if (prevType == JsTokenType.PUNCTUATION || prevType == JsTokenType.SEMICOLON) {
            if (prevText.equals(".") || prevText.equals("(") || prevText.equals("[")
                    || prevText.equals("{") || prevText.equals(":") || prevText.equals("?")
                    || prevText.equals(",") || prevText.equals(";")) {
                return false;
            }
            if (prevText.equals("}") || prevText.equals(")") || prevText.equals("]")) {
                return true;
            }
        }

        if (prevType == JsTokenType.KEYWORD && currType == JsTokenType.KEYWORD) {
            return true;
        }

        if (prevType == JsTokenType.KEYWORD && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.KEYWORD) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.NUMBER && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.NUMBER) {
            return true;
        }

        if (prevType == JsTokenType.STRING && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.STRING) {
            return true;
        }

        return false;
    }

    private String compressTokens(
            List<JsToken> tokens,
            JsCompressRequest.QuoteStyle quoteStyle,
            JsCompressRequest.AggressiveOptions options
    ) {
        StringBuilder output = new StringBuilder();
        boolean afterStatementEnd = false;

        for (int i = 0; i < tokens.size(); i++) {
            JsToken token = tokens.get(i);
            JsToken prevToken = i > 0 ? tokens.get(i - 1) : null;
            JsToken nextToken = i + 1 < tokens.size() ? tokens.get(i + 1) : null;

            if (token.type() == JsTokenType.WHITESPACE) {
                continue;
            }

            if (token.type() == JsTokenType.LINE_COMMENT || token.type() == JsTokenType.BLOCK_COMMENT) {
                if (!output.isEmpty() && isSourcemapComment(token.text())) {
                    output.append(";");
                }
                output.append(token.text());
                continue;
            }

            if (token.type() == JsTokenType.SEMICOLON) {
                if (nextToken != null && (nextToken.text().equals("}") || nextToken.text().equals(";"))) {
                    continue;
                }
                output.append(";");
                afterStatementEnd = true;
                continue;
            }

            String tokenText = getTokenText(token, quoteStyle, false, true);

            if (needsCompressSpaceBefore(token, prevToken, nextToken, afterStatementEnd)) {
                output.append(" ");
            }

            output.append(tokenText);
            afterStatementEnd = false;
        }

        String result = output.toString();
        result = result.replace(";;", ";");
        return result;
    }

    private boolean needsCompressSpaceBefore(
            JsToken current,
            JsToken prev,
            JsToken next,
            boolean afterStatementEnd
    ) {
        if (prev == null) {
            return false;
        }

        JsTokenType prevType = prev.type();
        String prevText = prev.text();
        JsTokenType currType = current.type();
        String currText = current.text();

        if (prevType == JsTokenType.WHITESPACE
                || prevType == JsTokenType.LINE_COMMENT
                || prevType == JsTokenType.BLOCK_COMMENT) {
            return false;
        }

        if (prevType == JsTokenType.SEMICOLON) {
            return false;
        }

        if (prevText.equals(";")) {
            return false;
        }

        if (afterStatementEnd && currType == JsTokenType.KEYWORD
                && ("return".equals(currText) || "throw".equals(currText)
                || "delete".equals(currText) || "void".equals(currText)
                || "typeof".equals(currText) || "new".equals(currText)
                || "in".equals(currText) || "instanceof".equals(currText))) {
            return true;
        }

        if (prevType == JsTokenType.PUNCTUATION) {
            if (prevText.equals("}")) {
                if (currType == JsTokenType.KEYWORD
                        && !("else".equals(currText) || "catch".equals(currText)
                        || "finally".equals(currText) || "while".equals(currText))) {
                    return true;
                }
                if (currType == JsTokenType.IDENTIFIER || currType == JsTokenType.KEYWORD) {
                    return true;
                }
                if (currText.equals("(")) {
                    return true;
                }
                if (currText.equals("[") || currText.equals("{")) {
                    return false;
                }
                return true;
            }
            return false;
        }

        if (prevType == JsTokenType.KEYWORD && currType == JsTokenType.KEYWORD) {
            return true;
        }

        if (prevType == JsTokenType.KEYWORD && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.KEYWORD) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.NUMBER && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.STRING && currType == JsTokenType.IDENTIFIER) {
            return true;
        }

        if (prevType == JsTokenType.IDENTIFIER && currType == JsTokenType.STRING) {
            return true;
        }

        if (prevType == JsTokenType.NUMBER && currType == JsTokenType.KEYWORD) {
            return true;
        }

        if (currType == JsTokenType.OPERATOR) {
            if (prevType == JsTokenType.IDENTIFIER
                    || prevType == JsTokenType.NUMBER
                    || prevType == JsTokenType.STRING
                    || prevType == JsTokenType.TEMPLATE
                    || prevType == JsTokenType.KEYWORD) {
                return true;
            }
            if (prevType == JsTokenType.PUNCTUATION) {
                if (prevText.equals("}") || prevText.equals(")") || prevText.equals("]")) {
                    return true;
                }
            }
        }

        if (prevType == JsTokenType.OPERATOR) {
            if (currType == JsTokenType.IDENTIFIER
                    || currType == JsTokenType.NUMBER
                    || currType == JsTokenType.STRING
                    || currType == JsTokenType.TEMPLATE
                    || currType == JsTokenType.KEYWORD) {
                return true;
            }
            if (currType == JsTokenType.PUNCTUATION
                    && (currText.equals("(") || currText.equals("[") || currText.equals("{"))) {
                return true;
            }
        }

        if (currType == JsTokenType.ASSIGN || currType == JsTokenType.ARROW) {
            return true;
        }

        if (prevType == JsTokenType.ASSIGN || prevType == JsTokenType.ARROW) {
            return true;
        }

        return false;
    }

    private String getTokenText(
            JsToken token,
            Object quoteStyle,
            boolean quoteProperties,
            boolean forCompress
    ) {
        if (token.type() == JsTokenType.STRING && token.quoteChar() != null) {
            return transformQuotes(token.text(), token.quoteChar(), quoteStyle);
        }
        return token.text();
    }

    private String transformQuotes(String text, char originalQuote, Object quoteStyle) {
        if (quoteStyle == JsFormatRequest.QuoteStyle.PRESERVE) {
            return text;
        }

        char targetQuote = originalQuote;

        if (quoteStyle == JsFormatRequest.QuoteStyle.SINGLE
                || quoteStyle == JsCompressRequest.QuoteStyle.SINGLE) {
            targetQuote = '\'';
        } else if (quoteStyle == JsFormatRequest.QuoteStyle.DOUBLE
                || quoteStyle == JsCompressRequest.QuoteStyle.DOUBLE) {
            targetQuote = '"';
        } else if (quoteStyle == JsCompressRequest.QuoteStyle.SHORTEST) {
            int singleQuotes = countChar(text, '\'') - (originalQuote == '\'' ? 1 : 0);
            int doubleQuotes = countChar(text, '"') - (originalQuote == '"' ? 1 : 0);
            if (singleQuotes < doubleQuotes) {
                targetQuote = '\'';
            } else if (doubleQuotes < singleQuotes) {
                targetQuote = '"';
            }
        }

        if (targetQuote == originalQuote) {
            return text;
        }

        return convertQuotes(text, originalQuote, targetQuote);
    }

    private int countChar(String text, char c) {
        int count = 0;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (ch == '\\') {
                escaped = true;
                continue;
            }
            if (ch == c) {
                count++;
            }
        }
        return count;
    }

    private String convertQuotes(String text, char fromQuote, char toQuote) {
        StringBuilder result = new StringBuilder();
        boolean escaped = false;

        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);

            if (i == 0 || i == text.length() - 1) {
                if (c == fromQuote) {
                    result.append(toQuote);
                    continue;
                }
            }

            if (escaped) {
                if (c == fromQuote) {
                    result.append(fromQuote);
                } else if (c == toQuote) {
                    result.append('\\').append(toQuote);
                } else {
                    result.append('\\').append(c);
                }
                escaped = false;
                continue;
            }

            if (c == '\\') {
                escaped = true;
                continue;
            }

            if (c == fromQuote) {
                result.append('\\').append(toQuote);
                continue;
            }

            if (c == toQuote) {
                result.append('\\').append(toQuote);
                continue;
            }

            result.append(c);
        }

        return result.toString();
    }

    private enum JsTokenType {
        WHITESPACE,
        LINE_COMMENT,
        BLOCK_COMMENT,
        STRING,
        TEMPLATE,
        NUMBER,
        IDENTIFIER,
        KEYWORD,
        PUNCTUATION,
        SEMICOLON,
        OPERATOR,
        ASSIGN,
        ARROW
    }

    private record JsToken(
            JsTokenType type,
            String text,
            int line,
            int column,
            Character quoteChar,
            boolean hasNewline
    ) {
        JsToken(JsTokenType type, String text, int line, int column, boolean hasNewline) {
            this(type, text, line, column, null, hasNewline);
        }
    }
}
