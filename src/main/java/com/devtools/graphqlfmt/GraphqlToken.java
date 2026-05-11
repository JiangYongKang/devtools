package com.devtools.graphqlfmt;

public record GraphqlToken(
        GraphqlTokenType type,
        String text,
        int line,
        int col,
        boolean hasNewline
) {
}
