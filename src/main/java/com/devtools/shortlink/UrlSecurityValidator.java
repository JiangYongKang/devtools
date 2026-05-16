package com.devtools.shortlink;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

public class UrlSecurityValidator {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_URL_TOO_LONG = "URL_TOO_LONG";
    private static final String ERROR_CODE_INVALID_URL = "INVALID_URL";
    private static final String ERROR_CODE_SCHEME_NOT_ALLOWED = "SCHEME_NOT_ALLOWED";
    private static final String ERROR_CODE_PRIVATE_NETWORK = "PRIVATE_NETWORK";
    private static final String ERROR_CODE_FILE_PROTOCOL = "FILE_PROTOCOL";
    private static final String ERROR_CODE_FRAGMENT_TOO_LONG = "FRAGMENT_TOO_LONG";
    private static final String ERROR_CODE_NOT_IN_ALLOWLIST = "NOT_IN_ALLOWLIST";

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    private static final Set<String> PRIVATE_HOST_PATTERNS = Set.of(
            "localhost", "127.0.0.1", "::1"
    );

    private static final Pattern IPV4_PRIVATE_PATTERN = Pattern.compile(
            "^(10\\.|172\\.(1[6-9]|2[0-9]|3[0-1])\\.|192\\.168\\.|127\\.|0\\.|169\\.254\\.)"
    );

    private static final Pattern IPV6_LINK_LOCAL_PATTERN = Pattern.compile(
            "^fe80:"
    );

    private final Set<String> allowList;
    private final boolean allowListEnabled;

    /**
     * 构造 URL 安全校验器。
     *
     * <p>目标 URL 不可信假设：所有输入 URL 视为恶意构造，必须经过完整校验后才能使用。
     *
     * <p>SSRF 缓解策略：
     * <ul>
     *   <li>拒绝 file: 协议，防止读取本地文件</li>
     *   <li>拒绝私网地址，防止探测内网服务</li>
     *   <li>限制协议仅为 http/https</li>
     *   <li>长度上界防止资源消耗</li>
     * </ul>
     *
     * <p>允许列表语义：使用交集语义，URL 主机必须与至少一个允许项匹配。
     * 匹配规则：精确主机匹配、子域名后缀匹配。
     */
    public UrlSecurityValidator() {
        this.allowList = Collections.emptySet();
        this.allowListEnabled = false;
    }

    public UrlSecurityValidator(Set<String> allowList) {
        this.allowList = allowList != null ? new HashSet<>(allowList) : Collections.emptySet();
        this.allowListEnabled = !this.allowList.isEmpty();
    }

    /**
     * 校验目标 URL 安全性。
     *
     * <p>校验失败补偿语义：校验失败直接抛出异常，不生成可解析 slug；
     * 错误体不包含内网诊断细节。
     *
     * <p>禁止静默绕过：任何违反规则的 URL 必须抛出异常，禁止降级为空串成功。
     */
    public void validate(String url) {
        if (url == null || url.isEmpty()) {
            throw new ShortLinkException(ERROR_CODE_NULL_INPUT, "Target URL cannot be null or empty");
        }

        if (url.length() > ShortLinkConfig.MAX_TARGET_URL_LENGTH) {
            throw new ShortLinkException(ERROR_CODE_URL_TOO_LONG,
                    "Target URL exceeds maximum length: " + url.length() + " > "
                            + ShortLinkConfig.MAX_TARGET_URL_LENGTH);
        }

        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new ShortLinkException(ERROR_CODE_INVALID_URL, "Invalid URL syntax");
        }

        String scheme = uri.getScheme();
        if (scheme == null) {
            throw new ShortLinkException(ERROR_CODE_SCHEME_NOT_ALLOWED, "Missing URL scheme");
        }

        String schemeLower = scheme.toLowerCase();
        if ("file".equals(schemeLower)) {
            throw new ShortLinkException(ERROR_CODE_FILE_PROTOCOL, "File protocol not allowed");
        }
        if (!ALLOWED_SCHEMES.contains(schemeLower)) {
            throw new ShortLinkException(ERROR_CODE_SCHEME_NOT_ALLOWED,
                    "Scheme not allowed: " + scheme);
        }

        String host = uri.getHost();
        if (host != null) {
            String hostLower = host.toLowerCase();
            if (PRIVATE_HOST_PATTERNS.contains(hostLower)) {
                throw new ShortLinkException(ERROR_CODE_PRIVATE_NETWORK, "Private network access denied");
            }
            if (IPV4_PRIVATE_PATTERN.matcher(hostLower).find()) {
                throw new ShortLinkException(ERROR_CODE_PRIVATE_NETWORK, "Private network access denied");
            }
            if (IPV6_LINK_LOCAL_PATTERN.matcher(hostLower).find()) {
                throw new ShortLinkException(ERROR_CODE_PRIVATE_NETWORK, "Private network access denied");
            }
            if (hostLower.endsWith(".internal") || hostLower.endsWith(".local")) {
                throw new ShortLinkException(ERROR_CODE_PRIVATE_NETWORK, "Private network access denied");
            }
        }

        String fragment = uri.getFragment();
        if (fragment != null && fragment.length() > ShortLinkConfig.MAX_URL_FRAGMENT_LENGTH) {
            throw new ShortLinkException(ERROR_CODE_FRAGMENT_TOO_LONG,
                    "URL fragment exceeds maximum length");
        }

        if (allowListEnabled && host != null) {
            if (!isHostInAllowList(host.toLowerCase())) {
                throw new ShortLinkException(ERROR_CODE_NOT_IN_ALLOWLIST,
                        "Host not in allow list");
            }
        }
    }

    private boolean isHostInAllowList(String host) {
        for (String allowed : allowList) {
            String allowedLower = allowed.toLowerCase();
            if (host.equals(allowedLower)) {
                return true;
            }
            if (allowedLower.startsWith(".") && host.endsWith(allowedLower)) {
                return true;
            }
            if (host.endsWith("." + allowedLower)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 校验并规范化 URL。
     *
     * <p>静默拒绝策略：校验失败直接抛出，不返回可解析 slug。
     * 内网诊断细节（如具体 IP 地址）不体现在错误消息中。
     */
    public String validateAndNormalize(String url) {
        validate(url);
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme().toLowerCase();
            String host = uri.getHost();
            int port = uri.getPort();
            String path = uri.getRawPath();
            String query = uri.getRawQuery();
            String fragment = uri.getRawFragment();

            StringBuilder normalized = new StringBuilder();
            normalized.append(scheme).append("://");
            if (host != null) {
                normalized.append(host);
            }
            if (port != -1) {
                normalized.append(":").append(port);
            }
            if (path != null && !path.isEmpty()) {
                normalized.append(path);
            } else {
                normalized.append("/");
            }
            if (query != null) {
                normalized.append("?").append(query);
            }
            if (fragment != null) {
                normalized.append("#").append(fragment);
            }
            return normalized.toString();
        } catch (URISyntaxException e) {
            throw new ShortLinkException(ERROR_CODE_INVALID_URL, "Invalid URL syntax");
        }
    }

    public Set<String> getAllowList() {
        return Collections.unmodifiableSet(allowList);
    }

    public boolean isAllowListEnabled() {
        return allowListEnabled;
    }
}
