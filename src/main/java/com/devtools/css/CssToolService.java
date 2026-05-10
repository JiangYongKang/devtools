package com.devtools.css;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class CssToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;
    private static final int MAX_INPUT_LENGTH = 1024 * 1024;

    private static final Set<String> LICENSE_KEYWORDS = Set.of(
            "license", "copyright", "mit", "gpl", "apache", "bsd", "mpl", "lgpl", "(c)", "©", "author"
    );

    public CssToolResult format(CssFormatRequest request) {
        validateFormatRequest(request);
        String css = request.cssString();
        String indent = buildIndent(request.indentType(), request.indentWidth());
        CssFormatRequest.CommentPolicy commentPolicy = request.commentPolicy();

        try {
            List<CssToken> tokens = tokenizeWithComments(css);
            tokens = filterComments(tokens, commentPolicy);
            String output = formatTokens(tokens, indent);
            return new CssToolResult(output);
        } catch (CssToolException e) {
            throw e;
        } catch (Exception e) {
            throw new CssToolException(ERROR_CODE_PARSE_FAILED, "Failed to format CSS: " + e.getMessage(), "", e);
        }
    }

    public CssToolResult compress(CssCompressRequest request) {
        validateCompressRequest(request);
        String css = request.cssString();
        CssFormatRequest.CommentPolicy commentPolicy = request.commentPolicy();
        CssCompressRequest.AggressiveOptions aggressive = request.aggressiveOptions();

        try {
            List<CssToken> tokens = tokenizeWithComments(css);
            tokens = filterComments(tokens, commentPolicy);
            String output = compressTokens(tokens, aggressive);
            return new CssToolResult(output);
        } catch (CssToolException e) {
            throw e;
        } catch (Exception e) {
            throw new CssToolException(ERROR_CODE_PARSE_FAILED, "Failed to compress CSS: " + e.getMessage(), "", e);
        }
    }

    private void validateFormatRequest(CssFormatRequest request) {
        if (request == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.cssString() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "CSS string cannot be null", "");
        }
        if (request.cssString().isBlank()) {
            throw new CssToolException(ERROR_CODE_EMPTY_INPUT, "CSS string cannot be empty", "");
        }
        if (request.cssString().length() > MAX_INPUT_LENGTH) {
            throw new CssToolException(ERROR_CODE_INPUT_TOO_LARGE,
                    "CSS string exceeds maximum length of " + MAX_INPUT_LENGTH + " characters", "");
        }
        if (request.indentType() == null) {
            throw new CssToolException(ERROR_CODE_INVALID_INDENT, "Indent type cannot be null", "");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new CssToolException(ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH, "");
        }
        if (request.commentPolicy() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
        if (request.lineWidthPolicy() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Line width policy cannot be null", "");
        }
    }

    private void validateCompressRequest(CssCompressRequest request) {
        if (request == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.cssString() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "CSS string cannot be null", "");
        }
        if (request.cssString().isBlank()) {
            throw new CssToolException(ERROR_CODE_EMPTY_INPUT, "CSS string cannot be empty", "");
        }
        if (request.cssString().length() > MAX_INPUT_LENGTH) {
            throw new CssToolException(ERROR_CODE_INPUT_TOO_LARGE,
                    "CSS string exceeds maximum length of " + MAX_INPUT_LENGTH + " characters", "");
        }
        if (request.commentPolicy() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
        if (request.aggressiveOptions() == null) {
            throw new CssToolException(ERROR_CODE_NULL_INPUT, "Aggressive options cannot be null", "");
        }
    }

    private String buildIndent(CssFormatRequest.IndentType type, int width) {
        if (type == CssFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    private List<CssToken> tokenizeWithComments(String css) {
        List<CssToken> tokens = new ArrayList<>();
        int pos = 0;
        int len = css.length();
        int line = 1;
        int col = 1;

        while (pos < len) {
            char c = css.charAt(pos);

            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                if (c == '\n') {
                    line++;
                    col = 1;
                } else if (c == '\r') {
                    if (pos + 1 < len && css.charAt(pos + 1) == '\n') {
                        pos++;
                    }
                    line++;
                    col = 1;
                } else {
                    col++;
                }
                pos++;
                continue;
            }

            if (c == '/' && pos + 1 < len && css.charAt(pos + 1) == '*') {
                int commentStart = pos;
                int commentLine = line;
                int commentCol = col;
                pos += 2;
                col += 2;
                while (pos < len) {
                    if (css.charAt(pos) == '*' && pos + 1 < len && css.charAt(pos + 1) == '/') {
                        pos += 2;
                        col += 2;
                        String commentText = css.substring(commentStart, pos);
                        tokens.add(new CssToken(CssTokenType.COMMENT, commentText, commentLine, commentCol));
                        break;
                    }
                    if (css.charAt(pos) == '\n') {
                        line++;
                        col = 1;
                    } else if (css.charAt(pos) == '\r') {
                        if (pos + 1 < len && css.charAt(pos + 1) == '\n') {
                            pos++;
                        }
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                continue;
            }

            if (c == '"') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;
                while (pos < len) {
                    if (css.charAt(pos) == '\\') {
                        pos++;
                        col++;
                        if (pos < len) {
                            if (css.charAt(pos) == '\n') {
                                line++;
                                col = 1;
                            } else {
                                col++;
                            }
                            pos++;
                        }
                        continue;
                    }
                    if (css.charAt(pos) == '"') {
                        pos++;
                        col++;
                        tokens.add(new CssToken(CssTokenType.STRING, css.substring(strStart, pos), strLine, strCol));
                        break;
                    }
                    if (css.charAt(pos) == '\n') {
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                continue;
            }

            if (c == '\'') {
                int strStart = pos;
                int strLine = line;
                int strCol = col;
                pos++;
                col++;
                while (pos < len) {
                    if (css.charAt(pos) == '\\') {
                        pos++;
                        col++;
                        if (pos < len) {
                            if (css.charAt(pos) == '\n') {
                                line++;
                                col = 1;
                            } else {
                                col++;
                            }
                            pos++;
                        }
                        continue;
                    }
                    if (css.charAt(pos) == '\'') {
                        pos++;
                        col++;
                        tokens.add(new CssToken(CssTokenType.STRING, css.substring(strStart, pos), strLine, strCol));
                        break;
                    }
                    if (css.charAt(pos) == '\n') {
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                continue;
            }

            boolean isDashIdentifierStart = c == '-' && pos + 1 < len && (css.charAt(pos + 1) == '-'
                    || Character.isLetter(css.charAt(pos + 1)));
            if (isIdentifierStart(c) || isDashIdentifierStart || c == '.' || c == '#') {
                int idStart = pos;
                int idLine = line;
                int idCol = col;
                while (pos < len && isIdentifierChar(css.charAt(pos))) {
                    if (css.charAt(pos) == '\n') {
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                String text = css.substring(idStart, pos);
                tokens.add(new CssToken(CssTokenType.IDENTIFIER, text, idLine, idCol));
                continue;
            }

            boolean isNegativeNumber = false;
            if (c == '-' && pos + 1 < len && css.charAt(pos + 1) >= '0' && css.charAt(pos + 1) <= '9') {
                int checkPos = pos - 1;
                while (checkPos >= 0) {
                    char ch = css.charAt(checkPos);
                    if (ch != ' ' && ch != '\t' && ch != '\n' && ch != '\r') {
                        break;
                    }
                    checkPos--;
                }
                char prevChar = checkPos >= 0 ? css.charAt(checkPos) : ' ';
                isNegativeNumber = prevChar == '(' || prevChar == ',' || prevChar == ':'
                        || prevChar == '+' || prevChar == '-' || prevChar == '*' || prevChar == '/'
                        || checkPos < 0;
            }

            if ((c >= '0' && c <= '9') || isNegativeNumber) {
                int numStart = pos;
                int numLine = line;
                int numCol = col;
                if (isNegativeNumber) {
                    pos++;
                    col++;
                }
                while (pos < len && (isDigitOrDot(css.charAt(pos)) || css.charAt(pos) == '%'
                        || css.charAt(pos) == 'e' || css.charAt(pos) == 'E'
                        || (css.charAt(pos) == '+' && pos > numStart
                        && (css.charAt(pos - 1) == 'e' || css.charAt(pos - 1) == 'E'))
                        || (css.charAt(pos) == '-' && pos > numStart
                        && (css.charAt(pos - 1) == 'e' || css.charAt(pos - 1) == 'E')))) {
                    if (css.charAt(pos) == '\n') {
                        line++;
                        col = 1;
                    } else {
                        col++;
                    }
                    pos++;
                }
                String text = css.substring(numStart, pos);
                tokens.add(new CssToken(CssTokenType.NUMBER, text, numLine, numCol));
                continue;
            }

            if (c == '{' || c == '}' || c == '(' || c == ')' || c == '[' || c == ']'
                    || c == ';' || c == ',' || c == ':' || c == '~' || c == '!') {
                tokens.add(new CssToken(CssTokenType.PUNCTUATION, String.valueOf(c), line, col));
                pos++;
                col++;
                continue;
            }

            if (c == '>' || c == '<' || c == '=') {
                if (c == '<' && pos + 1 < len && css.charAt(pos + 1) == '=') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, "<=", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                if (c == '>' && pos + 1 < len && css.charAt(pos + 1) == '=') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, ">=", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new CssToken(CssTokenType.PUNCTUATION, String.valueOf(c), line, col));
                pos++;
                col++;
                continue;
            }

            if (c == '+' || c == '-' || c == '*' || c == '/' || c == '&' || c == '|'
                    || c == '^') {
                if (pos + 1 < len && css.charAt(pos + 1) == '=') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, c + "=", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                if (c == '-' && pos + 1 < len && css.charAt(pos + 1) == '>') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, "->", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                if (c == '|' && pos + 1 < len && css.charAt(pos + 1) == '|') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, "||", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                if (c == '&' && pos + 1 < len && css.charAt(pos + 1) == '&') {
                    tokens.add(new CssToken(CssTokenType.PUNCTUATION, "&&", line, col));
                    pos += 2;
                    col += 2;
                    continue;
                }
                tokens.add(new CssToken(CssTokenType.PUNCTUATION, String.valueOf(c), line, col));
                pos++;
                col++;
                continue;
            }

            tokens.add(new CssToken(CssTokenType.PUNCTUATION, String.valueOf(c), line, col));
            pos++;
            col++;
        }

        return tokens;
    }

    private boolean isIdentifierStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_'
                || c == '@' || c >= 0x80;
    }

    private boolean isIdentifierChar(char c) {
        return isIdentifierStart(c) || (c >= '0' && c <= '9') || c == '-'
                || c == '.' || c == '#' || c == '$';
    }

    private boolean isDigitOrDot(char c) {
        return (c >= '0' && c <= '9') || c == '.';
    }

    private List<CssToken> filterComments(List<CssToken> tokens, CssFormatRequest.CommentPolicy policy) {
        if (policy == CssFormatRequest.CommentPolicy.KEEP_ALL) {
            return tokens;
        }

        List<CssToken> filtered = new ArrayList<>();
        for (CssToken token : tokens) {
            if (token.type() != CssTokenType.COMMENT) {
                filtered.add(token);
                continue;
            }

            String comment = token.text();
            boolean keepLicense = policy == CssFormatRequest.CommentPolicy.KEEP_LICENSE
                    || policy == CssFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP;
            boolean keepSourcemap = policy == CssFormatRequest.CommentPolicy.KEEP_SOURCEMAP
                    || policy == CssFormatRequest.CommentPolicy.KEEP_LICENSE_AND_SOURCEMAP;

            boolean isLicense = isLicenseComment(comment);
            boolean isSourcemap = isSourcemapComment(comment);

            if ((keepLicense && isLicense) || (keepSourcemap && isSourcemap)) {
                filtered.add(token);
            }
        }
        return filtered;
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

    private String formatTokens(List<CssToken> tokens, String indent) {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        int parenDepth = 0;
        boolean inCalc = false;
        boolean atLineStart = true;
        int braceDepth = 0;

        for (int i = 0; i < tokens.size(); i++) {
            CssToken token = tokens.get(i);
            CssToken prevToken = (i > 0) ? tokens.get(i - 1) : null;
            CssToken nextToken = (i + 1 < tokens.size()) ? tokens.get(i + 1) : null;

            switch (token.type()) {
                case COMMENT:
                    if (!atLineStart) {
                        sb.append("\n");
                    }
                    sb.append(indent.repeat(depth));
                    sb.append(token.text());
                    sb.append("\n");
                    atLineStart = true;
                    break;

                case PUNCTUATION:
                    String text = token.text();
                    switch (text) {
                        case "{":
                            if (nextToken != null && nextToken.text().equals("}")) {
                                sb.append(" {}");
                                i++;
                                braceDepth++;
                                braceDepth--;
                                if (nextToken != null && ((i + 1 < tokens.size() && tokens.get(i + 1).type() == CssTokenType.IDENTIFIER)
                                        || (i + 1 < tokens.size() && tokens.get(i + 1).text().equals("}")))) {
                                    sb.append("\n");
                                    atLineStart = true;
                                }
                            } else {
                                sb.append(" {\n");
                                depth++;
                                braceDepth++;
                                atLineStart = true;
                            }
                            break;

                        case "}":
                            if (!atLineStart) {
                                sb.append("\n");
                            }
                            depth = Math.max(0, depth - 1);
                            sb.append(indent.repeat(depth));
                            sb.append("}");
                            braceDepth--;
                            if (nextToken != null && nextToken.type() == CssTokenType.IDENTIFIER) {
                                sb.append("\n");
                                atLineStart = true;
                            } else if (nextToken != null && nextToken.text().equals("}")) {
                                sb.append("\n");
                                atLineStart = true;
                            }
                            break;

                        case ";":
                            sb.append(";\n");
                            atLineStart = true;
                            break;

                        case ",":
                            if (parenDepth > 0) {
                                sb.append(", ");
                            } else {
                                sb.append(", ");
                            }
                            break;

                        case ":":
                            if (parenDepth == 0 && braceDepth > 0) {
                                sb.append(": ");
                            } else {
                                sb.append(":");
                            }
                            break;

                        case "(":
                            sb.append("(");
                            parenDepth++;
                            String prevText = (prevToken != null) ? prevToken.text().toLowerCase(Locale.ROOT) : "";
                            if (prevText.equals("calc")) {
                                inCalc = true;
                            }
                            break;

                        case ")":
                            sb.append(")");
                            parenDepth = Math.max(0, parenDepth - 1);
                            if (parenDepth == 0) {
                                inCalc = false;
                            }
                            break;

                        case "[":
                            sb.append("[");
                            parenDepth++;
                            break;

                        case "]":
                            sb.append("]");
                            parenDepth = Math.max(0, parenDepth - 1);
                            break;

                        case "!":
                            sb.append(" !");
                            break;

                        case "+":
                        case "-":
                        case "*":
                        case "/":
                            if (inCalc) {
                                sb.append(" ").append(text).append(" ");
                            } else {
                                sb.append(text);
                            }
                            break;

                        case ">":
                            sb.append(" > ");
                            break;

                        default:
                            sb.append(text);
                            break;
                    }
                    break;

                case STRING:
                case NUMBER:
                case IDENTIFIER:
                    if (atLineStart) {
                        sb.append(indent.repeat(depth));
                        atLineStart = false;
                    } else {
                        boolean needsSpace = needsFormatSpaceBefore(token, prevToken, nextToken, braceDepth, parenDepth);
                        if (needsSpace) {
                            sb.append(" ");
                        }
                    }
                    sb.append(token.text());
                    break;
            }
        }

        return sb.toString().trim();
    }

    private boolean needsFormatSpaceBefore(CssToken token, CssToken prevToken, CssToken nextToken, int braceDepth, int parenDepth) {
        if (prevToken == null) {
            return false;
        }

        String prev = prevToken.text();
        String curr = token.text();
        CssTokenType prevType = prevToken.type();
        CssTokenType currType = token.type();

        if (prevType == CssTokenType.PUNCTUATION) {
            if (prev.equals("!") || prev.equals(";") || prev.equals("{")) {
                return false;
            }
            if (prev.equals(":") || prev.equals(",") || prev.equals("(") || prev.equals("[")
                    || prev.equals(")") || prev.equals("]")) {
                return false;
            }
            if (prev.equals("}")) {
                return true;
            }
            if (prev.equals(">")) {
                return false;
            }
        }

        if (currType == CssTokenType.IDENTIFIER && prevType == CssTokenType.IDENTIFIER) {
            String prevLower = prev.toLowerCase(Locale.ROOT);
            String currLower = curr.toLowerCase(Locale.ROOT);

            if (isLogicalOperator(prevLower) || isLogicalOperator(currLower)) {
                return true;
            }

            if (parenDepth > 0) {
                if (isCalcOperator(prevLower) || isCalcOperator(currLower)) {
                    return false;
                }
                return false;
            }

            if (braceDepth > 0) {
                return false;
            }

            if (prevLower.equals("screen") || prevLower.equals("print") || prevLower.equals("speech") || prevLower.equals("all")) {
                return true;
            }

            if (prev.endsWith(")")) {
                return true;
            }

            return true;
        }

        if (prevType == CssTokenType.NUMBER && currType == CssTokenType.IDENTIFIER) {
            return false;
        }

        if (prevType == CssTokenType.STRING && currType == CssTokenType.IDENTIFIER) {
            return false;
        }

        if (prevType == CssTokenType.IDENTIFIER && currType == CssTokenType.STRING) {
            return false;
        }

        if (currType == CssTokenType.NUMBER) {
            if (prev.equals(":") || prev.equals("(") || prev.equals(",") || prev.equals("[")) {
                return false;
            }
            if (prevType == CssTokenType.NUMBER) {
                return false;
            }
        }

        return false;
    }

    private boolean isCalcOperator(String text) {
        return text.equals("+") || text.equals("-") || text.equals("*") || text.equals("/");
    }

    private boolean isLogicalOperator(String text) {
        return text.equals("and") || text.equals("or") || text.equals("not") || text.equals("only");
    }

    private String compressTokens(List<CssToken> tokens, CssCompressRequest.AggressiveOptions aggressive) {
        StringBuilder sb = new StringBuilder();
        CssTokenType prevType = null;
        String prevText = "";
        int parenDepth = 0;
        int braceDepth = 0;
        boolean inCalc = false;

        for (int i = 0; i < tokens.size(); i++) {
            CssToken token = tokens.get(i);
            CssToken nextToken = (i + 1 < tokens.size()) ? tokens.get(i + 1) : null;

            switch (token.type()) {
                case COMMENT:
                    sb.append(token.text());
                    break;

                case PUNCTUATION:
                    String text = token.text();
                    switch (text) {
                        case "{":
                            sb.append("{");
                            braceDepth++;
                            break;

                        case "}":
                            sb.append("}");
                            braceDepth--;
                            if (nextToken != null && nextToken.type() == CssTokenType.IDENTIFIER
                                    && !nextToken.text().startsWith("@")) {
                                sb.append(" ");
                            }
                            break;

                        case ";":
                            if (nextToken != null && nextToken.text().equals("}")) {
                                break;
                            }
                            if (prevText.equals(";")) {
                                break;
                            }
                            sb.append(";");
                            break;

                        case ",":
                            sb.append(",");
                            break;

                        case ":":
                            sb.append(":");
                            break;

                        case "(":
                            sb.append("(");
                            parenDepth++;
                            if (prevText.equalsIgnoreCase("calc")) {
                                inCalc = true;
                            }
                            break;

                        case ")":
                            sb.append(")");
                            parenDepth--;
                            if (parenDepth == 0) {
                                inCalc = false;
                            }
                            break;

                        case "[":
                            sb.append("[");
                            parenDepth++;
                            break;

                        case "]":
                            sb.append("]");
                            parenDepth--;
                            break;

                        case "!":
                            sb.append("!");
                            break;

                        case "+":
                        case "-":
                        case "*":
                        case "/":
                            if (inCalc) {
                                sb.append(" ").append(text).append(" ");
                            } else {
                                sb.append(text);
                            }
                            break;

                        case ">":
                            sb.append(">");
                            break;

                        default:
                            sb.append(text);
                            break;
                    }
                    break;

                case STRING:
                    sb.append(token.text());
                    break;

                case NUMBER:
                    String num = token.text();
                    if (aggressive.removeTrailingZeros()) {
                        num = removeTrailingZeros(num);
                    }
                    if (aggressive.omitZeroUnits()) {
                        num = omitZeroUnits(num);
                    }
                    if (needsCompressSpaceBefore(prevType, prevText, token.type(), num, nextToken, braceDepth, parenDepth)) {
                        sb.append(" ");
                    }
                    sb.append(num);
                    break;

                case IDENTIFIER:
                    String ident = token.text();
                    if (aggressive.shortenHex() || aggressive.shortenColors()) {
                        ident = shortenHexIfPossible(ident, aggressive);
                    }
                    if (needsCompressSpaceBefore(prevType, prevText, token.type(), ident, nextToken, braceDepth, parenDepth)) {
                        sb.append(" ");
                    }
                    sb.append(ident);
                    break;
            }

            prevType = token.type();
            if (token.type() != CssTokenType.COMMENT) {
                prevText = token.text();
            }
        }

        String result = sb.toString();
        result = result.replace(";;", ";");
        return result;
    }

    private boolean needsCompressSpaceBefore(
            CssTokenType prevType, String prevText,
            CssTokenType currType, String currText,
            CssToken nextToken, int braceDepth, int parenDepth
    ) {
        if (prevType == null) {
            return false;
        }

        String nextText = (nextToken != null) ? nextToken.text() : "";

        if (prevType == CssTokenType.PUNCTUATION) {
            if (prevText.equals("{") || prevText.equals("}") || prevText.equals(";") || prevText.equals("!")
                    || prevText.equals(":") || prevText.equals(",") || prevText.equals("(") || prevText.equals(")")
                    || prevText.equals("[") || prevText.equals("]")) {
                return false;
            }
            if (prevText.equals(">")) {
                return false;
            }
        }

        if (prevText.equals("}")) {
            if (currText.startsWith("@")) {
                return true;
            }
            if (currType == CssTokenType.IDENTIFIER) {
                return true;
            }
            return false;
        }

        if (currType == CssTokenType.IDENTIFIER && prevType == CssTokenType.IDENTIFIER) {
            String prevLower = prevText.toLowerCase(Locale.ROOT);
            String currLower = currText.toLowerCase(Locale.ROOT);

            if (isLogicalOperator(prevLower) || isLogicalOperator(currLower)) {
                return true;
            }

            if (parenDepth > 0) {
                return false;
            }

            if (prevLower.equals("screen") || prevLower.equals("print") || prevLower.equals("speech") || prevLower.equals("all")) {
                return true;
            }
            if (currText.startsWith(":") || currText.startsWith("::") || currText.startsWith("[")) {
                return false;
            }
            if (currText.startsWith(".") || currText.startsWith("#") || currText.startsWith("&")) {
                return false;
            }
            if (prevText.endsWith(")")) {
                return true;
            }
            return true;
        }

        if (prevType == CssTokenType.NUMBER && currType == CssTokenType.IDENTIFIER) {
            return false;
        }

        if (prevType == CssTokenType.IDENTIFIER && currType == CssTokenType.NUMBER) {
            return false;
        }

        return false;
    }

    private String removeTrailingZeros(String num) {
        if (!num.contains(".")) {
            return num;
        }
        Pattern pattern = Pattern.compile("(\\d+)\\.(\\d*?)(0+)([a-z%]*)?$", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(num);
        if (matcher.matches()) {
            String intPart = matcher.group(1);
            String fracPart = matcher.group(2);
            String suffix = matcher.group(4) != null ? matcher.group(4) : "";
            if (fracPart.isEmpty()) {
                return intPart + suffix;
            }
            return intPart + "." + fracPart + suffix;
        }
        return num;
    }

    private String omitZeroUnits(String num) {
        Pattern pattern = Pattern.compile("0+\\.?0*(px|em|rem|%|vh|vw|vmin|vmax|ch|ex|in|cm|mm|pt|pc)$", Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(num);
        if (matcher.matches()) {
            return "0";
        }
        return num;
    }

    private String shortenHexIfPossible(String text, CssCompressRequest.AggressiveOptions aggressive) {
        if (!text.startsWith("#") || text.length() != 7) {
            return text;
        }
        String hex = text.substring(1).toLowerCase(Locale.ROOT);
        if (hex.charAt(0) == hex.charAt(1)
                && hex.charAt(2) == hex.charAt(3)
                && hex.charAt(4) == hex.charAt(5)) {
            return "#" + hex.charAt(0) + hex.charAt(2) + hex.charAt(4);
        }
        return text;
    }

    private enum CssTokenType {
        COMMENT,
        STRING,
        NUMBER,
        IDENTIFIER,
        PUNCTUATION
    }

    private record CssToken(
            CssTokenType type,
            String text,
            int line,
            int column
    ) {
    }
}
