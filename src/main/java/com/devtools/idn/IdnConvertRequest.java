package com.devtools.idn;

public record IdnConvertRequest(
        String domain,
        String direction,
        Boolean lowerCaseOutput,
        Boolean allowMixedScript,
        Integer maxLabelLength,
        Integer maxTotalLength,
        Integer maxLabelCount
) {

    public static final String DIRECTION_TO_PUNYCODE = "TO_PUNYCODE";
    public static final String DIRECTION_TO_UNICODE = "TO_UNICODE";

    public static IdnConvertRequest toPunycode(String domain) {
        return new IdnConvertRequest(domain, DIRECTION_TO_PUNYCODE, null, null, null, null, null);
    }

    public static IdnConvertRequest toUnicode(String domain) {
        return new IdnConvertRequest(domain, DIRECTION_TO_UNICODE, null, null, null, null, null);
    }

    public String effectiveDirection() {
        return direction != null ? direction : DIRECTION_TO_PUNYCODE;
    }

    public boolean effectiveLowerCaseOutput() {
        return lowerCaseOutput != null ? lowerCaseOutput : true;
    }

    public boolean effectiveAllowMixedScript() {
        return allowMixedScript != null ? allowMixedScript : false;
    }

    public int effectiveMaxLabelLength() {
        return maxLabelLength != null ? maxLabelLength : IdnService.getDefaultMaxLabelLength();
    }

    public int effectiveMaxTotalLength() {
        return maxTotalLength != null ? maxTotalLength : IdnService.getDefaultMaxTotalLength();
    }

    public int effectiveMaxLabelCount() {
        return maxLabelCount != null ? maxLabelCount : IdnService.getDefaultMaxLabelCount();
    }
}
