package com.devtools.sensword;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SensWordConfig {

    private static final String DEFAULT_VERSION = "v1";

    @Bean
    public SensWordDictLoader sensWordDictLoader() {
        return SensWordInMemoryDictLoader.builder()
                .words(DEFAULT_VERSION, Arrays.asList(
                        "敏感词一",
                        "敏感词二",
                        "advertisement"
                ))
                .casePolicy(SensWordCasePolicy.INSENSITIVE_LOWER)
                .matchMode(SensWordMatchMode.SUBSTRING)
                .overlapStrategy(SensWordOverlapStrategy.MERGE_LONGEST)
                .build();
    }

    @Bean
    public SensWordService sensWordService(SensWordDictLoader dictLoader) {
        return new SensWordService(dictLoader);
    }
}
