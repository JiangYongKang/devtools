package com.devtools.macaddr;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.ArrayList;

public class OuiTable {
    public static final int MAX_ENTRIES = 50000;
    public static final long DEFAULT_VERSION = 1L;
    public static final long MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000L;

    private final Map<String, OuiEntry> entries = new ConcurrentHashMap<>();
    private volatile long version;
    private volatile long lastUpdated;

    public OuiTable() {
        this.version = DEFAULT_VERSION;
        this.lastUpdated = System.currentTimeMillis();
        initializeTestData();
    }

    private void initializeTestData() {
        entries.put("00-1A-2B", new OuiEntry("00-1A-2B", "Cisco Systems, Inc", "San Jose, CA"));
        entries.put("00-0C-29", new OuiEntry("00-0C-29", "VMware, Inc", "Palo Alto, CA"));
        entries.put("08-00-27", new OuiEntry("08-00-27", "Oracle Corporation (VirtualBox)", "Redwood Shores, CA"));
        entries.put("00-50-56", new OuiEntry("00-50-56", "VMware, Inc", "Palo Alto, CA"));
        entries.put("F4-CE-46", new OuiEntry("F4-CE-46", "Intel Corporate", "Santa Clara, CA"));
    }

    public OuiEntry lookup(String ouiPrefix) {
        return entries.get(ouiPrefix.toUpperCase());
    }

    public boolean addEntry(OuiEntry entry) {
        if (entries.size() >= MAX_ENTRIES) {
            return false;
        }
        entries.put(entry.getOuiPrefix().toUpperCase(), entry);
        return true;
    }

    public List<OuiEntry> addEntries(List<OuiEntry> newEntries, long expectedVersion) {
        List<OuiEntry> conflicts = new ArrayList<>();
        if (this.version != expectedVersion) {
            return newEntries;
        }
        for (OuiEntry entry : newEntries) {
            if (entries.containsKey(entry.getOuiPrefix().toUpperCase())) {
                conflicts.add(entry);
            } else {
                if (entries.size() < MAX_ENTRIES) {
                    entries.put(entry.getOuiPrefix().toUpperCase(), entry);
                } else {
                    conflicts.add(entry);
                }
            }
        }
        if (conflicts.isEmpty()) {
            this.version++;
            this.lastUpdated = System.currentTimeMillis();
        }
        return conflicts;
    }

    public long getVersion() {
        return version;
    }

    public long getLastUpdated() {
        return lastUpdated;
    }

    public boolean isExpired() {
        return System.currentTimeMillis() - lastUpdated > MAX_AGE_MS;
    }

    public int size() {
        return entries.size();
    }
}
