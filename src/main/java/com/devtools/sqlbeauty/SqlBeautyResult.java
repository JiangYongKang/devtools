package com.devtools.sqlbeauty;

import java.util.List;

public record SqlBeautyResult(
        String formattedSql,
        List<HighlightSpan> highlights,
        int statementCount,
        int originalLineCount,
        int formattedLineCount
) {

    public record HighlightSpan(
            TokenType type,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            String originalText,
            String formattedText
    ) {
    }

    public enum TokenType {
        KEYWORD,
        IDENTIFIER,
        STRING,
        NUMBER,
        OPERATOR,
        COMMENT,
        PUNCTUATION,
        FUNCTION,
        DATATYPE
    }
}
