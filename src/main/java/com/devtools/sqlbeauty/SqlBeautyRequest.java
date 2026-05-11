package com.devtools.sqlbeauty;

public record SqlBeautyRequest(
        String sql,
        Dialect dialect,
        KeywordCase keywordCase,
        IndentType indentType,
        Integer indentWidth,
        LineBreakStyle lineBreakStyle,
        CommentPolicy commentPolicy,
        Boolean includeHighlight,
        Integer maxInputSizeKb,
        Integer maxNestingDepth
) {

    public enum Dialect {
        ANSI,
        MYSQL,
        POSTGRESQL,
        ORACLE,
        SQLSERVER
    }

    public enum KeywordCase {
        PRESERVE,
        UPPER,
        LOWER
    }

    public enum IndentType {
        SPACE,
        TAB
    }

    public enum LineBreakStyle {
        CR,
        LF,
        CRLF,
        PRESERVE
    }

    public enum CommentPolicy {
        KEEP,
        REMOVE,
        REMOVE_LINE,
        REMOVE_BLOCK
    }

    public static SqlBeautyRequest withDefaults(String sql) {
        return new SqlBeautyRequest(
                sql,
                Dialect.ANSI,
                KeywordCase.UPPER,
                IndentType.SPACE,
                4,
                LineBreakStyle.LF,
                CommentPolicy.KEEP,
                false,
                1024,
                32
        );
    }

    public Dialect dialectOrDefault() {
        return dialect != null ? dialect : Dialect.ANSI;
    }

    public KeywordCase keywordCaseOrDefault() {
        return keywordCase != null ? keywordCase : KeywordCase.UPPER;
    }

    public IndentType indentTypeOrDefault() {
        return indentType != null ? indentType : IndentType.SPACE;
    }

    public int indentWidthOrDefault() {
        return indentWidth != null ? indentWidth : 4;
    }

    public LineBreakStyle lineBreakStyleOrDefault() {
        return lineBreakStyle != null ? lineBreakStyle : LineBreakStyle.LF;
    }

    public CommentPolicy commentPolicyOrDefault() {
        return commentPolicy != null ? commentPolicy : CommentPolicy.KEEP;
    }

    public boolean includeHighlightOrDefault() {
        return includeHighlight != null ? includeHighlight : false;
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb != null ? maxInputSizeKb : 1024;
    }

    public int maxNestingDepthOrDefault() {
        return maxNestingDepth != null ? maxNestingDepth : 32;
    }
}
