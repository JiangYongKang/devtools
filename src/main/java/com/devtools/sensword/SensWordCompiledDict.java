package com.devtools.sensword;

import java.util.List;

public record SensWordCompiledDict(
        String version,
        SensWordCasePolicy casePolicy,
        SensWordMatchMode matchMode,
        SensWordOverlapStrategy overlapStrategy,
        List<String> words,
        SensWordAcAutomaton automaton
) {
}
