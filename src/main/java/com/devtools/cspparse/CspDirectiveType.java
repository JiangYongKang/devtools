package com.devtools.cspparse;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public enum CspDirectiveType {
    DEFAULT_SRC("default-src"),
    SCRIPT_SRC("script-src"),
    SCRIPT_SRC_ATTR("script-src-attr"),
    SCRIPT_SRC_ELEM("script-src-elem"),
    STYLE_SRC("style-src"),
    STYLE_SRC_ATTR("style-src-attr"),
    STYLE_SRC_ELEM("style-src-elem"),
    IMG_SRC("img-src"),
    FONT_SRC("font-src"),
    CONNECT_SRC("connect-src"),
    MEDIA_SRC("media-src"),
    OBJECT_SRC("object-src"),
    FRAME_SRC("frame-src"),
    FRAME_ANCESTORS("frame-ancestors"),
    CHILD_SRC("child-src"),
    WORKER_SRC("worker-src"),
    MANIFEST_SRC("manifest-src"),
    PREFLIGHT_SRC("prefetch-src"),
    NAVIGATE_TO("navigate-to"),
    FORM_ACTION("form-action"),
    BASE_URI("base-uri"),
    SANDBOX("sandbox"),
    REPORT_URI("report-uri"),
    REPORT_TO("report-to"),
    UPGRADE_INSECURE_REQUESTS("upgrade-insecure-requests"),
    BLOCK_ALL_MIXED_CONTENT("block-all-mixed-content"),
    REQUIRE_TRUSTED_TYPES_FOR("require-trusted-types-for"),
    TRUSTED_TYPES("trusted-types"),
    UNKNOWN("unknown");

    private final String directiveName;

    CspDirectiveType(String directiveName) {
        this.directiveName = directiveName;
    }

    public String getDirectiveName() {
        return directiveName;
    }

    public static CspDirectiveType fromString(String name) {
        if (name == null) {
            return UNKNOWN;
        }
        return Arrays.stream(values())
                .filter(type -> type.directiveName.equalsIgnoreCase(name))
                .findFirst()
                .orElse(UNKNOWN);
    }

    public static Set<CspDirectiveType> getFetchDirectives() {
        return new HashSet<>(Arrays.asList(
                DEFAULT_SRC, SCRIPT_SRC, STYLE_SRC, IMG_SRC, FONT_SRC,
                CONNECT_SRC, MEDIA_SRC, OBJECT_SRC, FRAME_SRC, CHILD_SRC,
                WORKER_SRC, MANIFEST_SRC, PREFLIGHT_SRC
        ));
    }

    public static Set<CspDirectiveType> getDocumentDirectives() {
        return new HashSet<>(Arrays.asList(
                BASE_URI, SANDBOX
        ));
    }

    public static Set<CspDirectiveType> getNavigationDirectives() {
        return new HashSet<>(Arrays.asList(
                FORM_ACTION, FRAME_ANCESTORS, NAVIGATE_TO
        ));
    }

    public static Set<CspDirectiveType> getReportingDirectives() {
        return new HashSet<>(Arrays.asList(
                REPORT_URI, REPORT_TO
        ));
    }
}
