package com.devtools.cookieparse;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

public class CookieHeaderParser {
    private static final Set<String> RECOGNIZED_ATTRIBUTES = Set.of(
        "secure", "httponly", "samesite", "domain", "path",
        "expires", "max-age", "partitioned", "priority"
    );

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, dd-MMM-yyyy HH:mm:ss zzz"),
        DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss yyyy")
    );

    private final CookiePolicyConfig policyConfig;

    public CookieHeaderParser(CookiePolicyConfig policyConfig) {
        this.policyConfig = policyConfig;
    }

    public List<ParsedCookie> parseSetCookieHeaders(List<String> headers, int batchIndex) {
        List<ParsedCookie> result = new ArrayList<>();
        int cookieCount = 0;

        for (int headerIdx = 0; headerIdx < headers.size(); headerIdx++) {
            String header = headers.get(headerIdx);
            if (header == null || header.isBlank()) continue;

            List<String> cookieStrings = splitMultipleCookies(header);
            for (int cookieIdx = 0; cookieIdx < cookieStrings.size(); cookieIdx++) {
                String cookieStr = cookieStrings.get(cookieIdx);
                if (cookieCount >= policyConfig.maxCookiesPerResponse()) {
                    throw new CookieParseException(
                        CookieParseErrorCode.COOKIE_COUNT_EXCEEDED,
                        batchIndex,
                        "Cookie count exceeds limit: " + cookieCount + " > " + policyConfig.maxCookiesPerResponse()
                    );
                }
                ParsedCookie cookie = parseSingleCookie(cookieStr, cookieCount, batchIndex);
                result.add(cookie);
                cookieCount++;
            }
        }
        return result;
    }

    private List<String> splitMultipleCookies(String header) {
        List<String> cookies = new ArrayList<>();
        int start = 0;
        int depth = 0;
        for (int i = 0; i < header.length(); i++) {
            char c = header.charAt(i);
            if (c == '"') {
                depth = 1 - depth;
            } else if (c == ',' && depth == 0) {
                String part = header.substring(start, i).trim();
                if (!part.isEmpty()) cookies.add(part);
                start = i + 1;
            }
        }
        String last = header.substring(start).trim();
        if (!last.isEmpty()) cookies.add(last);
        return cookies;
    }

    private ParsedCookie parseSingleCookie(String cookieStr, int cookieIndex, int batchIndex) {
        List<String> parts = splitBySemicolonWithQuotes(cookieStr);
        if (parts.isEmpty()) {
            throw new CookieParseException(CookieParseErrorCode.SYNTAX_ERROR, batchIndex, "Empty cookie");
        }

        String nameValue = parts.get(0);
        int eqIdx = nameValue.indexOf('=');
        if (eqIdx <= 0) {
            throw new CookieParseException(CookieParseErrorCode.SYNTAX_ERROR, batchIndex, "Invalid cookie name-value pair");
        }

        String name = nameValue.substring(0, eqIdx).trim();
        String value = nameValue.substring(eqIdx + 1).trim();

        boolean secure = false;
        boolean httpOnly = false;
        SameSiteValue sameSite = SameSiteValue.NOT_SPECIFIED;
        String domain = null;
        String path = null;
        Instant expires = null;
        Long maxAge = null;
        boolean partitioned = false;
        List<CookieAttribute> unmodeled = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        int attrIndex = 0;

        for (int i = 1; i < parts.size(); i++) {
            String part = parts.get(i).trim();
            if (part.isEmpty()) continue;

            String attrName;
            String attrValue = null;
            int attrEqIdx = part.indexOf('=');
            if (attrEqIdx > 0) {
                attrName = part.substring(0, attrEqIdx).trim().toLowerCase(Locale.ROOT);
                attrValue = part.substring(attrEqIdx + 1).trim();
            } else {
                attrName = part.toLowerCase(Locale.ROOT);
            }

            if (attrName.length() > policyConfig.maxAttributeLength()) {
                throw new CookieParseException(
                    CookieParseErrorCode.ATTRIBUTE_LENGTH_EXCEEDED,
                    batchIndex,
                    "Attribute name too long: " + attrName.length()
                );
            }

            switch (attrName) {
                case "secure" -> secure = true;
                case "httponly" -> httpOnly = true;
                case "samesite" -> sameSite = parseSameSite(attrValue);
                case "domain" -> domain = attrValue;
                case "path" -> path = attrValue;
                case "expires" -> expires = parseExpires(attrValue, batchIndex, warnings);
                case "max-age" -> maxAge = parseMaxAge(attrValue, batchIndex);
                case "partitioned" -> partitioned = true;
                default -> unmodeled.add(new CookieAttribute(attrName, attrValue, false, attrIndex));
            }
            attrIndex++;
        }

        return new ParsedCookie(
            name, value, secure, httpOnly, sameSite,
            domain, path, expires, maxAge, partitioned,
            unmodeled, warnings, cookieIndex
        );
    }

    private SameSiteValue parseSameSite(String value) {
        if (value == null) return SameSiteValue.NOT_SPECIFIED;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "strict" -> SameSiteValue.STRICT;
            case "lax" -> SameSiteValue.LAX;
            case "none" -> SameSiteValue.NONE;
            default -> SameSiteValue.NOT_SPECIFIED;
        };
    }

    private Instant parseExpires(String value, int batchIndex, List<String> warnings) {
        if (value == null) return null;
        for (DateTimeFormatter formatter : DATE_FORMATTERS) {
            try {
                return Instant.from(formatter.parse(value));
            } catch (DateTimeParseException ignored) {}
        }
        warnings.add("Invalid Expires format: " + value);
        return null;
    }

    private Long parseMaxAge(String value, int batchIndex) {
        if (value == null) return null;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new CookieParseException(CookieParseErrorCode.SYNTAX_ERROR, batchIndex, "Invalid Max-Age: " + value);
        }
    }

    private List<String> splitBySemicolonWithQuotes(String str) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        int depth = 0;
        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);
            if (c == '"') {
                depth = 1 - depth;
            } else if (c == ';' && depth == 0) {
                parts.add(str.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(str.substring(start));
        return parts;
    }
}
