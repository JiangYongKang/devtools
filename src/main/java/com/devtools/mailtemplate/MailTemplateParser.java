package com.devtools.mailtemplate;

import java.util.ArrayList;
import java.util.List;

public final class MailTemplateParser {

    private MailTemplateParser() {}

    private static final char TOKEN_OPEN = '{';
    private static final char TOKEN_CLOSE = '}';
    private static final String IF_OPEN = "{% if";
    private static final String IF_ELSE = "{% else";
    private static final String IF_CLOSE = "{% endif %}";
    private static final String PLURAL_OPEN = "{% plural";
    private static final String PLURAL_CASE = "{% case";
    private static final String PLURAL_CLOSE = "{% endplural %}";

    public static ParsedTemplate parse(String template, String templateId) {
        if (template == null) {
            throw new MailTemplateException("NULL_INPUT", "Template cannot be null");
        }
        if (template.isEmpty()) {
            return new ParsedTemplate(templateId, List.of(), 0, 0);
        }

        if (template.getBytes().length > MailTemplateConfig.MAX_TEMPLATE_BYTES) {
            throw new MailTemplateException("TEMPLATE_TOO_LARGE",
                    "Template exceeds maximum bytes: " + template.getBytes().length + " > " + MailTemplateConfig.MAX_TEMPLATE_BYTES);
        }

        List<TemplateNode> nodes = new ArrayList<>();
        int pos = 0;
        int len = template.length();
        int maxIncludeDepth = 0;
        int maxConditionalDepth = 0;
        int currentConditionalDepth = 0;
        int steps = 0;

        while (pos < len) {
            steps++;
            if (steps > MailTemplateConfig.MAX_RENDER_STEPS) {
                throw new MailTemplateException("TOO_MANY_STEPS",
                        "Parser exceeded maximum steps at offset " + pos);
            }

            int openIndex = template.indexOf(TOKEN_OPEN, pos);

            if (openIndex == -1) {
                nodes.add(new TextNode(template.substring(pos)));
                break;
            }

            if (openIndex > pos) {
                nodes.add(new TextNode(template.substring(pos, openIndex)));
            }

            if (openIndex + 1 >= len) {
                throw new MailTemplateException("SYNTAX_ERROR",
                        "Unexpected end after '{' at offset " + openIndex, openIndex, null);
            }

            char nextChar = template.charAt(openIndex + 1);

            if (nextChar == '%') {
                int closeIndex = findDirectiveClose(template, openIndex);
                if (closeIndex == -1) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unclosed directive starting at offset " + openIndex, openIndex, null);
                }

                String directive = template.substring(openIndex, closeIndex + 2);

                if (directive.startsWith(IF_OPEN)) {
                    currentConditionalDepth++;
                    maxConditionalDepth = Math.max(maxConditionalDepth, currentConditionalDepth);
                    if (currentConditionalDepth > MailTemplateConfig.MAX_CONDITIONAL_DEPTH) {
                        throw new MailTemplateException("DEPTH_EXCEEDED",
                                "Conditional depth exceeded maximum of " + MailTemplateConfig.MAX_CONDITIONAL_DEPTH,
                                openIndex, "cond-" + currentConditionalDepth);
                    }
                    ConditionalNode condNode = parseConditional(template, openIndex, templateId, currentConditionalDepth, steps);
                    nodes.add(condNode);
                    pos = condNode.endOffset() + 11;
                    currentConditionalDepth--;
                    steps = condNode.stepsUsed();
                    continue;
                } else if (directive.startsWith(PLURAL_OPEN)) {
                    PluralNode pluralNode = parsePlural(template, openIndex, templateId, steps);
                    nodes.add(pluralNode);
                    pos = pluralNode.endOffset() + 15;
                    steps = pluralNode.stepsUsed();
                    continue;
                } else if (directive.equals(IF_CLOSE) || directive.startsWith(IF_ELSE) ||
                        directive.startsWith(PLURAL_CASE) || directive.equals(PLURAL_CLOSE)) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unexpected directive: " + directive, openIndex, null);
                } else {
                    throw new MailTemplateException("UNKNOWN_DIRECTIVE",
                            "Unknown directive: " + directive, openIndex, null);
                }
            } else if (nextChar == '{') {
                int closeIndex = template.indexOf("}}", openIndex);
                if (closeIndex == -1) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unclosed variable reference at offset " + openIndex, openIndex, null);
                }
                String varName = template.substring(openIndex + 2, closeIndex).trim();
                nodes.add(new VariableNode(varName, openIndex));
                pos = closeIndex + 2;
                continue;
            } else {
                nodes.add(new TextNode(template.substring(openIndex, openIndex + 1)));
                pos = openIndex + 1;
                continue;
            }
        }

        return new ParsedTemplate(templateId, nodes, maxIncludeDepth, maxConditionalDepth);
    }

    private static int findDirectiveClose(String template, int start) {
        int pos = start;
        int len = template.length();
        while (pos < len) {
            int close = template.indexOf("%}", pos);
            if (close == -1) return -1;
            return close;
        }
        return -1;
    }

    private static ConditionalNode parseConditional(String template, int start, String templateId,
                                                    int depth, int initialSteps) {
        int pos = start;
        int steps = initialSteps;

        int firstEnd = template.indexOf("%}", start);
        if (firstEnd == -1) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Unclosed if directive at offset " + start, start, "cond-" + depth);
        }
        String ifDir = template.substring(start, firstEnd + 2);
        String condition = extractCondition(ifDir, start);

        pos = firstEnd + 2;

        StringBuilder trueBranch = new StringBuilder();
        StringBuilder falseBranch = new StringBuilder();
        boolean inElse = false;
        int nestedIfCount = 0;
        int endIfPos = -1;
        int elsePos = -1;

        while (pos < template.length()) {
            steps++;
            if (steps > MailTemplateConfig.MAX_RENDER_STEPS) {
                throw new MailTemplateException("TOO_MANY_STEPS",
                        "Conditional parse exceeded steps at offset " + pos);
            }

            int nextIf = template.indexOf("{% if", pos);
            int nextElse = template.indexOf("{% else", pos);
            int nextEndIf = template.indexOf("{% endif %}", pos);

            int earliest = -1;
            String type = null;

            if (nextIf != -1 && (earliest == -1 || nextIf < earliest)) {
                earliest = nextIf;
                type = "if";
            }
            if (nextElse != -1 && (earliest == -1 || nextElse < earliest)) {
                earliest = nextElse;
                type = "else";
            }
            if (nextEndIf != -1 && (earliest == -1 || nextEndIf < earliest)) {
                earliest = nextEndIf;
                type = "endif";
            }

            if (earliest == -1) {
                throw new MailTemplateException("SYNTAX_ERROR",
                        "Unclosed conditional block starting at offset " + start, start, "cond-" + depth);
            }

            if ("if".equals(type)) {
                if (!inElse) {
                    trueBranch.append(template, pos, nextIf);
                } else {
                    falseBranch.append(template, pos, nextIf);
                }
                nestedIfCount++;
                int nestedEnd = findMatchingEndIf(template, nextIf);
                if (nestedEnd == -1) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unclosed nested if at offset " + nextIf, nextIf, "cond-" + (depth + 1));
                }
                if (!inElse) {
                    trueBranch.append(template, nextIf, nestedEnd + 11);
                } else {
                    falseBranch.append(template, nextIf, nestedEnd + 11);
                }
                pos = nestedEnd + 11;
                continue;
            }

            if ("else".equals(type)) {
                if (nestedIfCount > 0) {
                    if (!inElse) {
                        trueBranch.append(template, pos, nextElse);
                    } else {
                        falseBranch.append(template, pos, nextElse);
                    }
                    pos = nextElse + 8;
                    continue;
                }
                if (inElse) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Duplicate else at offset " + nextElse, nextElse, "cond-" + depth);
                }
                trueBranch.append(template, pos, nextElse);
                inElse = true;
                elsePos = nextElse;
                int elseEnd = template.indexOf("%}", nextElse);
                if (elseEnd == -1) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unclosed else directive at offset " + nextElse, nextElse, "cond-" + depth);
                }
                pos = elseEnd + 2;
                continue;
            }

            if ("endif".equals(type)) {
                if (nestedIfCount > 0) {
                    nestedIfCount--;
                    if (!inElse) {
                        trueBranch.append(template, pos, nextEndIf + 11);
                    } else {
                        falseBranch.append(template, pos, nextEndIf + 11);
                    }
                    pos = nextEndIf + 11;
                    continue;
                }
                if (!inElse) {
                    trueBranch.append(template, pos, nextEndIf);
                } else {
                    falseBranch.append(template, pos, nextEndIf);
                }
                endIfPos = nextEndIf;
                break;
            }
        }

        ParsedTemplate trueParsed = parse(trueBranch.toString(), templateId + "-t");
        ParsedTemplate falseParsed = inElse ? parse(falseBranch.toString(), templateId + "-f") : null;

        int maxCondDepth = Math.max(trueParsed.maxConditionalDepth(),
                falseParsed != null ? falseParsed.maxConditionalDepth() : 0) + 1;

        return new ConditionalNode(condition, trueParsed, falseParsed,
                start, endIfPos, depth, maxCondDepth, steps);
    }

    private static int findMatchingEndIf(String template, int start) {
        int pos = start;
        int nested = 0;
        while (pos < template.length()) {
            int nextIf = template.indexOf("{% if", pos);
            int nextEndIf = template.indexOf("{% endif %}", pos);
            if (nextEndIf == -1) return -1;
            if (nextIf != -1 && nextIf < nextEndIf) {
                nested++;
                pos = nextIf + 6;
                continue;
            }
            if (nested == 0) {
                return nextEndIf;
            }
            nested--;
            pos = nextEndIf + 11;
        }
        return -1;
    }

    private static PluralNode parsePlural(String template, int start, String templateId, int initialSteps) {
        int firstEnd = template.indexOf("%}", start);
        if (firstEnd == -1) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Unclosed plural directive at offset " + start, start, null);
        }
        String pluralDir = template.substring(start, firstEnd + 2);
        String countVar = extractPluralVar(pluralDir, start);

        List<PluralNode.Branch> branches = new ArrayList<>();
        int pos = firstEnd + 2;
        int steps = initialSteps;
        int branchCount = 0;
        int endPluralPos = -1;

        while (pos < template.length()) {
            steps++;
            if (steps > MailTemplateConfig.MAX_RENDER_STEPS) {
                throw new MailTemplateException("TOO_MANY_STEPS",
                        "Plural parse exceeded steps at offset " + pos);
            }

            int nextCase = template.indexOf("{% case", pos);
            int nextEnd = template.indexOf("{% endplural %}", pos);

            if (nextEnd == -1) {
                throw new MailTemplateException("SYNTAX_ERROR",
                        "Unclosed plural block at offset " + start, start, null);
            }

            if (nextCase != -1 && nextCase < nextEnd) {
                int caseEnd = template.indexOf("%}", nextCase);
                if (caseEnd == -1) {
                    throw new MailTemplateException("SYNTAX_ERROR",
                            "Unclosed case directive at offset " + nextCase, nextCase, null);
                }
                String caseDir = template.substring(nextCase, caseEnd + 2);
                String value = extractCaseValue(caseDir, nextCase);

                branchCount++;
                if (branchCount > MailTemplateConfig.MAX_PLURAL_BRANCHES) {
                    throw new MailTemplateException("PLURAL_BRANCHES_EXCEEDED",
                            "Plural branches exceeded maximum of " + MailTemplateConfig.MAX_PLURAL_BRANCHES,
                            nextCase, "plural-" + branchCount);
                }

                pos = caseEnd + 2;
                int nextMarker = findNextPluralMarker(template, pos);
                String content = template.substring(pos, nextMarker);
                ParsedTemplate contentParsed = parse(content, templateId + "-p" + branchCount);
                branches.add(new PluralNode.Branch(value, contentParsed));
                pos = nextMarker;
                continue;
            }

            endPluralPos = nextEnd;
            break;
        }

        if (branches.isEmpty()) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Plural block requires at least one case at offset " + start, start, null);
        }

        return new PluralNode(countVar, branches, start, endPluralPos, steps);
    }

    private static int findNextPluralMarker(String template, int pos) {
        int nextCase = template.indexOf("{% case", pos);
        int nextEnd = template.indexOf("{% endplural %}", pos);
        if (nextCase == -1 && nextEnd == -1) return template.length();
        if (nextCase == -1) return nextEnd;
        if (nextEnd == -1) return nextCase;
        return Math.min(nextCase, nextEnd);
    }

    private static String extractCondition(String directive, int offset) {
        String[] parts = directive.trim().split("\\s+");
        if (parts.length < 3) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Invalid if directive: " + directive, offset, null);
        }
        return parts[2].replace("%}", "").trim();
    }

    private static String extractPluralVar(String directive, int offset) {
        String[] parts = directive.trim().split("\\s+");
        if (parts.length < 3) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Invalid plural directive: " + directive, offset, null);
        }
        return parts[2].replace("%}", "").trim();
    }

    private static String extractCaseValue(String directive, int offset) {
        String[] parts = directive.trim().split("\\s+");
        if (parts.length < 3) {
            throw new MailTemplateException("SYNTAX_ERROR",
                    "Invalid case directive: " + directive, offset, null);
        }
        return parts[2].replace("%}", "").trim();
    }

    public sealed interface TemplateNode {}

    public record TextNode(String text) implements TemplateNode {}

    public record VariableNode(String name, int offset) implements TemplateNode {}

    public record ConditionalNode(
            String condition,
            ParsedTemplate trueBranch,
            ParsedTemplate falseBranch,
            int startOffset,
            int endOffset,
            int depth,
            int maxCondDepth,
            int stepsUsed
    ) implements TemplateNode {}

    public record PluralNode(
            String countVar,
            List<Branch> branches,
            int startOffset,
            int endOffset,
            int stepsUsed
    ) implements TemplateNode {
        public record Branch(String value, ParsedTemplate content) {}
    }

    public record ParsedTemplate(
            String templateId,
            List<TemplateNode> nodes,
            int maxIncludeDepth,
            int maxConditionalDepth
    ) {}
}
