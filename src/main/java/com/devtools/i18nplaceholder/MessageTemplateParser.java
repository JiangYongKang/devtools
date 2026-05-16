package com.devtools.i18nplaceholder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MessageTemplateParser {

    private MessageTemplateParser() {
    }

    /**
     * 解析消息模板，将其转换为可执行的 AST 节点列表。
     * 
     * 实参转字符串边界：
     * - 简单占位符值直接调用 toString()
     * - 数字类型不做本地化格式化，保持原始 toString 输出
     * - null 值显示为字符串 "null"
     * 
     * 线程安全：
     * - 解析器无状态，多线程并发解析安全
     * - 返回的 AST 节点列表不可修改
     * 
     * 语法版本：i18nph-v1
     * - 简单占位符：{name}
     * - 复数选择器：{count, plural, one {...} other {...}}
     * - 性别选择器：{gender, gender, male {...} female {...} other {...}}
     * - 消息引用：{@other.key}
     * 
     * @param template 消息模板字符串
     * @param resourceKey 资源键名（用于诊断定位）
     * @return 解析后的节点列表
     * @throws I18nPlaceholderException 语法错误时抛出
     */
    public static List<AstNode> parse(String template, String resourceKey) {
        if (template == null || template.isEmpty()) {
            return List.of(new TextNode(""));
        }
        return new ParserState(template, resourceKey).parse();
    }

    public sealed interface AstNode permits TextNode, PlaceholderNode, SelectorNode, ReferenceNode {
    }

    public record TextNode(String text) implements AstNode {
    }

    public record PlaceholderNode(String name) implements AstNode {
    }

    public record SelectorNode(
            String variableName,
            String selectorType,
            Map<String, List<AstNode>> branches,
            String defaultBranchKey
    ) implements AstNode {
    }

    public record ReferenceNode(String targetKey) implements AstNode {
    }

    private static class ParserState {
        private final String input;
        private final String resourceKey;
        private int pos;
        private int segmentIndex;

        ParserState(String input, String resourceKey) {
            this.input = input;
            this.resourceKey = resourceKey;
            this.pos = 0;
            this.segmentIndex = 0;
        }

        List<AstNode> parse() {
            List<AstNode> nodes = new ArrayList<>();
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (c == '{') {
                    nodes.add(parsePlaceholderOrSelector());
                    segmentIndex++;
                } else if (c == '}') {
                    throw new I18nPlaceholderException(
                            I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                            "Unexpected closing brace",
                            String.format("Resource key: %s, segment: %d, position: %d",
                                    resourceKey, segmentIndex, pos)
                    );
                } else {
                    nodes.add(parseText());
                }
            }
            return nodes;
        }

        private TextNode parseText() {
            int start = pos;
            while (pos < input.length() && input.charAt(pos) != '{') {
                pos++;
            }
            return new TextNode(input.substring(start, pos));
        }

        private AstNode parsePlaceholderOrSelector() {
            pos++;
            skipWhitespace();

            if (pos < input.length() && input.charAt(pos) == '@') {
                pos++;
                return parseReference();
            }

            String name = parseIdentifier();
            if (name == null || name.isEmpty()) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Empty placeholder name",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }

            skipWhitespace();

            if (pos >= input.length()) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Unclosed placeholder",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }

            char c = input.charAt(pos);
            if (c == '}') {
                pos++;
                return new PlaceholderNode(name);
            } else if (c == ',') {
                pos++;
                return parseSelector(name);
            } else {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Unexpected character in placeholder: " + c,
                        String.format("Resource key: %s, segment: %d, char: %c",
                                resourceKey, segmentIndex, c)
                );
            }
        }

        private ReferenceNode parseReference() {
            skipWhitespace();
            int start = pos;
            while (pos < input.length() && input.charAt(pos) != '}') {
                pos++;
            }
            if (pos >= input.length()) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Unclosed reference",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }
            String targetKey = input.substring(start, pos).trim();
            pos++;
            if (targetKey.isEmpty()) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Empty reference target",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }
            return new ReferenceNode(targetKey);
        }

        private SelectorNode parseSelector(String variableName) {
            skipWhitespace();
            String selectorType = parseIdentifier();
            if (selectorType == null) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Missing selector type",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }
            selectorType = selectorType.toLowerCase();

            if (!Set.of(I18nPlaceholderPolicy.SELECTOR_PLURAL, I18nPlaceholderPolicy.SELECTOR_GENDER).contains(selectorType)) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Unknown selector type: " + selectorType,
                        String.format("Resource key: %s, segment: %d, type: %s",
                                resourceKey, segmentIndex, selectorType)
                );
            }

            skipWhitespace();
            if (pos >= input.length() || input.charAt(pos) != ',') {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Expected comma after selector type",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }
            pos++;

            Map<String, List<AstNode>> branches = new HashMap<>();
            String defaultBranchKey = null;
            Set<String> validKeys = getValidKeysForSelector(selectorType);

            while (true) {
                skipWhitespace();
                if (pos >= input.length()) {
                    throw new I18nPlaceholderException(
                            I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                            "Unclosed selector",
                            String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                    );
                }
                if (input.charAt(pos) == '}') {
                    pos++;
                    break;
                }

                String branchKey = parseIdentifier();
                if (branchKey == null) {
                    throw new I18nPlaceholderException(
                            I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                            "Missing branch key",
                            String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                    );
                }
                branchKey = branchKey.toLowerCase();

                if (!validKeys.contains(branchKey)) {
                    throw new I18nPlaceholderException(
                            I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                            "Invalid branch key for " + selectorType + ": " + branchKey,
                            String.format("Resource key: %s, segment: %d, key: %s",
                                    resourceKey, segmentIndex, branchKey)
                    );
                }

                if (isDefaultBranch(selectorType, branchKey)) {
                    defaultBranchKey = branchKey;
                }

                skipWhitespace();
                if (pos >= input.length() || input.charAt(pos) != '{') {
                    throw new I18nPlaceholderException(
                            I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                            "Expected opening brace for branch",
                            String.format("Resource key: %s, segment: %d, key: %s",
                                    resourceKey, segmentIndex, branchKey)
                    );
                }
                pos++;

                List<AstNode> branchNodes = parseBranchContent();
                branches.put(branchKey, branchNodes);
            }

            if (defaultBranchKey == null) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Selector must have a default branch: 'other'",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }

            return new SelectorNode(variableName, selectorType, branches, defaultBranchKey);
        }

        private Set<String> getValidKeysForSelector(String selectorType) {
            if (I18nPlaceholderPolicy.SELECTOR_PLURAL.equals(selectorType)) {
                return Set.of(
                        I18nPlaceholderPolicy.PLURAL_KEY_ZERO,
                        I18nPlaceholderPolicy.PLURAL_KEY_ONE,
                        I18nPlaceholderPolicy.PLURAL_KEY_TWO,
                        I18nPlaceholderPolicy.PLURAL_KEY_FEW,
                        I18nPlaceholderPolicy.PLURAL_KEY_MANY,
                        I18nPlaceholderPolicy.PLURAL_KEY_OTHER
                );
            } else {
                return Set.of(
                        I18nPlaceholderPolicy.GENDER_KEY_MALE,
                        I18nPlaceholderPolicy.GENDER_KEY_FEMALE,
                        I18nPlaceholderPolicy.GENDER_KEY_OTHER,
                        I18nPlaceholderPolicy.GENDER_KEY_NEUTRAL
                );
            }
        }

        private boolean isDefaultBranch(String selectorType, String key) {
            if (I18nPlaceholderPolicy.SELECTOR_PLURAL.equals(selectorType)) {
                return I18nPlaceholderPolicy.PLURAL_KEY_OTHER.equals(key);
            } else {
                return I18nPlaceholderPolicy.GENDER_KEY_OTHER.equals(key) ||
                       I18nPlaceholderPolicy.GENDER_KEY_NEUTRAL.equals(key);
            }
        }

        private List<AstNode> parseBranchContent() {
            List<AstNode> nodes = new ArrayList<>();
            int braceDepth = 1;

            while (pos < input.length() && braceDepth > 0) {
                char c = input.charAt(pos);
                if (c == '{') {
                    nodes.add(parsePlaceholderOrSelector());
                    segmentIndex++;
                } else if (c == '}') {
                    braceDepth--;
                    pos++;
                } else if (c == '#') {
                    nodes.add(new PlaceholderNode("#"));
                    pos++;
                    segmentIndex++;
                } else {
                    int start = pos;
                    while (pos < input.length() && input.charAt(pos) != '{' && input.charAt(pos) != '}' && input.charAt(pos) != '#') {
                        pos++;
                    }
                    if (start < pos) {
                        nodes.add(new TextNode(input.substring(start, pos)));
                    }
                }
            }

            if (braceDepth > 0) {
                throw new I18nPlaceholderException(
                        I18nPlaceholderPolicy.ERROR_CODE_SYNTAX_ERROR,
                        "Unclosed branch",
                        String.format("Resource key: %s, segment: %d", resourceKey, segmentIndex)
                );
            }

            return nodes;
        }

        private String parseIdentifier() {
            int start = pos;
            while (pos < input.length() && isIdentifierChar(input.charAt(pos))) {
                pos++;
            }
            if (start == pos) {
                return null;
            }
            return input.substring(start, pos);
        }

        private boolean isIdentifierChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '-' || c == '#';
        }

        private void skipWhitespace() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) {
                pos++;
            }
        }
    }
}
