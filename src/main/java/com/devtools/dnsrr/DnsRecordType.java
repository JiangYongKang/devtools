package com.devtools.dnsrr;

public enum DnsRecordType {
    A("A", "IPv4 地址记录", "将域名映射到 IPv4 地址"),
    AAAA("AAAA", "IPv6 地址记录", "将域名映射到 IPv6 地址"),
    CNAME("CNAME", "规范名称记录", "将域名别名映射到规范域名"),
    MX("MX", "邮件交换记录", "指定邮件服务器及优先级"),
    TXT("TXT", "文本记录", "存储任意文本，常用于 SPF/DKIM"),
    NS("NS", "域名服务器记录", "指定权威 DNS 服务器"),
    SRV("SRV", "服务定位记录", "指定服务的主机和端口"),
    CAA("CAA", "证书颁发机构授权", "限制可颁发证书的 CA");

    private final String code;
    private final String name;
    private final String description;

    DnsRecordType(String code, String name, String description) {
        this.code = code;
        this.name = name;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public static DnsRecordType fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (DnsRecordType type : values()) {
            if (type.code.equalsIgnoreCase(code)) {
                return type;
            }
        }
        return null;
    }

    public static boolean isSupported(String code) {
        return fromCode(code) != null;
    }
}
