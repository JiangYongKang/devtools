package com.devtools.pagecursor.test;

import com.devtools.pagecursor.CursorCodec;
import com.devtools.pagecursor.DecodedCursor;
import com.devtools.pagecursor.PageCursorException;
import com.devtools.pagecursor.PageCursorService;
import com.devtools.pagecursor.PageRequest;
import com.devtools.pagecursor.SortKeyValue;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PageCursorCoreServiceTest {

    private static final byte[] TEST_SALT = "test-salt-12345".getBytes();

    @Test
    void testOffsetPaginationRequestValidation() {
        PageRequest request = new PageRequest(0, 10, null, true);
        assertTrue(request.isOffsetMode());
        assertFalse(request.isCursorMode());
        assertEquals(10, request.normalizedSize());
        assertEquals(0, request.page());
    }

    @Test
    void testCursorPaginationRequestValidation() {
        PageRequest request = new PageRequest(null, 20, "valid-cursor-placeholder", false);
        assertTrue(request.isCursorMode());
        assertFalse(request.isOffsetMode());
        assertEquals(20, request.normalizedSize());
    }

    @Test
    void testDefaultPageSize() {
        PageRequest request = new PageRequest(0, null, null, null);
        assertEquals(CursorCodec.DEFAULT_PAGE_SIZE, request.normalizedSize());
    }

    @Test
    void testPageSizeZeroInvalid() {
        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> new PageRequest(0, 0, null, null)
        );
        assertEquals("INVALID_PAGE_SIZE", ex.getErrorCode());
    }

    @Test
    void testPageSizeExceeded() {
        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> new PageRequest(0, CursorCodec.MAX_PAGE_SIZE + 1, null, null)
        );
        assertEquals("PAGE_SIZE_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testNegativePage() {
        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> new PageRequest(-1, 10, null, null)
        );
        assertEquals("INVALID_OFFSET", ex.getErrorCode());
    }

    @Test
    void testCursorAndPageMutuallyExclusive() {
        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> new PageRequest(0, 10, "some-cursor", null)
        );
        assertEquals("MUTUALLY_EXCLUSIVE", ex.getErrorCode());
    }

    @Test
    void testCursorTooLarge() {
        String hugeCursor = "x".repeat(CursorCodec.MAX_CURSOR_BYTES + 1);
        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> new PageRequest(null, 10, hugeCursor, null)
        );
        assertEquals("CURSOR_TOO_LARGE", ex.getErrorCode());
    }

    @Test
    void testCursorCodecRoundTrip() {
        Clock fixedClock = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        CursorCodec codec = new CursorCodec(fixedClock, TEST_SALT, Duration.ofHours(1));

        List<SortKeyValue> keys = List.of(
                new SortKeyValue("score", 9500L),
                new SortKeyValue("id", 102L)
        );

        String cursor = codec.encode(keys);
        assertNotNull(cursor);
        assertFalse(cursor.isBlank());

        Optional<DecodedCursor> decoded = codec.decode(cursor);
        assertTrue(decoded.isPresent());

        DecodedCursor dc = decoded.get();
        assertEquals(2, dc.sortKeyValues().size());
        assertEquals("score", dc.sortKeyValues().get(0).name());
        assertEquals(9500L, dc.sortKeyValues().get(0).value());
        assertEquals("id", dc.sortKeyValues().get(1).name());
        assertEquals(102L, dc.sortKeyValues().get(1).value());
        assertEquals(fixedClock.millis(), dc.issuedAtMillis());
    }

    @Test
    void testCursorWithStringValueRoundTrip() {
        Clock fixedClock = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        CursorCodec codec = new CursorCodec(fixedClock, TEST_SALT, Duration.ofHours(1));

        List<SortKeyValue> keys = List.of(
                new SortKeyValue("name", "alpha"),
                new SortKeyValue("id", 100L)
        );

        String cursor = codec.encode(keys);
        Optional<DecodedCursor> decoded = codec.decode(cursor);
        assertTrue(decoded.isPresent());
        assertEquals("alpha", decoded.get().sortKeyValues().get(0).value());
        assertEquals(100L, decoded.get().sortKeyValues().get(1).value());
    }

    @Test
    void testInvalidBase64Cursor() {
        Clock fixedClock = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        CursorCodec codec = new CursorCodec(fixedClock, TEST_SALT, Duration.ofHours(1));

        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> codec.decode("not-valid-base64!@#")
        );
        assertEquals("INVALID_CURSOR", ex.getErrorCode());
    }

    @Test
    void testTamperedCursor() {
        Clock clock1 = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        CursorCodec codec1 = new CursorCodec(clock1, TEST_SALT, Duration.ofHours(1));

        Clock clock2 = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneId.of("UTC"));
        CursorCodec codec2 = new CursorCodec(clock2, "different-salt".getBytes(), Duration.ofHours(1));

        List<SortKeyValue> keys = List.of(new SortKeyValue("id", 100L));
        String cursor = codec1.encode(keys);

        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> codec2.decode(cursor)
        );
        assertEquals("CURSOR_TAMPERED", ex.getErrorCode());
    }

    @Test
    void testExpiredCursor() {
        Instant issueTime = Instant.parse("2024-01-15T10:00:00Z");
        Clock issueClock = Clock.fixed(issueTime, ZoneId.of("UTC"));
        CursorCodec issuingCodec = new CursorCodec(issueClock, TEST_SALT, Duration.ofHours(1));

        List<SortKeyValue> keys = List.of(new SortKeyValue("id", 100L));
        String cursor = issuingCodec.encode(keys);

        Instant futureTime = issueTime.plus(Duration.ofHours(2));
        Clock futureClock = Clock.fixed(futureTime, ZoneId.of("UTC"));
        CursorCodec verifyingCodec = new CursorCodec(futureClock, TEST_SALT, Duration.ofHours(1));

        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> verifyingCodec.decode(cursor)
        );
        assertEquals("CURSOR_EXPIRED", ex.getErrorCode());
    }

    @Test
    void testEmptyCursorReturnsEmpty() {
        Clock clock = Clock.fixed(Instant.now(), ZoneId.of("UTC"));
        CursorCodec codec = new CursorCodec(clock, TEST_SALT, Duration.ofHours(1));

        Optional<DecodedCursor> empty1 = codec.decode(null);
        Optional<DecodedCursor> empty2 = codec.decode("");
        Optional<DecodedCursor> empty3 = codec.decode("   ");

        assertTrue(empty1.isEmpty());
        assertTrue(empty2.isEmpty());
        assertTrue(empty3.isEmpty());
    }

    @Test
    void testUnsupportedValueType() {
        Clock clock = Clock.fixed(Instant.now(), ZoneId.of("UTC"));
        CursorCodec codec = new CursorCodec(clock, TEST_SALT, Duration.ofHours(1));

        PageCursorException ex = assertThrows(
                PageCursorException.class,
                () -> codec.encode(List.of(new SortKeyValue("key", 3.14)))
        );
        assertEquals("INVALID_CURSOR_VALUE", ex.getErrorCode());
    }

    @Test
    void testExtractSortKeyFromItem() {
        record TestItem(long id, String name, long score) {}
        TestItem item = new TestItem(101L, "alpha", 9500L);

        List<String> sortKeyNames = List.of("score", "id");

        List<SortKeyValue> keys = PageCursorService.extractSortKeyFromItem(
                item,
                sortKeyNames,
                new java.util.function.Function<>() {
                    private int idx = 0;
                    @Override
                    public Object apply(Object o) {
                        TestItem ti = (TestItem) o;
                        String name = sortKeyNames.get(idx++);
                        return switch (name) {
                            case "id" -> ti.id();
                            case "name" -> ti.name();
                            case "score" -> ti.score();
                            default -> null;
                        };
                    }
                }
        );

        assertEquals(2, keys.size());
        assertEquals("score", keys.get(0).name());
        assertEquals(9500L, keys.get(0).value());
        assertEquals("id", keys.get(1).name());
        assertEquals(101L, keys.get(1).value());
    }
}
