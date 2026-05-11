package com.devtools.graphqlfmt;

public record GraphqlFormatRequest(
        String graphqlString,
        IndentType indentType,
        int indentWidth,
        CommentPolicy commentPolicy,
        DescriptionPolicy descriptionPolicy,
        int maxInputSizeKb,
        int maxNestingDepth
) {

    public enum IndentType {
        SPACE, TAB
    }

    public enum CommentPolicy {
        REMOVE_ALL,
        KEEP_ALL
    }

    public enum DescriptionPolicy {
        REMOVE,
        KEEP
    }

    public static GraphqlFormatRequest withDefaults(String graphqlString) {
        return new GraphqlFormatRequest(
                graphqlString,
                IndentType.SPACE,
                2,
                CommentPolicy.KEEP_ALL,
                DescriptionPolicy.KEEP,
                1024,
                64
        );
    }

    public static GraphqlFormatRequest withDefaults(String graphqlString, IndentType indentType, int indentWidth) {
        return new GraphqlFormatRequest(
                graphqlString,
                indentType,
                indentWidth,
                CommentPolicy.KEEP_ALL,
                DescriptionPolicy.KEEP,
                1024,
                64
        );
    }

    public IndentType indentTypeOrDefault() {
        return indentType != null ? indentType : IndentType.SPACE;
    }

    public int indentWidthOrDefault() {
        return indentWidth > 0 ? indentWidth : 2;
    }

    public CommentPolicy commentPolicyOrDefault() {
        return commentPolicy != null ? commentPolicy : CommentPolicy.KEEP_ALL;
    }

    public DescriptionPolicy descriptionPolicyOrDefault() {
        return descriptionPolicy != null ? descriptionPolicy : DescriptionPolicy.KEEP;
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb > 0 ? maxInputSizeKb : 1024;
    }

    public int maxNestingDepthOrDefault() {
        return maxNestingDepth > 0 ? maxNestingDepth : 64;
    }
}
