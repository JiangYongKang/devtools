package com.devtools.dnsrr;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dnsparse")
public class DnsParseController {

    private final DnsParseService dnsParseService;

    @Autowired
    public DnsParseController(DnsParseService dnsParseService) {
        this.dnsParseService = dnsParseService;
    }

    @PostMapping("/parse")
    public DnsApiResponse<DnsRecord> parseSingle(@RequestBody SingleParseRequest request) {
        try {
            DnsRecord record = dnsParseService.parseSingleRecord(
                    request.getZoneLine(),
                    request.getOrigin(),
                    request.getDefaultTtl(),
                    0
            );
            return DnsApiResponse.ok(record);
        } catch (DnsParseException e) {
            return DnsApiResponse.error(e.getErrorCode(), e.getMessage());
        }
    }

    @PostMapping("/batch/parse")
    public DnsApiResponse<DnsParseService.BatchParseResult> parseBatch(@RequestBody BatchParseRequest request) {
        try {
            DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                    request.getZoneLines(),
                    request.getOrigin(),
                    request.getDefaultTtl(),
                    request.isFailFast()
            );
            return DnsApiResponse.ok(result);
        } catch (DnsParseException e) {
            return DnsApiResponse.error(e.getErrorCode(), e.getMessage());
        }
    }

    @GetMapping("/config")
    public DnsApiResponse<ConfigInfo> getConfig() {
        ConfigInfo config = new ConfigInfo(
                DnsParseService.MAX_RECORDS_PER_REQUEST,
                DnsParseService.MAX_RDATA_LENGTH,
                DnsParseService.MAX_TXT_CHARACTER_STRING,
                DnsParseService.DEFAULT_TTL,
                DnsParseService.DEFAULT_ORIGIN
        );
        return DnsApiResponse.ok(config);
    }

    public static class SingleParseRequest {
        private String zoneLine;
        private String origin;
        private Integer defaultTtl;

        public String getZoneLine() { return zoneLine; }
        public void setZoneLine(String zoneLine) { this.zoneLine = zoneLine; }
        public String getOrigin() { return origin; }
        public void setOrigin(String origin) { this.origin = origin; }
        public Integer getDefaultTtl() { return defaultTtl; }
        public void setDefaultTtl(Integer defaultTtl) { this.defaultTtl = defaultTtl; }
    }

    public static class BatchParseRequest {
        private List<String> zoneLines;
        private String origin;
        private Integer defaultTtl;
        private boolean failFast = false;

        public List<String> getZoneLines() { return zoneLines; }
        public void setZoneLines(List<String> zoneLines) { this.zoneLines = zoneLines; }
        public String getOrigin() { return origin; }
        public void setOrigin(String origin) { this.origin = origin; }
        public Integer getDefaultTtl() { return defaultTtl; }
        public void setDefaultTtl(Integer defaultTtl) { this.defaultTtl = defaultTtl; }
        public boolean isFailFast() { return failFast; }
        public void setFailFast(boolean failFast) { this.failFast = failFast; }
    }

    public static class ConfigInfo {
        private final int maxRecordsPerRequest;
        private final int maxRdataLength;
        private final int maxTxtCharacterString;
        private final int defaultTtl;
        private final String defaultOrigin;

        public ConfigInfo(int maxRecordsPerRequest, int maxRdataLength,
                          int maxTxtCharacterString, int defaultTtl, String defaultOrigin) {
            this.maxRecordsPerRequest = maxRecordsPerRequest;
            this.maxRdataLength = maxRdataLength;
            this.maxTxtCharacterString = maxTxtCharacterString;
            this.defaultTtl = defaultTtl;
            this.defaultOrigin = defaultOrigin;
        }

        public int getMaxRecordsPerRequest() { return maxRecordsPerRequest; }
        public int getMaxRdataLength() { return maxRdataLength; }
        public int getMaxTxtCharacterString() { return maxTxtCharacterString; }
        public int getDefaultTtl() { return defaultTtl; }
        public String getDefaultOrigin() { return defaultOrigin; }
    }
}
