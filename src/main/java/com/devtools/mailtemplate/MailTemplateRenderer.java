package com.devtools.mailtemplate;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MailTemplateRenderer {

    private static final String ERROR_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_EMPTY_TEMPLATE = "EMPTY_TEMPLATE";
    private static final String ERROR_TOO_MANY_VARS = "TOO_MANY_VARIABLES";
    private static final String ERROR_MISSING_VAR = "MISSING_VARIABLE";
    private static final String ERROR_TYPE_MISMATCH = "TYPE_MISMATCH";
    private static final String ERROR_OUTPUT_TOO_LARGE = "OUTPUT_TOO_LARGE";
    private static final String ERROR_UNSAFE_CONTENT = "UNSAFE_CONTENT";
    private static final String ERROR_URL_NOT_ALLOWED = "URL_NOT_ALLOWED";
    private static final String ERROR_ATTACHMENT_NOT_ALLOWED = "ATTACHMENT_NOT_ALLOWED";
    private static final String ERROR_CANCELLED = "CANCELLED";
    private static final String ERROR_TIMEOUT = "TIMEOUT";

    private static final Pattern HTML_UNSAFE_CHARS = Pattern.compile("[<>&\"']");
    private static final Pattern TEXT_UNSAFE_CHARS = Pattern.compile("[\\x00-\\x1f\\x7f]");
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\"'>\\s]+");

    private final Map<String, MailTemplateParser.ParsedTemplate> templateCache = new HashMap<>();

    public MailTemplateRenderer() {}

    public MailTemplateResult render(MailTemplateRequest request) {
        validateInput(request);

        long startTime = System.currentTimeMillis();

        String html = request.templateHtml();
        String text = request.templateText();
        boolean hasHtml = html != null && !html.isBlank();
        boolean hasText = text != null && !text.isBlank();

        if (!hasHtml && !hasText) {
            throw new MailTemplateException(ERROR_EMPTY_TEMPLATE,
                    "At least one template (HTML or plain text) must be non-empty");
        }

        List<String> watermarks = new ArrayList<>();
        List<String> maskedFields = new ArrayList<>();
        List<String> urlsAllowed = new ArrayList<>();
        List<String> attachmentsAllowed = new ArrayList<>();

        Map<String, Object> variables = request.variables() != null
                ? request.variables()
                : Collections.emptyMap();

        if (variables.size() > MailTemplateConfig.MAX_VARIABLES) {
            throw new MailTemplateException(ERROR_TOO_MANY_VARS,
                    "Variables count exceeds maximum of " + MailTemplateConfig.MAX_VARIABLES);
        }

        String renderedHtml = null;
        String renderedText = null;
        int outputBytesHtml = 0;
        int outputBytesText = 0;
        int renderSteps = 0;
        int maxIncludeDepth = 0;
        int maxConditionalDepth = 0;

        RenderContext context = new RenderContext(
                variables,
                request.escapeStrategy(),
                request.mode(),
                watermarks,
                maskedFields,
                urlsAllowed,
                attachmentsAllowed,
                startTime,
                request.timeoutMillis(),
                request.cancellationSignal()
        );

        if (hasHtml) {
            MailTemplateParser.ParsedTemplate parsedHtml = getOrParse(html, request.templateId() + "-html");
            RenderResult htmlResult = renderNodes(parsedHtml.nodes(), context, OutputFormat.HTML, request.maskFields());
            renderedHtml = htmlResult.content();
            outputBytesHtml = renderedHtml.getBytes(StandardCharsets.UTF_8).length;
            renderSteps += htmlResult.steps();
            maxConditionalDepth = Math.max(maxConditionalDepth, parsedHtml.maxConditionalDepth());
            if (outputBytesHtml > MailTemplateConfig.MAX_OUTPUT_BYTES) {
                throw new MailTemplateException(ERROR_OUTPUT_TOO_LARGE,
                        "HTML output exceeds maximum bytes: " + outputBytesHtml + " > " + MailTemplateConfig.MAX_OUTPUT_BYTES);
            }
        }

        if (hasText) {
            MailTemplateParser.ParsedTemplate parsedText = getOrParse(text, request.templateId() + "-text");
            RenderResult textResult = renderNodes(parsedText.nodes(), context, OutputFormat.TEXT, request.maskFields());
            renderedText = textResult.content();
            outputBytesText = renderedText.getBytes(StandardCharsets.UTF_8).length;
            renderSteps += textResult.steps();
            maxConditionalDepth = Math.max(maxConditionalDepth, parsedText.maxConditionalDepth());
            if (outputBytesText > MailTemplateConfig.MAX_OUTPUT_BYTES) {
                throw new MailTemplateException(ERROR_OUTPUT_TOO_LARGE,
                        "Text output exceeds maximum bytes: " + outputBytesText + " > " + MailTemplateConfig.MAX_OUTPUT_BYTES);
            }
        }

        if (request.mode() == MailTemplateRequest.RenderMode.PREVIEW) {
            watermarks.add(request.watermarkText());
        }

        return MailTemplateResult.builder()
                .templateId(request.templateId())
                .renderedHtml(renderedHtml)
                .renderedText(renderedText)
                .outputBytesHtml(outputBytesHtml)
                .outputBytesText(outputBytesText)
                .renderSteps(renderSteps)
                .includeDepth(maxIncludeDepth)
                .conditionalDepth(maxConditionalDepth)
                .watermarks(watermarks)
                .maskedFields(maskedFields)
                .urlsAllowed(urlsAllowed)
                .attachmentsAllowed(attachmentsAllowed)
                .validationContext(Map.of(
                        "variableCount", variables.size(),
                        "escapeStrategy", request.escapeStrategy().name(),
                        "renderMode", request.mode().name()
                ))
                .build();
    }

    private MailTemplateParser.ParsedTemplate getOrParse(String template, String id) {
        synchronized (templateCache) {
            return templateCache.computeIfAbsent(id + ":" + template.hashCode(),
                    k -> MailTemplateParser.parse(template, id));
        }
    }

    private RenderResult renderNodes(List<MailTemplateParser.TemplateNode> nodes, RenderContext context,
                                  OutputFormat format, Set<String> maskFields) {
        StringBuilder sb = new StringBuilder();
        int steps = 0;

        for (MailTemplateParser.TemplateNode node : nodes) {
            steps++;
            if (steps > MailTemplateConfig.MAX_RENDER_STEPS) {
                throw new MailTemplateException("TOO_MANY_STEPS",
                        "Render exceeded maximum steps");
            }
            checkCancellation(context);
            checkTimeout(context);

            if (node instanceof MailTemplateParser.TextNode) {
                MailTemplateParser.TextNode tn = (MailTemplateParser.TextNode) node;
                sb.append(tn.text());
            } else if (node instanceof MailTemplateParser.VariableNode) {
                MailTemplateParser.VariableNode vn = (MailTemplateParser.VariableNode) node;
                Object value = resolveVariable(vn.name(), context.variables(), vn.offset());
                String processed = processVariableValue(value, vn.name(), context, format, maskFields);
                sb.append(processed);
            } else if (node instanceof MailTemplateParser.ConditionalNode) {
                MailTemplateParser.ConditionalNode cn = (MailTemplateParser.ConditionalNode) node;
                boolean conditionTrue = evaluateCondition(cn.condition(), context.variables(), cn.startOffset());
                MailTemplateParser.ParsedTemplate branch = conditionTrue ? cn.trueBranch() : cn.falseBranch();
                if (branch != null) {
                    RenderResult r = renderNodes(branch.nodes(), context, format, maskFields);
                    sb.append(r.content());
                    steps += r.steps();
                }
            } else if (node instanceof MailTemplateParser.PluralNode) {
                MailTemplateParser.PluralNode pn = (MailTemplateParser.PluralNode) node;
                Object countObj = resolveVariable(pn.countVar(), context.variables(), pn.startOffset());
                int count = toInteger(countObj, pn.countVar(), pn.startOffset());
                String branchValue = selectPluralBranch(count);
                for (MailTemplateParser.PluralNode.Branch b : pn.branches()) {
                    if (b.value().equals(branchValue)) {
                        RenderResult r = renderNodes(b.content().nodes(), context, format, maskFields);
                        sb.append(r.content());
                        steps += r.steps();
                        break;
                    }
                }
            }
        }

        return new RenderResult(sb.toString(), steps);
    }

    private Object resolveVariable(String name, Map<String, Object> vars, int offset) {
        if (!vars.containsKey(name)) {
            throw new MailTemplateException(ERROR_MISSING_VAR,
                    "Missing variable: " + name, offset, "var-" + name);
        }
        return vars.get(name);
    }

    private boolean evaluateCondition(String varName, Map<String, Object> vars, int offset) {
        Object value = resolveVariable(varName, vars, offset);
        return isTruthy(value);
    }

    private boolean isTruthy(Object value) {
        if (value == null) return false;
        if (value instanceof Boolean) {
            Boolean b = (Boolean) value;
            return b;
        }
        if (value instanceof Number) {
            Number n = (Number) value;
            return n.doubleValue() != 0;
        }
        if (value instanceof CharSequence) {
            CharSequence cs = (CharSequence) value;
            return !cs.toString().isBlank();
        }
        if (value instanceof Collection<?>) {
            Collection<?> c = (Collection<?>) value;
            return !c.isEmpty();
        }
        if (value.getClass().isArray()) return java.lang.reflect.Array.getLength(value) > 0;
        return true;
    }

    private int toInteger(Object value, String name, int offset) {
        if (value instanceof Number) {
            Number n = (Number) value;
            return n.intValue();
        }
        String typeStr = value != null ? value.getClass().getSimpleName() : "null";
        throw new MailTemplateException(ERROR_TYPE_MISMATCH,
                "Variable " + name + " must be numeric for plural, got " + typeStr,
                offset, "var-" + name);
    }

    private String selectPluralBranch(int count) {
        if (count == 0) return "zero";
        if (count == 1) return "one";
        return "other";
    }

    private String processVariableValue(Object value, String name, RenderContext context,
                                      OutputFormat format, Set<String> maskFields) {
        String strValue = value != null ? value.toString() : "";

        if (maskFields != null && maskFields.contains(name)) {
            context.maskedFields().add(name);
            return maskValue(strValue);
        }

        validateContent(strValue, name, context);

        if (context.mode() == MailTemplateRequest.RenderMode.PREVIEW && shouldMaskForPreview(name)) {
            context.maskedFields().add(name);
            return maskValue(strValue);
        }

        String escaped = escapeValue(strValue, context.escapeStrategy(), format);

        checkUrls(escaped, context);
        return escaped;
    }

    private String escapeValue(String value, MailTemplateRequest.EscapeStrategy strategy, OutputFormat format) {
        if (strategy == MailTemplateRequest.EscapeStrategy.ESCAPE) {
            if (format == OutputFormat.HTML) {
                return escapeHtml(value);
            } else {
                return escapeText(value);
            }
        } else if (strategy == MailTemplateRequest.EscapeStrategy.RAW) {
            return value;
        } else {
            if (needsRejection(value, format)) {
                throw new MailTemplateException(ERROR_UNSAFE_CONTENT,
                        "Unsafe characters detected with REJECT strategy");
            }
            return value;
        }
    }

    private boolean needsRejection(String value, OutputFormat format) {
        if (format == OutputFormat.HTML) {
            return HTML_UNSAFE_CHARS.matcher(value).find();
        }
        return false;
    }

    private String escapeHtml(String value) {
        StringBuilder sb = new StringBuilder();
        for (char c : value.toCharArray()) {
            switch (c) {
                case '<':
                    sb.append("&lt;");
                    break;
                case '>':
                    sb.append("&gt;");
                    break;
                case '&':
                    sb.append("&amp;");
                    break;
                case '"':
                    sb.append("&quot;");
                    break;
                case '\'':
                    sb.append("&#39;");
                    break;
                default:
                    sb.append(c);
                    break;
            }
        }
        return sb.toString();
    }

    private String escapeText(String value) {
        return TEXT_UNSAFE_CHARS.matcher(value).replaceAll("");
    }

    private void validateContent(String value, String name, RenderContext context) {
        if (value != null && value.contains("script>")) {
            if (context.escapeStrategy() == MailTemplateRequest.EscapeStrategy.REJECT) {
                throw new MailTemplateException(ERROR_UNSAFE_CONTENT,
                        "Potentially unsafe content in variable: " + name);
            }
        }
    }

    private void checkUrls(String value, RenderContext context) {
        Matcher m = URL_PATTERN.matcher(value);
        while (m.find()) {
            String url = m.group();
            boolean allowed = MailTemplateConfig.URL_ALLOWLIST.stream().anyMatch(url::startsWith);
            if (!allowed) {
                throw new MailTemplateException(ERROR_URL_NOT_ALLOWED,
                        "URL not in allowlist: " + truncateForLog(url));
            }
            context.urlsAllowed().add(url);
        }
    }

    private String maskValue(String value) {
        if (value == null || value.isEmpty()) return value;
        int len = value.length();
        if (len <= 4) return "****";
        return value.substring(0, 2) + "****" + value.substring(len - 2);
    }

    private boolean shouldMaskForPreview(String name) {
        return name.toLowerCase().contains("password") ||
               name.toLowerCase().contains("secret") ||
               name.toLowerCase().contains("token");
    }

    private void checkCancellation(RenderContext context) {
        if (context.cancellationSignal() != null && context.cancellationSignal().tryAcquire()) {
            throw new MailTemplateException(ERROR_CANCELLED, "Render cancelled by caller");
        }
    }

    private void checkTimeout(RenderContext context) {
        long elapsed = System.currentTimeMillis() - context.startTime();
        if (elapsed > context.timeoutMillis()) {
            throw new MailTemplateException(ERROR_TIMEOUT,
                    "Render timeout: " + elapsed + " > " + context.timeoutMillis() + " ms");
        }
    }

    private void validateInput(MailTemplateRequest request) {
        if (request == null) {
            throw new MailTemplateException(ERROR_NULL_INPUT, "Request cannot be null");
        }
        if (request.templateId() == null || request.templateId().isBlank()) {
            throw new MailTemplateException(ERROR_NULL_INPUT, "templateId is required");
        }
    }

    private String truncateForLog(String s) {
        if (s == null) return null;
        int max = 100;
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }

    private record RenderContext(
            Map<String, Object> variables,
            MailTemplateRequest.EscapeStrategy escapeStrategy,
            MailTemplateRequest.RenderMode mode,
            List<String> watermarks,
            List<String> maskedFields,
            List<String> urlsAllowed,
            List<String> attachmentsAllowed,
            long startTime,
            long timeoutMillis,
            Semaphore cancellationSignal
    ) {}

    private record RenderResult(String content, int steps) {}

    private enum OutputFormat {
        HTML, TEXT
    }
}
