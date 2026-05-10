package com.devtools.service.json;

public record JsonSearchRequest(
        String jsonString,
        String query,
        SearchTarget target,
        MatchMode matchMode,
        boolean caseSensitive
) {

    public enum SearchTarget {
        KEY, VALUE
    }

    public enum MatchMode {
        SUBSTRING, EXACT
    }

    public static JsonSearchRequest searchByKey(String jsonString, String query) {
        return new JsonSearchRequest(jsonString, query, SearchTarget.KEY, MatchMode.SUBSTRING, true);
    }

    public static JsonSearchRequest searchByValue(String jsonString, String query) {
        return new JsonSearchRequest(jsonString, query, SearchTarget.VALUE, MatchMode.SUBSTRING, true);
    }
}
