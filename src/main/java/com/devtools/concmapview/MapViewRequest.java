package com.devtools.concmapview;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public class MapViewRequest {
    @JsonProperty("strategy")
    private String strategy;

    @JsonProperty("sourceMap")
    private Map<String, String> sourceMap;

    @JsonProperty("maskedFields")
    private List<String> maskedFields;

    @JsonProperty("maskType")
    private String maskType;

    @JsonProperty("maxEntries")
    private Integer maxEntries;

    @JsonProperty("maxValueBytes")
    private Integer maxValueBytes;

    public MapViewRequest() {
    }

    public String getStrategy() {
        return strategy;
    }

    public void setStrategy(String strategy) {
        this.strategy = strategy;
    }

    public Map<String, String> getSourceMap() {
        return sourceMap;
    }

    public void setSourceMap(Map<String, String> sourceMap) {
        this.sourceMap = sourceMap;
    }

    public List<String> getMaskedFields() {
        return maskedFields;
    }

    public void setMaskedFields(List<String> maskedFields) {
        this.maskedFields = maskedFields;
    }

    public String getMaskType() {
        return maskType;
    }

    public void setMaskType(String maskType) {
        this.maskType = maskType;
    }

    public Integer getMaxEntries() {
        return maxEntries;
    }

    public void setMaxEntries(Integer maxEntries) {
        this.maxEntries = maxEntries;
    }

    public Integer getMaxValueBytes() {
        return maxValueBytes;
    }

    public void setMaxValueBytes(Integer maxValueBytes) {
        this.maxValueBytes = maxValueBytes;
    }
}
