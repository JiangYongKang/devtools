package com.devtools.macaddr;

public class OuiEntry {
    private final String ouiPrefix;
    private final String organization;
    private final String address;

    public OuiEntry(String ouiPrefix, String organization, String address) {
        this.ouiPrefix = ouiPrefix;
        this.organization = organization;
        this.address = address;
    }

    public String getOuiPrefix() {
        return ouiPrefix;
    }

    public String getOrganization() {
        return organization;
    }

    public String getAddress() {
        return address;
    }
}
