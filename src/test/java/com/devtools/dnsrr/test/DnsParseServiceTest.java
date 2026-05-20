package com.devtools.dnsrr.test;

import com.devtools.dnsrr.DnsParseException;
import com.devtools.dnsrr.DnsParseService;
import com.devtools.dnsrr.DnsRecord;
import com.devtools.dnsrr.DnsRecordType;
import com.devtools.dnsrr.DnsConflict;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DnsParseServiceTest {

    private DnsParseService dnsParseService;

    @BeforeEach
    void setUp() {
        dnsParseService = new DnsParseService();
    }

    @Test
    void testParseARecord() {
        String zoneLine = "www 3600 IN A 192.168.1.1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals("www", record.owner());
        assertEquals("www.example.com.", record.normalizedOwner());
        assertEquals(3600, record.ttl());
        assertFalse(record.ttlFromDefault());
        assertEquals(DnsRecordType.A, record.type());
        assertEquals("192.168.1.1", record.rdata());
        assertTrue(record.summary().contains("IPv4"));
    }

    @Test
    void testParseAAAARecord() {
        String zoneLine = "www 3600 IN AAAA 2001:db8::1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.AAAA, record.type());
        assertEquals("2001:db8::1", record.rdata());
    }

    @Test
    void testParseCnameRecord() {
        String zoneLine = "www 3600 IN CNAME server.example.com.";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.CNAME, record.type());
        assertTrue(record.summary().contains("指向"));
    }

    @Test
    void testParseMxRecord() {
        String zoneLine = "@ 3600 IN MX 10 mail.example.com.";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.MX, record.type());
        assertTrue(record.summary().contains("优先级"));
    }

    @Test
    void testParseNsRecord() {
        String zoneLine = "@ 3600 IN NS ns1.example.com.";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.NS, record.type());
        assertTrue(record.summary().contains("DNS"));
    }

    @Test
    void testParseSrvRecord() {
        String zoneLine = "_http._tcp 3600 IN SRV 10 20 8080 server.example.com.";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.SRV, record.type());
        assertTrue(record.summary().contains("优先级"));
    }

    @Test
    void testParseCaaRecord() {
        String zoneLine = "@ 3600 IN CAA 0 issue \"letsencrypt.org\"";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.CAA, record.type());
    }

    @Test
    void testParseTxtRecordTruncated() {
        StringBuilder longTxt = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longTxt.append("a");
        }
        String zoneLine = "@ 3600 IN TXT \"" + longTxt.toString() + "\"";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(DnsRecordType.TXT, record.type());
        assertTrue(record.txtTruncated());
        assertEquals(255, record.rdata().length());
    }

    @Test
    void testDefaultTtl() {
        String zoneLine = "www IN A 192.168.1.1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals(3600, record.ttl());
        assertTrue(record.ttlFromDefault());
    }

    @Test
    void testCustomDefaultTtl() {
        String zoneLine = "www IN A 192.168.1.1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", 1800, 0);
        assertEquals(1800, record.ttl());
        assertTrue(record.ttlFromDefault());
    }

    @Test
    void testAtOrigin() {
        String zoneLine = "@ 3600 IN A 192.168.1.1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals("example.com.", record.normalizedOwner());
    }

    @Test
    void testFqdnOwner() {
        String zoneLine = "www.example.com. 3600 IN A 192.168.1.1";
        DnsRecord record = dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0);
        assertEquals("www.example.com.", record.normalizedOwner());
    }

    @Test
    void testUnsupportedType() {
        String zoneLine = "www 3600 IN SOA ns1.example.com. admin.example.com. 1 3600 1800 604800 86400";
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0));
        assertEquals("UNSUPPORTED_TYPE", exception.getErrorCode());
    }

    @Test
    void testInvalidTtl() {
        String zoneLine = "www -1 IN A 192.168.1.1";
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0));
        assertTrue(exception.getErrorCode().contains("TYPE") || exception.getErrorCode().contains("TOKENS"));
    }

    @Test
    void testUnsupportedClass() {
        String zoneLine = "www 3600 CH A 192.168.1.1";
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseSingleRecord(zoneLine, "example.com.", null, 0));
        assertEquals("UNSUPPORTED_CLASS", exception.getErrorCode());
    }

    @Test
    void testEmptyRecord() {
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseSingleRecord("", "example.com.", null, 0));
        assertEquals("EMPTY_RECORD", exception.getErrorCode());
    }

    @Test
    void testCommentLine() {
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseSingleRecord("; This is a comment", "example.com.", null, 0));
        assertEquals("COMMENT_LINE", exception.getErrorCode());
    }

    @Test
    void testConflictCnameWithOtherType() {
        List<String> lines = Arrays.asList(
                "www 3600 IN CNAME server.example.com.",
                "www 3600 IN A 192.168.1.1"
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, false);
        assertTrue(result.hasConflicts());
        assertEquals(1, result.conflicts().size());
        DnsConflict conflict = result.conflicts().get(0);
        assertEquals("CNAME_WITH_OTHER_TYPE", conflict.conflictType());
    }

    @Test
    void testConflictDuplicateOwnerType() {
        List<String> lines = Arrays.asList(
                "www 3600 IN A 192.168.1.1",
                "www 3600 IN A 192.168.1.2"
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, false);
        assertTrue(result.hasConflicts());
        assertEquals(1, result.conflicts().size());
        DnsConflict conflict = result.conflicts().get(0);
        assertEquals("DUPLICATE_OWNER_TYPE", conflict.conflictType());
    }

    @Test
    void testConflictDuplicateCname() {
        List<String> lines = Arrays.asList(
                "www 3600 IN CNAME server1.example.com.",
                "www 3600 IN CNAME server2.example.com."
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, false);
        assertTrue(result.hasConflicts());
        assertEquals(2, result.conflicts().size());
    }

    @Test
    void testNoConflictDifferentTypes() {
        List<String> lines = Arrays.asList(
                "www 3600 IN A 192.168.1.1",
                "www 3600 IN AAAA 2001:db8::1"
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, false);
        assertFalse(result.hasConflicts());
        assertEquals(0, result.conflicts().size());
    }

    @Test
    void testBatchParsePartialFailure() {
        List<String> lines = Arrays.asList(
                "www 3600 IN A 192.168.1.1",
                "invalid line",
                "mail 3600 IN A 192.168.1.2"
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, false);
        assertEquals(2, result.successCount());
        assertEquals(1, result.errorCount());
        assertEquals(3, result.totalCount());
    }

    @Test
    void testBatchParseFailFast() {
        List<String> lines = Arrays.asList(
                "www 3600 IN A 192.168.1.1",
                "invalid line",
                "mail 3600 IN A 192.168.1.2"
        );
        DnsParseService.BatchParseResult result = dnsParseService.parseBatchRecords(
                lines, "example.com.", null, true);
        assertEquals(1, result.successCount());
        assertEquals(1, result.errorCount());
    }

    @Test
    void testBatchTooLarge() {
        List<String> lines = Collections.nCopies(101, "www 3600 IN A 192.168.1.1");
        DnsParseException exception = assertThrows(DnsParseException.class,
                () -> dnsParseService.parseBatchRecords(lines, "example.com.", null, false));
        assertEquals("BATCH_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testOwnerNormalization() {
        String result = dnsParseService.normalizeOwner("sub.www", "example.com.", 0);
        assertEquals("sub.www.example.com.", result);
    }

    @Test
    void testOwnerNormalizationAt() {
        String result = dnsParseService.normalizeOwner("@", "example.com.", 0);
        assertEquals("example.com.", result);
    }

    @Test
    void testOwnerNormalizationFqdn() {
        String result = dnsParseService.normalizeOwner("www.test.com.", "example.com.", 0);
        assertEquals("www.test.com.", result);
    }
}
