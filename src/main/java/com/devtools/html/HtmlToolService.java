package com.devtools.html;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class HtmlToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_INPUT_TOO_LARGE = "INPUT_TOO_LARGE";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;

    private static final Pattern LEADING_SPACES_PATTERN = Pattern.compile("(?m)^( +)");

    public HtmlToolResult format(HtmlFormatRequest request) {
        validateFormatRequest(request);
        validateInputSize(request.htmlString(), request.maxInputSizeKb());

        String indent = buildIndent(request.indentType(), request.indentWidth());
        Document doc = parseHtml(request.htmlString());

        processScriptStyleElements(doc, request.scriptStylePolicy());

        String output = formatDocument(doc, indent, request.commentPolicy());

        HtmlStructureResult structure = request.includeStructure() ? extractStructure(doc) : null;
        return new HtmlToolResult(output, structure);
    }

    public HtmlToolResult compress(HtmlCompressRequest request) {
        validateCompressRequest(request);
        validateInputSize(request.htmlString(), request.maxInputSizeKb());

        Document doc = parseHtml(request.htmlString());

        processScriptStyleElements(doc, request.scriptStylePolicy());

        String output = compressDocument(doc, request.commentPolicy());

        HtmlStructureResult structure = request.includeStructure() ? extractStructure(doc) : null;
        return new HtmlToolResult(output, structure);
    }

    private void validateFormatRequest(HtmlFormatRequest request) {
        if (request == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.htmlString() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "HTML string cannot be null", "");
        }
        if (request.htmlString().isBlank()) {
            throw new HtmlToolException(ERROR_CODE_EMPTY_INPUT, "HTML string cannot be empty", "");
        }
        if (request.indentType() == null) {
            throw new HtmlToolException(ERROR_CODE_INVALID_INDENT, "Indent type cannot be null", "");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new HtmlToolException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                    ""
            );
        }
        if (request.commentPolicy() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
        if (request.scriptStylePolicy() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Script/Style policy cannot be null", "");
        }
    }

    private void validateCompressRequest(HtmlCompressRequest request) {
        if (request == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.htmlString() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "HTML string cannot be null", "");
        }
        if (request.htmlString().isBlank()) {
            throw new HtmlToolException(ERROR_CODE_EMPTY_INPUT, "HTML string cannot be empty", "");
        }
        if (request.commentPolicy() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
        if (request.scriptStylePolicy() == null) {
            throw new HtmlToolException(ERROR_CODE_NULL_INPUT, "Script/Style policy cannot be null", "");
        }
    }

    private void validateInputSize(String htmlString, int maxInputSizeKb) {
        int sizeInBytes = htmlString.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        int maxBytes = maxInputSizeKb * 1024;
        if (sizeInBytes > maxBytes) {
            throw new HtmlToolException(
                    ERROR_CODE_INPUT_TOO_LARGE,
                    "Input size exceeds limit: " + sizeInBytes + " bytes > " + maxBytes + " bytes",
                    ""
            );
        }
    }

    private String buildIndent(HtmlFormatRequest.IndentType type, int width) {
        if (type == HtmlFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    private Document parseHtml(String htmlString) {
        try {
            return Jsoup.parse(htmlString);
        } catch (Exception e) {
            throw new HtmlToolException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to parse HTML: " + e.getMessage(),
                    "/",
                    null,
                    null,
                    e
            );
        }
    }

    private void processScriptStyleElements(
            Document doc,
            HtmlFormatRequest.ScriptStylePolicy policy
    ) {
        if (policy == HtmlFormatRequest.ScriptStylePolicy.KEEP_AS_IS) {
            return;
        }

        Elements scriptElements = doc.select("script");
        Elements styleElements = doc.select("style");

        if (policy == HtmlFormatRequest.ScriptStylePolicy.REMOVE) {
            // 敏感区：移除 <script> 和 <style> 标签可能改变页面行为。
            scriptElements.remove();
            styleElements.remove();
            return;
        }

        if (policy == HtmlFormatRequest.ScriptStylePolicy.COMPRESS) {
            // 可选危险压缩：压缩脚本/样式区内容时，可能破坏依赖空白的字符串或正则。
            for (Element script : scriptElements) {
                String content = script.html();
                if (!content.isBlank()) {
                    script.html(compressJsCssContent(content));
                }
            }
            for (Element style : styleElements) {
                String content = style.html();
                if (!content.isBlank()) {
                    style.html(compressJsCssContent(content));
                }
            }
        }
    }

    private String compressJsCssContent(String content) {
        if (content == null) {
            return "";
        }
        String result = content;
        result = result.replaceAll("/\\*[^*]*\\*+(?:[^/*][^*]*\\*+)*/", "");
        result = result.replaceAll("(?m)//.*$", "");
        result = result.replaceAll("\\s+", " ");
        result = result.replaceAll("\\s*([{};:,+\\-*/=<>!&|()\\[\\]])\\s*", "$1");
        return result.trim();
    }

    private String formatDocument(
            Document doc,
            String indent,
            HtmlFormatRequest.CommentPolicy commentPolicy
    ) {
        if (commentPolicy == HtmlFormatRequest.CommentPolicy.REMOVE) {
            removeComments(doc);
        }

        doc.outputSettings()
                .prettyPrint(true)
                .indentAmount(indent.equals("\t") ? 4 : indent.length());

        String output = doc.outerHtml();

        if (indent.equals("\t")) {
            output = convertSpacesToTabs(output);
        }

        return output;
    }

    private String compressDocument(
            Document doc,
            HtmlFormatRequest.CommentPolicy commentPolicy
    ) {
        if (commentPolicy == HtmlFormatRequest.CommentPolicy.REMOVE) {
            removeComments(doc);
        }

        doc.outputSettings()
                .prettyPrint(false);

        String output = doc.outerHtml();

        output = output.replaceAll(">\\s+<", "><");
        output = output.replaceAll("\\s+", " ");
        output = output.replaceAll(">\\s+</", "></");

        return output.trim();
    }

    private String convertSpacesToTabs(String input) {
        Matcher matcher = LEADING_SPACES_PATTERN.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String spaces = matcher.group(1);
            int tabCount = spaces.length() / 4;
            String tabs = "\t".repeat(tabCount);
            matcher.appendReplacement(sb, tabs);
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private void removeComments(Document doc) {
        List<Node> toRemove = new ArrayList<>();
        collectComments(doc, toRemove);
        for (Node node : toRemove) {
            node.remove();
        }
    }

    private void collectComments(Node node, List<Node> toRemove) {
        if (node instanceof org.jsoup.nodes.Comment) {
            toRemove.add(node);
        }
        for (Node child : node.childNodes()) {
            collectComments(child, toRemove);
        }
    }

    private HtmlStructureResult extractStructure(Document doc) {
        Element root = doc.body();

        List<String> paths = new ArrayList<>();
        int[] totalElements = {0};
        int[] maxDepth = {0};

        traverseAndCollectPaths(root, "/" + root.tagName(), paths, totalElements, maxDepth, 1);

        return new HtmlStructureResult(
                root.tagName(),
                totalElements[0],
                maxDepth[0],
                paths
        );
    }

    private void traverseAndCollectPaths(
            Element element,
            String currentPath,
            List<String> paths,
            int[] totalElements,
            int[] maxDepth,
            int depth
    ) {
        paths.add(currentPath);
        totalElements[0]++;
        if (depth > maxDepth[0]) {
            maxDepth[0] = depth;
        }

        for (Element child : element.children()) {
            String childPath = currentPath + "/" + child.tagName();
            traverseAndCollectPaths(child, childPath, paths, totalElements, maxDepth, depth + 1);
        }
    }
}
