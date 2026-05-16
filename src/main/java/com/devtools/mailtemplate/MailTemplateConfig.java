package com.devtools.mailtemplate;

import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class MailTemplateConfig {

    private MailTemplateConfig() {}

    public static final String POLICY_VERSION = "1.0.0";

    public static final int MAX_TEMPLATE_BYTES = 65536;

    public static final int MAX_VARIABLES = 512;

    public static final int MAX_INCLUDE_DEPTH = 5;

    public static final int MAX_CONDITIONAL_DEPTH = 10;

    public static final int MAX_PLURAL_BRANCHES = 10;

    public static final int MAX_OUTPUT_BYTES = 262144;

    public static final int MAX_RENDER_STEPS = 10000;

    public static final int PREVIEW_TIMEOUT_MILLIS = 5000;

    public static final Set<String> URL_ALLOWLIST = Collections.unmodifiableSet(
            Set.of(
                    "https://cdn.example.com/",
                    "https://static.example.com/",
                    "https://images.example.com/",
                    "https://mail-resources.example.com/"
            )
    );

    public static final Set<String> ATTACHMENT_PLACEHOLDERS = Collections.unmodifiableSet(
            Set.of(
                    "invoice.pdf",
                    "receipt.pdf",
                    "statement.pdf"
            )
    );

    public static final String PREVIEW_WATERMARK = "[PREVIEW]";

    public static final String MASK_SUFFIX = " (masked)";

    public static final int HASH_PREFIX_LENGTH = 8;

    public static List<String> getUrlAllowlistAsList() {
        return List.copyOf(URL_ALLOWLIST);
    }

    public static List<String> getAttachmentAllowlistAsList() {
        return List.copyOf(ATTACHMENT_PLACEHOLDERS);
    }
}
