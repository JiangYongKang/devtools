package com.devtools.graphqlfmt;

public record GraphqlCompressRequest(
        String graphqlString,
        GraphqlFormatRequest.CommentPolicy commentPolicy,
        GraphqlFormatRequest.DescriptionPolicy descriptionPolicy,
        int maxInputSizeKb,
        int maxNestingDepth
) {

    public static GraphqlCompressRequest withDefaults(String graphqlString) {
        return new GraphqlCompressRequest(
                graphqlString,
                GraphqlFormatRequest.CommentPolicy.REMOVE_ALL,
                GraphqlFormatRequest.DescriptionPolicy.REMOVE,
                1024,
                64
        );
    }

    public GraphqlFormatRequest.CommentPolicy commentPolicyOrDefault() {
        return commentPolicy != null ? commentPolicy : GraphqlFormatRequest.CommentPolicy.REMOVE_ALL;
    }

    public GraphqlFormatRequest.DescriptionPolicy descriptionPolicyOrDefault() {
        return descriptionPolicy != null ? descriptionPolicy : GraphqlFormatRequest.DescriptionPolicy.REMOVE;
    }

    public int maxInputSizeKbOrDefault() {
        return maxInputSizeKb > 0 ? maxInputSizeKb : 1024;
    }

    public int maxNestingDepthOrDefault() {
        return maxNestingDepth > 0 ? maxNestingDepth : 64;
    }
}
