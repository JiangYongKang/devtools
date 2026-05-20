package com.devtools.macaddr;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/macaddr")
public class MacAddressController {

    private final MacAddressService service = new MacAddressService();

    @PostMapping("/normalize")
    public MacAddressApiResponse<MacAddressResult> normalize(@RequestBody Map<String, String> request) {
        String mac = request.get("macAddress");
        Long expectedVersion = request.containsKey("tableVersion") ? Long.parseLong(request.get("tableVersion")) : null;
        MacAddressResult result = service.process(mac, expectedVersion);
        if (result.isSuccess()) {
            return MacAddressApiResponse.ok(result);
        }
        return MacAddressApiResponse.error(result.getErrorCode().name(), result.getErrorMessage());
    }

    @PostMapping("/batch")
    public MacAddressApiResponse<BatchResult> batchNormalize(@RequestBody Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        List<String> macs = (List<String>) request.get("macAddresses");
        Long expectedVersion = request.containsKey("tableVersion") ? Long.parseLong(request.get("tableVersion").toString()) : null;
        BatchResult result = service.processBatch(macs, expectedVersion);
        if (result.isSuccess()) {
            return MacAddressApiResponse.ok(result);
        }
        return MacAddressApiResponse.error(result.getErrorCode().name(), result.getErrorMessage());
    }

    @GetMapping("/config")
    public MacAddressApiResponse<ConfigInfo> getConfig() {
        return MacAddressApiResponse.ok(new ConfigInfo(
            MacAddressNormalizer.MAC_BYTES,
            MacAddressNormalizer.MAX_INPUT_LENGTH,
            OuiTable.MAX_ENTRIES,
            MacAddressService.MAX_BATCH_SIZE,
            service.getOuiTable().getVersion(),
            service.getOuiTable().size(),
            service.getOuiTable().getLastUpdated()
        ));
    }

    public static class ConfigInfo {
        private final int macBytes;
        private final int maxInputLength;
        private final int maxOuiEntries;
        private final int maxBatchSize;
        private final long currentTableVersion;
        private final int currentOuiCount;
        private final long tableLastUpdated;

        public ConfigInfo(int macBytes, int maxInputLength, int maxOuiEntries, int maxBatchSize, long currentTableVersion, int currentOuiCount, long tableLastUpdated) {
            this.macBytes = macBytes;
            this.maxInputLength = maxInputLength;
            this.maxOuiEntries = maxOuiEntries;
            this.maxBatchSize = maxBatchSize;
            this.currentTableVersion = currentTableVersion;
            this.currentOuiCount = currentOuiCount;
            this.tableLastUpdated = tableLastUpdated;
        }

        public int getMacBytes() { return macBytes; }
        public int getMaxInputLength() { return maxInputLength; }
        public int getMaxOuiEntries() { return maxOuiEntries; }
        public int getMaxBatchSize() { return maxBatchSize; }
        public long getCurrentTableVersion() { return currentTableVersion; }
        public int getCurrentOuiCount() { return currentOuiCount; }
        public long getTableLastUpdated() { return tableLastUpdated; }
    }
}
