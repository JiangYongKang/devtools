package com.devtools.idn;

public record IdnConvertResult(
        String inputDomain,
        String outputDomain,
        String direction,
        boolean lowerCaseOutput,
        int labelCount,
        int totalLength,
        String[] labels,
        boolean[] punycodeLabels,
        boolean mixedScriptDetected
) {
}
