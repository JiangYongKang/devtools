package com.devtools.validchain;

public interface RuleExecutor {

    boolean supports(RuleDefinition rule);

    boolean execute(RuleDefinition rule, ValidationContext context);
}
