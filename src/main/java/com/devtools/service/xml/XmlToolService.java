package com.devtools.service.xml;

import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class XmlToolService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_INDENT = "INVALID_INDENT";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";
    private static final String ERROR_CODE_TRANSFORM_FAILED = "TRANSFORM_FAILED";

    private static final int MIN_INDENT_WIDTH = 1;
    private static final int MAX_INDENT_WIDTH = 8;

    private static final Pattern LINE_COL_PATTERN = Pattern.compile(
            "line:?\\s*(\\d+),?\\s*column:?\\s*(\\d+)|at\\s+(\\d+):(\\d+)|line\\s+(\\d+).*column\\s+(\\d+)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ELEMENT_NAME_PATTERN = Pattern.compile("</?([a-zA-Z_][a-zA-Z0-9_\\-.:]*)");

    private static final Pattern LEADING_SPACES_PATTERN = Pattern.compile("(?m)^( +)");

    public XmlToolResult format(XmlFormatRequest request) {
        validateFormatRequest(request);

        String indent = buildIndent(request.indentType(), request.indentWidth());
        Document doc = parseWithErrorLocation(request.xmlString());

        String output;
        try {
            output = transformDocument(doc, indent, request.declarationPolicy(), request.commentPolicy());
        } catch (TransformerException e) {
            throw new XmlToolException(
                    ERROR_CODE_TRANSFORM_FAILED,
                    "Failed to format XML: " + e.getMessage(),
                    "",
                    null,
                    null,
                    e
            );
        }

        XmlStructureResult structure = request.includeStructure() ? extractStructure(doc) : null;
        return new XmlToolResult(output, structure);
    }

    public XmlToolResult compress(XmlCompressRequest request) {
        validateCompressRequest(request);

        Document doc = parseWithErrorLocation(request.xmlString());

        String output;
        try {
            output = transformDocument(doc, "", request.declarationPolicy(), request.commentPolicy());
        } catch (TransformerException e) {
            throw new XmlToolException(
                    ERROR_CODE_TRANSFORM_FAILED,
                    "Failed to compress XML: " + e.getMessage(),
                    "",
                    null,
                    null,
                    e
            );
        }

        XmlStructureResult structure = request.includeStructure() ? extractStructure(doc) : null;
        return new XmlToolResult(output, structure);
    }

    private void validateFormatRequest(XmlFormatRequest request) {
        if (request == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.xmlString() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "XML string cannot be null", "");
        }
        if (request.xmlString().isBlank()) {
            throw new XmlToolException(ERROR_CODE_EMPTY_INPUT, "XML string cannot be empty", "");
        }
        if (request.indentType() == null) {
            throw new XmlToolException(ERROR_CODE_INVALID_INDENT, "Indent type cannot be null", "");
        }
        if (request.indentWidth() < MIN_INDENT_WIDTH || request.indentWidth() > MAX_INDENT_WIDTH) {
            throw new XmlToolException(
                    ERROR_CODE_INVALID_INDENT,
                    "Indent width must be between " + MIN_INDENT_WIDTH + " and " + MAX_INDENT_WIDTH,
                    ""
            );
        }
        if (request.declarationPolicy() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Declaration policy cannot be null", "");
        }
        if (request.commentPolicy() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
    }

    private void validateCompressRequest(XmlCompressRequest request) {
        if (request == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Request object cannot be null", "");
        }
        if (request.xmlString() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "XML string cannot be null", "");
        }
        if (request.xmlString().isBlank()) {
            throw new XmlToolException(ERROR_CODE_EMPTY_INPUT, "XML string cannot be empty", "");
        }
        if (request.declarationPolicy() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Declaration policy cannot be null", "");
        }
        if (request.commentPolicy() == null) {
            throw new XmlToolException(ERROR_CODE_NULL_INPUT, "Comment policy cannot be null", "");
        }
    }

    private String buildIndent(XmlFormatRequest.IndentType type, int width) {
        if (type == XmlFormatRequest.IndentType.TAB) {
            return "\t";
        }
        return " ".repeat(width);
    }

    private Document parseWithErrorLocation(String xmlString) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setIgnoringComments(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            InputSource source = new InputSource(new StringReader(xmlString));
            return builder.parse(source);
        } catch (SAXParseException e) {
            // SAX 解析器提供行列号，通过扫描 XML 上下文映射到节点路径（如 /root/child）。
            String nodePath = resolvePathByPosition(xmlString, e.getLineNumber(), e.getColumnNumber());
            String message = cleanSaxMessage(e.getMessage());
            throw new XmlToolException(
                    ERROR_CODE_PARSE_FAILED,
                    message,
                    nodePath,
                    e.getLineNumber(),
                    e.getColumnNumber(),
                    e
            );
        } catch (SAXException e) {
            String nodePath = extractPathFromErrorMessage(e.getMessage(), xmlString);
            String message = cleanSaxMessage(e.getMessage());
            throw new XmlToolException(
                    ERROR_CODE_PARSE_FAILED,
                    message,
                    nodePath,
                    null,
                    null,
                    e
            );
        } catch (ParserConfigurationException e) {
            throw new XmlToolException(
                    ERROR_CODE_PARSE_FAILED,
                    "Parser configuration error: " + e.getMessage(),
                    "",
                    null,
                    null,
                    e
            );
        } catch (Exception e) {
            String nodePath = extractPathFromErrorMessage(e.getMessage(), xmlString);
            throw new XmlToolException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to parse XML: " + e.getMessage(),
                    nodePath,
                    null,
                    null,
                    e
            );
        }
    }

    private String cleanSaxMessage(String message) {
        if (message == null) {
            return "XML parse error";
        }
        Pattern linePattern = Pattern.compile("\\s*:\\s*line\\s+[\\d:,\\s]+.*$", Pattern.CASE_INSENSITIVE);
        String cleaned = linePattern.matcher(message).replaceFirst("").trim();
        if (cleaned.isEmpty()) {
            return "XML parse error";
        }
        return cleaned;
    }

    private String extractPathFromErrorMessage(String errorMessage, String xmlString) {
        if (errorMessage == null) {
            return "/";
        }

        Matcher matcher = LINE_COL_PATTERN.matcher(errorMessage);

        int line = 0;
        int column = 0;

        if (matcher.find()) {
            for (int i = 1; i <= 6; i += 2) {
                String lineStr = matcher.group(i);
                String colStr = matcher.group(i + 1);
                if (lineStr != null && colStr != null) {
                    try {
                        line = Integer.parseInt(lineStr);
                        column = Integer.parseInt(colStr);
                        break;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        if (line > 0 || column > 0) {
            return resolvePathByPosition(xmlString, line, column);
        }

        return "/";
    }

    private String resolvePathByPosition(String xmlString, int lineNumber, int columnNumber) {
        try {
            String[] lines = xmlString.split("\n", -1);
            int targetLine = Math.max(0, lineNumber - 1);

            if (targetLine >= lines.length) {
                return "/";
            }

            StringBuilder context = new StringBuilder();
            for (int i = 0; i <= targetLine; i++) {
                if (i < targetLine) {
                    context.append(lines[i]).append("\n");
                } else {
                    String lineStr = lines[i];
                    int endCol = Math.min(Math.max(0, columnNumber - 1), lineStr.length());
                    context.append(lineStr, 0, endCol);
                }
            }

            // 从 SAX 报错位置往前扫描，通过标签开始/结束事件重建元素栈，映射为用户可见的 XPath 式路径。
            return buildPathFromContext(context.toString());
        } catch (Exception e) {
            return "/";
        }
    }

    private String buildPathFromContext(String context) {
        List<String> elementStack = new ArrayList<>();
        int i = 0;
        int len = context.length();

        // 逐字符扫描上下文，模拟 SAX startElement/endElement 事件，维护元素栈。
        while (i < len) {
            if (context.charAt(i) == '<') {
                if (i + 1 < len && context.charAt(i + 1) == '!') {
                    i = skipDeclarationOrComment(context, i);
                    continue;
                }

                int tagEnd = findTagEnd(context, i);
                if (tagEnd == -1) {
                    break;
                }

                String tagContent = context.substring(i, tagEnd + 1);
                processTag(tagContent, elementStack);
                i = tagEnd + 1;
            } else {
                i++;
            }
        }

        if (elementStack.isEmpty()) {
            // 根级错误（未解析出任何有效元素）时约定返回 "/"。
            return "/";
        }

        StringBuilder path = new StringBuilder();
        for (String elem : elementStack) {
            path.append("/").append(elem);
        }
        return path.toString();
    }

    private int skipDeclarationOrComment(String context, int start) {
        int i = start;
        int len = context.length();
        if (i + 3 < len && context.startsWith("<!--", i)) {
            while (i < len - 2) {
                if (context.startsWith("-->", i)) {
                    return i + 3;
                }
                i++;
            }
            return len;
        }
        if (i + 8 < len && context.startsWith("<![CDATA[", i)) {
            while (i < len - 2) {
                if (context.startsWith("]]>", i)) {
                    return i + 3;
                }
                i++;
            }
            return len;
        }
        while (i < len && context.charAt(i) != '>') {
            i++;
        }
        return Math.min(i + 1, len);
    }

    private int findTagEnd(String context, int start) {
        int i = start + 1;
        int len = context.length();
        boolean inString = false;
        char stringQuote = 0;

        while (i < len) {
            char c = context.charAt(i);
            if (inString) {
                if (c == stringQuote) {
                    inString = false;
                }
            } else {
                if (c == '"' || c == '\'') {
                    inString = true;
                    stringQuote = c;
                } else if (c == '>') {
                    return i;
                }
            }
            i++;
        }
        return -1;
    }

    private void processTag(String tagContent, List<String> elementStack) {
        if (tagContent.startsWith("</")) {
            Matcher m = ELEMENT_NAME_PATTERN.matcher(tagContent);
            if (m.find()) {
                String name = m.group(1);
                if (!elementStack.isEmpty() && elementStack.get(elementStack.size() - 1).equals(name)) {
                    elementStack.remove(elementStack.size() - 1);
                }
            }
        } else if (!tagContent.startsWith("<?") && !tagContent.startsWith("<!")) {
            Matcher m = ELEMENT_NAME_PATTERN.matcher(tagContent);
            if (m.find()) {
                String name = m.group(1);
                boolean isSelfClosing = tagContent.endsWith("/>");
                if (!isSelfClosing) {
                    elementStack.add(name);
                }
            }
        }
    }

    private String transformDocument(
            Document doc,
            String indent,
            XmlFormatRequest.DeclarationPolicy declarationPolicy,
            XmlFormatRequest.CommentPolicy commentPolicy
    ) throws TransformerException {
        Document workingDoc = doc;

        if (commentPolicy == XmlFormatRequest.CommentPolicy.REMOVE) {
            workingDoc = removeComments(doc);
        }

        TransformerFactory factory = TransformerFactory.newInstance();
        Transformer transformer = factory.newTransformer();

        if (declarationPolicy == XmlFormatRequest.DeclarationPolicy.REMOVE) {
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
        } else if (declarationPolicy == XmlFormatRequest.DeclarationPolicy.REWRITE) {
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            transformer.setOutputProperty(OutputKeys.VERSION, "1.0");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        } else {
            if (doc.getXmlEncoding() != null) {
                transformer.setOutputProperty(OutputKeys.ENCODING, doc.getXmlEncoding());
            }
            if (doc.getXmlVersion() != null) {
                transformer.setOutputProperty(OutputKeys.VERSION, doc.getXmlVersion());
            }
        }

        if (!indent.isEmpty()) {
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", String.valueOf(indent.length()));
        } else {
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
        }

        StringWriter writer = new StringWriter();
        transformer.transform(new DOMSource(workingDoc), new StreamResult(writer));
        String result = writer.toString();

        if (indent.equals("\t")) {
            result = convertSpacesToTabs(result);
        }

        if (indent.isEmpty()) {
            result = result.replaceAll(">\\s+<", "><");
            result = result.replaceAll("\\s+", " ").trim();
            result = result.replaceAll(">\\s+</", "></");
        }

        return result.trim();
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

    private Document removeComments(Document doc) {
        // 自研逻辑边界：Transfomer 不提供原生注释移除能力，需基于 DOM 遍历移除 Comment 节点。
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document newDoc = builder.newDocument();

            Node importedRoot = newDoc.importNode(doc.getDocumentElement(), true);
            newDoc.appendChild(importedRoot);

            stripCommentsFromNode(newDoc);
            return newDoc;
        } catch (ParserConfigurationException e) {
            return doc;
        }
    }

    private void stripCommentsFromNode(Node node) {
        NodeList children = node.getChildNodes();
        List<Node> toRemove = new ArrayList<>();

        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.COMMENT_NODE) {
                toRemove.add(child);
            } else {
                stripCommentsFromNode(child);
            }
        }

        for (Node n : toRemove) {
            node.removeChild(n);
        }
    }

    private XmlStructureResult extractStructure(Document doc) {
        // 自研逻辑边界：Hutool 不提供结构化视图，需基于 DOM 遍历收集元素路径和层级信息。
        Element root = doc.getDocumentElement();
        if (root == null) {
            return new XmlStructureResult("", 0, 0, List.of());
        }

        List<String> paths = new ArrayList<>();
        int[] totalElements = {0};
        int[] maxDepth = {0};

        traverseAndCollectPaths(root, "/" + getQualifiedName(root), paths, totalElements, maxDepth, 1);

        return new XmlStructureResult(
                getQualifiedName(root),
                totalElements[0],
                maxDepth[0],
                paths
        );
    }

    private String getQualifiedName(Element element) {
        String prefix = element.getPrefix();
        String localName = element.getLocalName();
        if (prefix != null && !prefix.isEmpty() && localName != null) {
            return prefix + ":" + localName;
        }
        return element.getTagName();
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

        NodeList children = element.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element childElement) {
                String childPath = currentPath + "/" + getQualifiedName(childElement);
                traverseAndCollectPaths(childElement, childPath, paths, totalElements, maxDepth, depth + 1);
            }
        }
    }
}
