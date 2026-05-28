package com.devtools.richtextsanitize;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.springframework.stereotype.Service;

/**
 * 富文本消毒核心服务。
 * 职责单源：白名单匹配、危险标签/属性剥离、witness 聚合、摘要生成、策略版本绑定。
 * 禁止在 Controller 或适配层复制第二套标签相等语义。
 *
 * 并发批量校验语义：只读策略快照，不做写操作，结果顺序稳定。
 * 日处理百万级稿件假设：单线程约 1ms/条（基于 64KB 文档），8 核可承载约 700 万/天。
 *
 * 剔除与整文拒绝差异：
 * - 剔除：危险标签/属性被移除，文档剩余部分继续消毒，返回 sanitizedHtml 带 strippedCount > 0；
 * - 整文拒绝：嵌套超限或字节超限且 failOn*=true，返回空 sanitizedHtml，success=false。
 */
@Service
public class RichTextSanitizeService {

    /**
     * 中文说明：单条富文本消毒入口。
     * 嵌套深度上界：MAX_NESTING_DEPTH=16，超过后从超限节点开始剥离或整文拒绝；
     * URL 协议占位：仅允许 http:/https:/mailto:，相对路径也允许；
     * witness 截断：MAX_WITNESS_COUNT=64，超过后保留前 64 条并标记 witnessTruncated=true；
     * 最坏情况标签数上界：WORST_CASE_TAG_COUNT=6553（64KB/10），解析阶段 jsoup 自有限制。
     *
     * @param docId            文档标识
     * @param html             原始 HTML
     * @param failOnUnknownTag true 时未知标签导致整文拒绝
     * @param failOnNestedDepth true 时嵌套超限导致整文拒绝
     * @return 消毒结果（永不为 null）
     */
    public SanitizeResult sanitize(String docId, String html, boolean failOnUnknownTag, boolean failOnNestedDepth) {
        if (html == null) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.INVALID_FORMAT,
                    "null html",
                    "html must not be null");
        }

        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        boolean documentTruncated = false;
        String processedHtml = html;

        if (bytes.length > RichTextSanitizeLimits.MAX_DOCUMENT_BYTES) {
            documentTruncated = true;
            int truncateLen = 0;
            for (int i = 0; i < html.length() && truncateLen < RichTextSanitizeLimits.MAX_DOCUMENT_BYTES; i++) {
                truncateLen += html.substring(i, i + 1).getBytes(StandardCharsets.UTF_8).length;
                if (truncateLen > RichTextSanitizeLimits.MAX_DOCUMENT_BYTES) {
                    processedHtml = html.substring(0, i);
                    break;
                }
            }
        }

        Document doc = Jsoup.parseBodyFragment(processedHtml);
        Element body = doc.body();

        List<RichTextSanitizeApiResponse.StrippedWitness> witnesses = new ArrayList<>();
        Set<String> unknownTags = new LinkedHashSet<>();
        int[] strippedCount = {0};
        boolean[] witnessTruncated = {false};

        sanitizeElement(body, 0, failOnUnknownTag, failOnNestedDepth, witnesses, unknownTags, strippedCount, witnessTruncated);

        Document.OutputSettings settings = new Document.OutputSettings();
        settings.prettyPrint(false);
        doc.outputSettings(settings);
        String sanitizedHtml = body.html();
        String summary = generateSummary(sanitizedHtml);

        return new SanitizeResult(
                docId,
                RichTextSanitizeLimits.POLICY_VERSION,
                TagWhitelist.getVersion(),
                sanitizedHtml,
                summary,
                !documentTruncated,
                strippedCount[0],
                witnessTruncated[0],
                Collections.unmodifiableList(witnesses),
                Collections.unmodifiableList(new ArrayList<>(unknownTags)),
                documentTruncated);
    }

    /**
     * 中文说明：递归消毒元素。
     * 从后向前遍历子节点避免遍历时删除导致的跳过问题；
     * 嵌套深度从 1 开始计数（body 子元素为第 1 层）。
     */
    private void sanitizeElement(
            Element parent,
            int depth,
            boolean failOnUnknownTag,
            boolean failOnNestedDepth,
            List<RichTextSanitizeApiResponse.StrippedWitness> witnesses,
            Set<String> unknownTags,
            int[] strippedCount,
            boolean[] witnessTruncated) {

        List<Node> children = new ArrayList<>(parent.childNodes());
        for (int i = children.size() - 1; i >= 0; i--) {
            Node node = children.get(i);
            if (!(node instanceof Element el)) {
                continue;
            }

            String tagName = el.tagName().toLowerCase();
            int currentDepth = depth + 1;

            if (currentDepth > RichTextSanitizeLimits.MAX_NESTING_DEPTH) {
                if (failOnNestedDepth) {
                    throw new RichTextSanitizeException(
                            RichTextSanitizeException.ErrorCode.NESTING_BLOCKED,
                            "nesting depth exceeded and failOnNestedDepth=true",
                            "maxDepth=" + RichTextSanitizeLimits.MAX_NESTING_DEPTH
                                    + ", actual=" + currentDepth + ", tag=" + tagName);
                } else {
                    addWitness(witnesses, witnessTruncated, strippedCount,
                            new RichTextSanitizeApiResponse.StrippedWitness(
                                    "NESTING_OVERFLOW",
                                    "MEDIUM",
                                    tagName,
                                    null,
                                    "nesting depth exceeded at depth " + currentDepth,
                                    currentDepth));
                    el.remove();
                    continue;
                }
            }

            if (TagWhitelist.isDangerousTag(tagName)) {
                addWitness(witnesses, witnessTruncated, strippedCount,
                        new RichTextSanitizeApiResponse.StrippedWitness(
                                "DANGEROUS_TAG",
                                "HIGH",
                                tagName,
                                null,
                                "dangerous tag stripped",
                                currentDepth));
                el.remove();
                continue;
            }

            if (!TagWhitelist.isTagAllowed(tagName)) {
                unknownTags.add(tagName);
                if (failOnUnknownTag) {
                    throw new RichTextSanitizeException(
                            RichTextSanitizeException.ErrorCode.UNKNOWN_TAG_BLOCKED,
                            "unknown tag found and failOnUnknownTag=true",
                            "tag=" + tagName);
                } else {
                    addWitness(witnesses, witnessTruncated, strippedCount,
                            new RichTextSanitizeApiResponse.StrippedWitness(
                                    "UNKNOWN_TAG",
                                    "MEDIUM",
                                    tagName,
                                    null,
                                    "unknown tag stripped",
                                    currentDepth));
                    el.remove();
                    continue;
                }
            }

            List<String> attrsToRemove = new ArrayList<>();
            for (org.jsoup.nodes.Attribute attr : el.attributes()) {
                String attrName = attr.getKey().toLowerCase();
                if (!TagWhitelist.isAttributeAllowed(tagName, attrName)) {
                    String severity = attrName.startsWith("on") ? "HIGH" : "LOW";
                    addWitness(witnesses, witnessTruncated, strippedCount,
                            new RichTextSanitizeApiResponse.StrippedWitness(
                                    "DANGEROUS_ATTR",
                                    severity,
                                    tagName,
                                    attrName,
                                    "dangerous attribute stripped",
                                    currentDepth));
                    attrsToRemove.add(attr.getKey());
                    continue;
                }
                if (TagWhitelist.isUrlAttribute(tagName, attrName)) {
                    String url = attr.getValue();
                    if (!TagWhitelist.isUrlSchemeSafe(url)) {
                        addWitness(witnesses, witnessTruncated, strippedCount,
                                new RichTextSanitizeApiResponse.StrippedWitness(
                                        "UNSAFE_URL",
                                        "HIGH",
                                        tagName,
                                        attrName,
                                        "unsafe URL scheme stripped: " + truncateUrl(url),
                                        currentDepth));
                        attrsToRemove.add(attr.getKey());
                    }
                }
            }
            for (String attrKey : attrsToRemove) {
                el.removeAttr(attrKey);
            }

            sanitizeElement(el, currentDepth, failOnUnknownTag, failOnNestedDepth,
                    witnesses, unknownTags, strippedCount, witnessTruncated);
        }
    }

    /**
     * 中文说明：批量消毒。
     * 对每个请求独立调用 sanitize；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读策略快照，不做写操作，结果顺序稳定。
     */
    public BatchResult sanitizeBatch(List<RichTextSanitizeApiRequest> items) {
        if (items == null) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > RichTextSanitizeLimits.MAX_BATCH_ITEMS) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + RichTextSanitizeLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<SanitizeResult> results = new ArrayList<>(items.size());
        List<RichTextSanitizeBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            RichTextSanitizeApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new RichTextSanitizeBatchApiResponse.BatchFailure(
                        i,
                        RichTextSanitizeException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(sanitize(r.docId(), r.html(), r.failOnUnknownTag(), r.failOnNestedDepth()));
            } catch (RichTextSanitizeException ex) {
                results.add(null);
                failures.add(new RichTextSanitizeBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：校验请求的策略版本是否与服务端一致。
     * 版本不一致时抛出 VERSION_MISMATCH 异常。
     */
    public void validatePolicyVersion(String requestVersion) {
        if (requestVersion != null && !requestVersion.isEmpty()
                && !RichTextSanitizeLimits.POLICY_VERSION.equals(requestVersion)) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.VERSION_MISMATCH,
                    "policy version mismatch",
                    "expected=" + RichTextSanitizeLimits.POLICY_VERSION + ", actual=" + requestVersion);
        }
    }

    /**
     * 中文说明：生成消毒后摘要占位。
     * 提取纯文本，最大 200 字符，超出部分省略为 ...
     */
    private String generateSummary(String sanitizedHtml) {
        String text = Jsoup.parse(sanitizedHtml).text();
        if (text.length() <= RichTextSanitizeLimits.MAX_SUMMARY_LENGTH) {
            return text;
        }
        return text.substring(0, RichTextSanitizeLimits.MAX_SUMMARY_LENGTH - 3) + "...";
    }

    /**
     * 中文说明：添加 witness，超过 MAX_WITNESS_COUNT 时标记截断并丢弃后续。
     */
    private void addWitness(
            List<RichTextSanitizeApiResponse.StrippedWitness> witnesses,
            boolean[] truncated,
            int[] count,
            RichTextSanitizeApiResponse.StrippedWitness w) {
        count[0]++;
        if (witnesses.size() >= RichTextSanitizeLimits.MAX_WITNESS_COUNT) {
            truncated[0] = true;
            return;
        }
        witnesses.add(w);
    }

    /**
     * 中文说明：URL 截断显示，避免 witness 过长。
     */
    private String truncateUrl(String url) {
        if (url == null || url.length() <= 80) {
            return url;
        }
        return url.substring(0, 77) + "...";
    }

    /**
     * 中文说明：单条消毒结果。
     * 与 RichTextSanitizeApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record SanitizeResult(
            String docId,
            String policyVersion,
            String whitelistVersion,
            String sanitizedHtml,
            String summary,
            boolean success,
            int strippedCount,
            boolean witnessTruncated,
            List<RichTextSanitizeApiResponse.StrippedWitness> witnesses,
            List<String> unknownTags,
            boolean documentTruncated
    ) {
    }

    /**
     * 中文说明：批量消毒结果。
     * 与 RichTextSanitizeBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<SanitizeResult> results,
            List<RichTextSanitizeBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
