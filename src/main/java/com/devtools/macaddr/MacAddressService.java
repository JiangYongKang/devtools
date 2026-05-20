package com.devtools.macaddr;

import java.util.ArrayList;
import java.util.List;

public class MacAddressService {
    public static final int MAX_BATCH_SIZE = 100;
    public static final String UNKNOWN_VENDOR = "Unknown Vendor";

    private final MacAddressNormalizer normalizer = new MacAddressNormalizer();
    private final OuiTable ouiTable = new OuiTable();

    public MacAddressResult process(String macAddress, Long expectedTableVersion) {
        MacAddressResult normalized = normalizer.normalize(macAddress);
        if (!normalized.isSuccess()) {
            return normalized;
        }
        if (expectedTableVersion != null && ouiTable.getVersion() != expectedTableVersion) {
            normalized = normalized.withTableVersionMismatch();
        }
        OuiEntry entry = ouiTable.lookup(normalized.getOuiPrefix());
        if (entry != null) {
            return normalized.withVendor(entry.getOrganization(), true);
        }
        return normalized.withVendor(UNKNOWN_VENDOR, false);
    }

    public BatchResult processBatch(List<String> macAddresses, Long expectedTableVersion) {
        if (macAddresses.size() > MAX_BATCH_SIZE) {
            return BatchResult.failure(MacAddressErrorCode.BATCH_SIZE_EXCEEDED, "Batch size exceeds maximum of " + MAX_BATCH_SIZE);
        }
        List<MacAddressResult> results = new ArrayList<>();
        boolean allSuccess = true;
        for (int i = 0; i < macAddresses.size(); i++) {
            MacAddressResult result = process(macAddresses.get(i), expectedTableVersion);
            if (!result.isSuccess()) {
                allSuccess = false;
            }
            results.add(result);
        }
        return BatchResult.success(results, allSuccess, ouiTable.getVersion());
    }

    public OuiTable getOuiTable() {
        return ouiTable;
    }

    public MacAddressNormalizer getNormalizer() {
        return normalizer;
    }
}
