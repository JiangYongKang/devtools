package com.devtools.ipv6addr.test;

import com.devtools.ipv6addr.Ipv6BatchParseRequest;
import com.devtools.ipv6addr.Ipv6BatchParseResult;
import com.devtools.ipv6addr.Ipv6ParseRequest;
import com.devtools.ipv6addr.Ipv6ParseService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class Ipv6BatchParseTest {

    private final Ipv6ParseService service = new Ipv6ParseService();

    @Test
    public void testBatchParseAllSuccess() {
        List<Ipv6ParseRequest> items = List.of(
                new Ipv6ParseRequest("2001:db8::1", false),
                new Ipv6ParseRequest("fe80::1", false),
                new Ipv6ParseRequest("::ffff:192.168.1.1", false)
        );

        Ipv6BatchParseRequest request = new Ipv6BatchParseRequest(items, false, false, true, true, true);
        Ipv6BatchParseResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
    }

    @Test
    public void testBatchParsePartialFailure() {
        List<Ipv6ParseRequest> items = List.of(
                new Ipv6ParseRequest("2001:db8::1", false),
                new Ipv6ParseRequest("invalid-address", false),
                new Ipv6ParseRequest("fe80::1", false)
        );

        Ipv6BatchParseRequest request = new Ipv6BatchParseRequest(items, false, false, true, true, true);
        Ipv6BatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(1, result.items().get(1).index());
        assertFalse(result.items().get(1).success());
        assertNotNull(result.items().get(1).errorCode());
    }

    @Test
    public void testBatchParseFailFast() {
        List<Ipv6ParseRequest> items = List.of(
                new Ipv6ParseRequest("2001:db8::1", false),
                new Ipv6ParseRequest("invalid-address", false),
                new Ipv6ParseRequest("fe80::1", false)
        );

        Ipv6BatchParseRequest request = new Ipv6BatchParseRequest(items, true, false, true, true, true);
        Ipv6BatchParseResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(2, result.failureCount());
        assertEquals("SKIPPED", result.items().get(2).errorCode());
    }

    @Test
    public void testBatchParseTooLarge() {
        List<Ipv6ParseRequest> items = new java.util.ArrayList<>();
        for (int i = 0; i < 101; i++) {
            items.add(new Ipv6ParseRequest("2001:db8::" + i, false));
        }

        Ipv6BatchParseRequest request = new Ipv6BatchParseRequest(items, false, false, true, true, true);
        assertThrows(com.devtools.ipv6addr.Ipv6ParseException.class, () -> service.batchParse(request));
    }

    @Test
    public void testBatchParseEmpty() {
        Ipv6BatchParseRequest request = new Ipv6BatchParseRequest(List.of(), false, false, true, true, true);
        Ipv6BatchParseResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(0, result.totalCount());
    }
}
