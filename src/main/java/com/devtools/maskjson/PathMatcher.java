package com.devtools.maskjson;

import java.util.ArrayList;
import java.util.List;

public class PathMatcher {

    private static final String WILDCARD_ALL = "**";
    private static final String WILDCARD_SINGLE = "*";
    private static final String ARRAY_WILDCARD = "[*]";

    private final String pattern;
    private final List<String> segments;
    private final PatternType patternType;

    public enum PatternType {
        EXACT,
        SUFFIX,
        PREFIX,
        CONTAINS,
        COMPLEX
    }

    public PathMatcher(String pattern) {
        if (pattern == null || pattern.isBlank()) {
            throw new IllegalArgumentException("Pattern cannot be blank");
        }
        this.pattern = pattern;
        this.segments = parseSegments(pattern);
        this.patternType = classifyPattern(pattern, segments);
    }

    private List<String> parseSegments(String pattern) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inBracket = false;

        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '[') {
                inBracket = true;
                current.append(c);
            } else if (c == ']') {
                inBracket = false;
                current.append(c);
                result.add(current.toString());
                current.setLength(0);
            } else if (c == '.' && !inBracket) {
                if (current.length() > 0) {
                    result.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            result.add(current.toString());
        }
        return result;
    }

    private PatternType classifyPattern(String pattern, List<String> segments) {
        boolean hasWild = false;
        boolean hasDoubleStar = false;
        for (String seg : segments) {
            if (seg.contains(WILDCARD_ALL)) {
                hasDoubleStar = true;
            }
            if (seg.contains(WILDCARD_SINGLE) && !seg.equals(ARRAY_WILDCARD)) {
                hasWild = true;
            }
        }

        if (hasDoubleStar) {
            return PatternType.COMPLEX;
        }
        if (hasWild) {
            if (segments.size() == 1) {
                String s = segments.get(0);
                if (s.startsWith(WILDCARD_SINGLE) && !s.substring(1).contains(WILDCARD_SINGLE)) {
                    return PatternType.SUFFIX;
                }
                if (s.endsWith(WILDCARD_SINGLE) && !s.substring(0, s.length() - 1).contains(WILDCARD_SINGLE)) {
                    return PatternType.PREFIX;
                }
            }
            return PatternType.CONTAINS;
        }
        return PatternType.EXACT;
    }

    public boolean matches(List<String> pathSegments, boolean isArrayIndex) {
        if (pathSegments == null || pathSegments.isEmpty()) {
            return matchesEmpty();
        }
        return matchSegments(segments, pathSegments, 0, 0);
    }

    private boolean matchesEmpty() {
        return segments.isEmpty() || 
               (segments.size() == 1 && segments.get(0).equals(WILDCARD_ALL));
    }

    private boolean matchSegments(List<String> patternSegs, List<String> pathSegs, int pIdx, int pathIdx) {
        while (pIdx < patternSegs.size()) {
            String pat = patternSegs.get(pIdx);

            if (pat.equals(WILDCARD_ALL)) {
                if (pIdx == patternSegs.size() - 1) {
                    return true;
                }
                String nextPat = patternSegs.get(pIdx + 1);
                for (int i = pathIdx; i <= pathSegs.size(); i++) {
                    if (matchSegment(nextPat, getSegmentOrNull(pathSegs, i), false) &&
                        matchSegments(patternSegs, pathSegs, pIdx + 2, i + 1)) {
                        return true;
                    }
                }
                return false;
            }

            if (pathIdx >= pathSegs.size()) {
                return false;
            }

            String pathSeg = pathSegs.get(pathIdx);
            if (!matchSegment(pat, pathSeg, false)) {
                return false;
            }
            pIdx++;
            pathIdx++;
        }
        return pIdx == patternSegs.size() && pathIdx == pathSegs.size();
    }

    private String getSegmentOrNull(List<String> segs, int idx) {
        if (idx >= 0 && idx < segs.size()) {
            return segs.get(idx);
        }
        return null;
    }

    private boolean matchSegment(String pat, String pathSeg, boolean isArray) {
        if (pathSeg == null) {
            return false;
        }
        if (pat.equals(WILDCARD_SINGLE)) {
            return true;
        }
        if (pat.equals(ARRAY_WILDCARD)) {
            return isNumeric(pathSeg);
        }
        if (!pat.contains(WILDCARD_SINGLE)) {
            return pat.equals(pathSeg);
        }
        return matchWildcard(pat, pathSeg);
    }

    private boolean matchWildcard(String pattern, String text) {
        boolean[][] dp = new boolean[pattern.length() + 1][text.length() + 1];
        dp[0][0] = true;

        for (int i = 1; i <= pattern.length(); i++) {
            if (pattern.charAt(i - 1) == '*') {
                dp[i][0] = dp[i - 1][0];
            }
        }

        for (int i = 1; i <= pattern.length(); i++) {
            for (int j = 1; j <= text.length(); j++) {
                char pc = pattern.charAt(i - 1);
                char tc = text.charAt(j - 1);

                if (pc == '*') {
                    dp[i][j] = dp[i - 1][j] || dp[i][j - 1];
                } else if (pc == tc) {
                    dp[i][j] = dp[i - 1][j - 1];
                }
            }
        }
        return dp[pattern.length()][text.length()];
    }

    private boolean isNumeric(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (char c : s.toCharArray()) {
            if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }

    public String getPattern() {
        return pattern;
    }

    public PatternType getPatternType() {
        return patternType;
    }

    public int getSegmentCount() {
        return segments.size();
    }

    public static List<String> pathToList(String path) {
        if (path == null || path.isBlank()) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inBracket = false;

        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '[') {
                inBracket = true;
                if (current.length() > 0) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                current.append(c);
            } else if (c == ']') {
                current.append(c);
                inBracket = false;
                result.add(current.toString());
                current.setLength(0);
            } else if (c == '.' && !inBracket) {
                if (current.length() > 0) {
                    result.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            result.add(current.toString());
        }

        List<String> expanded = new ArrayList<>();
        for (String seg : result) {
            if (seg.startsWith("[") && seg.endsWith("]")) {
                expanded.add(seg.substring(1, seg.length() - 1));
            } else {
                expanded.add(seg);
            }
        }
        return expanded;
    }
}
