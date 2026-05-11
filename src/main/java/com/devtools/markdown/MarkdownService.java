package com.devtools.markdown;

import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MarkdownService {

    public static final String SECURITY_POLICY_VERSION = "GFM-SAFE-1.0";

    public static final int MAX_SOURCE_LENGTH = 100 * 1024;

    public static final int SUMMARY_LENGTH = 80;

    public static final Set<String> ALLOWED_PROTOCOLS = Set.of("http", "https", "mailto");

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_SOURCE_TOO_LARGE = "SOURCE_TOO_LARGE";
    private static final String ERROR_CODE_SOURCE_EMPTY = "SOURCE_EMPTY";
    private static final String ERROR_CODE_SANITIZATION_FAILED = "SANITIZATION_FAILED";

    private final Pattern blockCodePattern = Pattern.compile("```([\\w]*?)\\n([\\s\\S]*?)```");
    private final Pattern inlineCodePattern = Pattern.compile("`([^`\n]+?)`");
    private final Pattern headingPattern = Pattern.compile("^(#{1,6})\\s+(.+?)(?:\\s+#+)?\\s*$", Pattern.MULTILINE);
    private final Pattern hrPattern = Pattern.compile("^([-*_])\\s*(?:\\1\\s*){2,}$", Pattern.MULTILINE);
    private final Pattern boldPattern = Pattern.compile("(\\*\\*|__)([^*_]+?)\\1");
    private final Pattern italicPattern = Pattern.compile("(?<!\\*)(\\*)(?!\\*)([^*\n]+?)\\1");
    private final Pattern italicAltPattern = Pattern.compile("(?<!_)(_)(?!_)([^_\n]+?)\\1");
    private final Pattern strikePattern = Pattern.compile("~~(.+?)~~");
    private final Pattern linkPattern = Pattern.compile("\\[([^\\]]+)\\]\\(([^\\)]+)\\)");
    private final Pattern imagePattern = Pattern.compile("!\\[([^\\]]+)\\]\\(([^\\)]+)\\)");
    private final Pattern ulPattern = Pattern.compile("^([-*+])\\s+(.+?)$", Pattern.MULTILINE);
    private final Pattern olPattern = Pattern.compile("^(\\d+)\\.\\s+(.+?)$", Pattern.MULTILINE);
    private final Pattern footnoteRefPattern = Pattern.compile("\\[\\^([a-zA-Z0-9]+)\\]");
    private final Pattern footnoteDefPattern = Pattern.compile("^\\[\\^([a-zA-Z0-9]+)\\]:\\s+(.+?)$", Pattern.MULTILINE);
    private final Pattern autoLinkPattern = Pattern.compile("<((?:http|https|mailto):[^>]+)>");

    public MarkdownService() {
    }

    public MarkdownPreviewResult preview(MarkdownPreviewRequest request) {
        validateRequest(request);

        String source = request.markdownSource();
        long sourceLength = source.length();

        String sourceSummary = generateSourceSummary(source);

        String rawHtml = parseMarkdown(source);

        String safeHtml = sanitizeHtml(rawHtml);

        String sanitizationNotes = extractSanitizationNotes(source);

        return new MarkdownPreviewResult(
                sourceSummary,
                safeHtml,
                SECURITY_POLICY_VERSION,
                sanitizationNotes,
                sourceLength,
                safeHtml.length()
        );
    }

    private void validateRequest(MarkdownPreviewRequest request) {
        if (request == null) {
            throw new MarkdownException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.markdownSource() == null) {
            throw new MarkdownException(ERROR_CODE_NULL_INPUT, "markdownSource cannot be null");
        }
        if (request.markdownSource().isBlank()) {
            throw new MarkdownException(ERROR_CODE_SOURCE_EMPTY, "markdownSource cannot be blank");
        }
        if (request.markdownSource().length() > MAX_SOURCE_LENGTH) {
            throw new MarkdownException(ERROR_CODE_SOURCE_TOO_LARGE,
                    "Source length (" + request.markdownSource().length() + ") exceeds limit (" + MAX_SOURCE_LENGTH + ")");
        }
    }

    private String generateSourceSummary(String source) {
        String plain = stripMarkdownSyntax(source);
        plain = plain.replaceAll("\\s+", " ").trim();
        if (plain.length() <= SUMMARY_LENGTH) {
            return plain;
        }
        return plain.substring(0, SUMMARY_LENGTH) + "...";
    }

    private String stripMarkdownSyntax(String source) {
        String s = source;
        s = s.replaceAll("`[^`\n]+`", "");
        s = s.replaceAll("```[\\s\\S]*?```", "");
        s = s.replaceAll("\\[([^\\]]+)\\]\\([^\\)]+\\)", "$1");
        s = s.replaceAll("!\\[([^\\]]+)\\]\\([^\\)]+\\)", "$1");
        s = s.replaceAll("[*_~#-]", "");
        s = s.replaceAll("\\[\\^[a-zA-Z0-9]+\\]", "");
        return s;
    }

    private String parseMarkdown(String source) {
        String working = source;

        List<String> codeBlocks = new ArrayList<>();
        Matcher blockCodeMatcher = blockCodePattern.matcher(working);
        StringBuffer sb = new StringBuffer();
        int idx = 0;
        while (blockCodeMatcher.find()) {
            String lang = blockCodeMatcher.group(1);
            String code = blockCodeMatcher.group(2);
            codeBlocks.add(htmlEscape(code));
            String replacement = "<pre><code" + (lang.isEmpty() ? "" : " class=\"language-" + lang + "\"") + ">" +
                    "%%CODE_BLOCK_" + (idx++) + "%%</code></pre>";
            blockCodeMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        blockCodeMatcher.appendTail(sb);
        working = sb.toString();

        Matcher inlineCodeMatcher = inlineCodePattern.matcher(working);
        sb = new StringBuffer();
        idx = codeBlocks.size();
        List<String> inlineCodes = new ArrayList<>();
        while (inlineCodeMatcher.find()) {
            String code = inlineCodeMatcher.group(1);
            inlineCodes.add(htmlEscape(code));
            String replacement = "<code>%%INLINE_CODE_" + (idx++) + "%%</code>";
            inlineCodeMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        inlineCodeMatcher.appendTail(sb);
        working = sb.toString();

        working = parseBlockquotes(working);

        Matcher headingMatcher = headingPattern.matcher(working);
        sb = new StringBuffer();
        while (headingMatcher.find()) {
            int level = headingMatcher.group(1).length();
            String text = headingMatcher.group(2);
            String replacement = "<h" + level + ">" + text + "</h" + level + ">";
            headingMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        headingMatcher.appendTail(sb);
        working = sb.toString();

        working = parseTables(working);

        working = parseLists(working);

        working = hrPattern.matcher(working).replaceAll("<hr>");

        Matcher imageMatcher = imagePattern.matcher(working);
        sb = new StringBuffer();
        while (imageMatcher.find()) {
            String alt = imageMatcher.group(1);
            String url = imageMatcher.group(2);
            String urlPart = url.split("\\s+\"")[0].trim();
            String replacement = "<img src=\"" + htmlEscape(urlPart) + "\" alt=\"" + htmlEscape(alt) + "\">";
            imageMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        imageMatcher.appendTail(sb);
        working = sb.toString();

        Matcher linkMatcher = linkPattern.matcher(working);
        sb = new StringBuffer();
        while (linkMatcher.find()) {
            String text = linkMatcher.group(1);
            String url = linkMatcher.group(2);
            String urlPart = url.split("\\s+\"")[0].trim();
            String replacement = "<a href=\"" + htmlEscape(urlPart) + "\">" + text + "</a>";
            linkMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        linkMatcher.appendTail(sb);
        working = sb.toString();

        working = autoLinkPattern.matcher(working).replaceAll("<a href=\"$1\">$1</a>");

        working = boldPattern.matcher(working).replaceAll("<strong>$2</strong>");
        working = italicPattern.matcher(working).replaceAll("<em>$2</em>");
        working = italicAltPattern.matcher(working).replaceAll("<em>$2</em>");
        working = strikePattern.matcher(working).replaceAll("<del>$1</del>");

        working = parseFootnotes(working);

        working = wrapParagraphs(working);

        for (int i = 0; i < codeBlocks.size(); i++) {
            working = working.replace("%%CODE_BLOCK_" + i + "%%", codeBlocks.get(i));
        }
        for (int i = 0; i < inlineCodes.size(); i++) {
            working = working.replace("%%INLINE_CODE_" + (codeBlocks.size() + i) + "%%", inlineCodes.get(i));
        }

        return working;
    }

    private String parseBlockquotes(String source) {
        String[] lines = source.split("\\n");
        StringBuilder result = new StringBuilder();
        boolean inQuote = false;
        StringBuilder quoteContent = new StringBuilder();

        for (String line : lines) {
            if (line.matches("^>\\s?.*")) {
                if (!inQuote) {
                    inQuote = true;
                    quoteContent.setLength(0);
                }
                quoteContent.append(line.replaceAll("^>\\s?", "")).append("\n");
            } else {
                if (inQuote) {
                    result.append("<blockquote>").append(wrapParagraphs(quoteContent.toString().trim())).append("</blockquote>").append("\n");
                    inQuote = false;
                }
                result.append(line).append("\n");
            }
        }
        if (inQuote) {
            result.append("<blockquote>").append(wrapParagraphs(quoteContent.toString().trim())).append("</blockquote>").append("\n");
        }

        return result.toString();
    }

    private String parseLists(String source) {
        String[] lines = source.split("\\n");
        StringBuilder result = new StringBuilder();
        boolean inUl = false;
        boolean inOl = false;
        List<String> ulItems = new ArrayList<>();
        List<String> olItems = new ArrayList<>();

        for (String line : lines) {
            Matcher ulMatcher = ulPattern.matcher(line);
            Matcher olMatcher = olPattern.matcher(line);

            if (ulMatcher.matches()) {
                if (inOl) {
                    result.append("<ol>");
                    for (String item : olItems) {
                        result.append("<li>").append(item).append("</li>");
                    }
                    result.append("</ol>\n");
                    olItems.clear();
                    inOl = false;
                }
                inUl = true;
                ulItems.add(ulMatcher.group(2));
            } else if (olMatcher.matches()) {
                if (inUl) {
                    result.append("<ul>");
                    for (String item : ulItems) {
                        result.append("<li>").append(item).append("</li>");
                    }
                    result.append("</ul>\n");
                    ulItems.clear();
                    inUl = false;
                }
                inOl = true;
                olItems.add(olMatcher.group(2));
            } else {
                if (inUl) {
                    result.append("<ul>");
                    for (String item : ulItems) {
                        result.append("<li>").append(item).append("</li>");
                    }
                    result.append("</ul>\n");
                    ulItems.clear();
                    inUl = false;
                }
                if (inOl) {
                    result.append("<ol>");
                    for (String item : olItems) {
                        result.append("<li>").append(item).append("</li>");
                    }
                    result.append("</ol>\n");
                    olItems.clear();
                    inOl = false;
                }
                result.append(line).append("\n");
            }
        }

        if (inUl) {
            result.append("<ul>");
            for (String item : ulItems) {
                result.append("<li>").append(item).append("</li>");
            }
            result.append("</ul>\n");
        }
        if (inOl) {
            result.append("<ol>");
            for (String item : olItems) {
                result.append("<li>").append(item).append("</li>");
            }
            result.append("</ol>\n");
        }

        return result.toString();
    }

    private String parseTables(String source) {
        String[] lines = source.split("\\n");
        StringBuilder result = new StringBuilder();
        int i = 0;

        while (i < lines.length) {
            if (isTableHeader(lines, i)) {
                StringBuilder table = new StringBuilder();
                table.append("<table>");
                table.append("<thead>");
                table.append("<tr>");
                for (String cell : splitTableRow(lines[i])) {
                    table.append("<th>").append(cell.trim()).append("</th>");
                }
                table.append("</tr>");
                table.append("</thead>");
                i++;

                table.append("<tbody>");
                i++;
                while (i < lines.length && isTableDataLine(lines[i])) {
                    table.append("<tr>");
                    for (String cell : splitTableRow(lines[i])) {
                        table.append("<td>").append(cell.trim()).append("</td>");
                    }
                    table.append("</tr>");
                    i++;
                }
                table.append("</tbody>");
                table.append("</table>\n");
                result.append(table);
            } else {
                result.append(lines[i]).append("\n");
                i++;
            }
        }

        return result.toString();
    }

    private boolean isTableHeader(String[] lines, int idx) {
        if (idx + 1 >= lines.length) return false;
        String header = lines[idx];
        String separator = lines[idx + 1];
        return header.contains("|") && separator.matches("^\\|?[:\\- ]+\\|[:\\- |]+$");
    }

    private boolean isTableDataLine(String line) {
        return line.contains("|") && !line.matches("^[\\-|:\\s]+$");
    }

    private String[] splitTableRow(String line) {
        String trimmed = line.replaceAll("^\\|", "").replaceAll("\\|$", "");
        return trimmed.split("\\|");
    }

    private String parseFootnotes(String source) {
        Set<String> footnoteIds = new HashSet<>();
        Matcher refMatcher = footnoteRefPattern.matcher(source);
        while (refMatcher.find()) {
            footnoteIds.add(refMatcher.group(1));
        }

        String working = footnoteRefPattern.matcher(source)
                .replaceAll("<sup id=\"ref-$1\"><a href=\"#fn-$1\">[$1]</a></sup>");

        Matcher defMatcher = footnoteDefPattern.matcher(working);
        StringBuffer sb = new StringBuffer();
        while (defMatcher.find()) {
            String id = defMatcher.group(1);
            String text = defMatcher.group(2);
            String replacement = "<div class=\"footnotes\"><hr>";
            replacement += "<ol><li id=\"fn-" + id + "\"><p>" + text +
                    " <a href=\"#ref-" + id + "\">&#8617;</a></p></li></ol></div>";
            defMatcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        defMatcher.appendTail(sb);

        return sb.toString();
    }

    private String wrapParagraphs(String source) {
        String[] blocks = source.split("\\n\\s*\\n");
        StringBuilder result = new StringBuilder();

        Pattern blockTag = Pattern.compile("^<(h[1-6]|pre|table|ul|ol|blockquote|hr|div)\\b");

        for (String block : blocks) {
            String trimmed = block.trim();
            if (trimmed.isEmpty()) continue;

            if (blockTag.matcher(trimmed).find() || trimmed.startsWith("</")) {
                result.append(trimmed).append("\n");
            } else {
                result.append("<p>").append(trimmed).append("</p>\n");
            }
        }

        return result.toString();
    }

    private String htmlEscape(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&#39;"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    private String sanitizeHtml(String rawHtml) {
        try {
            Safelist safelist = createSafelist();
            String cleaned = Jsoup.clean(rawHtml, safelist);
            cleaned = enforceProtocolWhitelist(cleaned);
            return cleaned;
        } catch (Exception e) {
            throw new MarkdownException(ERROR_CODE_SANITIZATION_FAILED, "HTML sanitization failed: " + e.getMessage(), e);
        }
    }

    private Safelist createSafelist() {
        Safelist safelist = Safelist.basic();
        safelist.addTags(
                "h1", "h2", "h3", "h4", "h5", "h6",
                "pre", "code",
                "table", "thead", "tbody", "tr", "th", "td",
                "hr",
                "del",
                "div", "sup",
                "blockquote", "ol", "ul", "li",
                "p", "br",
                "strong", "em", "a", "img"
        );
        safelist.addAttributes("a", "href", "id");
        safelist.addAttributes("img", "src", "alt");
        safelist.addAttributes("code", "class");
        safelist.addAttributes("div", "class");
        safelist.addAttributes("sup", "id");
        safelist.addAttributes("*", "id");
        return safelist;
    }

    private String enforceProtocolWhitelist(String html) {
        return html.replaceAll(
                "href=\"(?!((?:http|https|mailto):|#))([^\"]+)\"",
                "href=\"#blocked\""
        ).replaceAll(
                "src=\"(?!(?:http|https):)([^\"]+)\"",
                "src=\"data:image/gif;base64,R0lGODlhAQABAIAAAP///wAAACH5BAEAAAAALAAAAAABAAEAAAICRAEAOw==\""
        );
    }

    private String extractSanitizationNotes(String source) {
        List<String> notes = new ArrayList<>();

        if (source.contains("<script") || source.contains("javascript:")) {
            notes.add("SCRIPT_TAG_BLOCKED");
        }

        Pattern eventPattern = Pattern.compile("\\s(on\\w+)=[\"\']", Pattern.CASE_INSENSITIVE);
        if (eventPattern.matcher(source).find()) {
            notes.add("EVENT_ATTRIBUTES_REMOVED");
        }

        if (source.contains("<iframe") || source.contains("<object")) {
            notes.add("EMBED_TAGS_BLOCKED");
        }

        if (notes.isEmpty()) {
            return "";
        }
        return String.join(",", notes);
    }

    public static String getSecurityPolicyVersion() {
        return SECURITY_POLICY_VERSION;
    }

    public static int getMaxSourceLength() {
        return MAX_SOURCE_LENGTH;
    }

    public static Set<String> getAllowedProtocols() {
        return ALLOWED_PROTOCOLS;
    }
}
