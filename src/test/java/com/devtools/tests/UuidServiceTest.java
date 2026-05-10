package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.uuidtool.UuidBatchRequest;
import com.devtools.uuidtool.UuidBatchResult;
import com.devtools.uuidtool.UuidException;
import com.devtools.uuidtool.UuidParseOptions;
import com.devtools.uuidtool.UuidSegmentedView;
import com.devtools.uuidtool.UuidService;
import com.devtools.uuidtool.UuidVersion;

class UuidServiceTest {

    private UuidService service;

    @BeforeEach
    void setUp() {
        service = new UuidService();
    }

    @Test
    void testGenerateVersion4() {
        UUID uuid = service.generateVersion4();
        assertNotNull(uuid);
        assertEquals(4, uuid.version());
        assertEquals(2, uuid.variant());
    }

    @Test
    void testGenerateVersion4String() {
        String uuidStr = service.generateVersion4String();
        assertNotNull(uuidStr);
        assertEquals(36, uuidStr.length());
        UUID uuid = UUID.fromString(uuidStr);
        assertEquals(4, uuid.version());
    }

    @Test
    void testGenerateNil() {
        UUID nil = service.generateNil();
        assertNotNull(nil);
        assertEquals("00000000-0000-0000-0000-000000000000", nil.toString());
        assertEquals(0, nil.getMostSignificantBits());
        assertEquals(0, nil.getLeastSignificantBits());
    }

    @Test
    void testGenerateNilString() {
        String nilStr = service.generateNilString();
        assertEquals("00000000-0000-0000-0000-000000000000", nilStr);
    }

    @Test
    void testBatchGenerateVersion4() {
        int count = 5;
        List<UUID> uuids = service.batchGenerateVersion4(count);
        assertNotNull(uuids);
        assertEquals(count, uuids.size());
        for (UUID uuid : uuids) {
            assertNotNull(uuid);
            assertEquals(4, uuid.version());
        }
    }

    @Test
    void testBatchGenerateVersion4Strings() {
        int count = 3;
        List<String> uuidStrs = service.batchGenerateVersion4Strings(count);
        assertNotNull(uuidStrs);
        assertEquals(count, uuidStrs.size());
        for (String uuidStr : uuidStrs) {
            assertNotNull(uuidStr);
            assertEquals(36, uuidStr.length());
        }
    }

    @Test
    void testBatchGenerateNegativeCount() {
        UuidException e = assertThrows(UuidException.class, () -> service.batchGenerateVersion4(-1));
        assertEquals("INVALID_LENGTH", e.getErrorCode());
    }

    @Test
    void testParseValidUuid() {
        String validUuid = "550e8400-e29b-41d4-a716-446655440000";
        UUID uuid = service.parse(validUuid);
        assertNotNull(uuid);
        assertEquals(validUuid, uuid.toString());
    }

    @Test
    void testParseNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.parse(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testParseInvalidLength() {
        String invalid = "550e8400-e29b-41d4-a716-4466554400";
        UuidException e = assertThrows(UuidException.class, () -> service.parse(invalid));
        assertEquals("INVALID_LENGTH", e.getErrorCode());
    }

    @Test
    void testParseInvalidDashes() {
        String invalid = "550e8400e29b41d4a716446655440000";
        UuidException e = assertThrows(UuidException.class, () -> service.parse(invalid));
        assertEquals("INVALID_FORMAT", e.getErrorCode());
    }

    @Test
    void testParseInvalidChars() {
        String invalid = "550e8400-e29b-41d4-a716-44665544000g";
        UuidException e = assertThrows(UuidException.class, () -> service.parse(invalid));
        assertEquals("INVALID_CHARS", e.getErrorCode());
    }

    @Test
    void testParseWithAllowNoDashes() {
        String noDashes = "550e8400e29b41d4a716446655440000";
        UuidParseOptions options = UuidParseOptions.DEFAULT.withAllowNoDashes(true);
        UUID uuid = service.parse(noDashes, options);
        assertNotNull(uuid);
        assertEquals("550e8400-e29b-41d4-a716-446655440000", uuid.toString());
    }

    @Test
    void testParseWithSurroundingWhitespace() {
        String withWhitespace = "  550e8400-e29b-41d4-a716-446655440000  ";
        UuidParseOptions options = UuidParseOptions.DEFAULT.withAllowSurroundingWhitespace(true);
        UUID uuid = service.parse(withWhitespace, options);
        assertNotNull(uuid);
        assertEquals("550e8400-e29b-41d4-a716-446655440000", uuid.toString());
    }

    @Test
    void testParseWithIgnoreCase() {
        String upperCase = "550E8400-E29B-41D4-A716-446655440000";
        UuidParseOptions options = UuidParseOptions.DEFAULT.withIgnoreCase(true);
        UUID uuid = service.parse(upperCase, options);
        assertNotNull(uuid);
        assertEquals("550e8400-e29b-41d4-a716-446655440000", uuid.toString());
    }

    @Test
    void testParseLenientMode() {
        String messy = "  550E8400E29B41D4A716446655440000  ";
        UUID uuid = service.parse(messy, UuidParseOptions.LENIENT);
        assertNotNull(uuid);
        assertEquals("550e8400-e29b-41d4-a716-446655440000", uuid.toString());
    }

    @Test
    void testIsValid() {
        assertTrue(service.isValid("550e8400-e29b-41d4-a716-446655440000"));
        assertFalse(service.isValid(null));
        assertFalse(service.isValid("invalid"));
        assertFalse(service.isValid("550e8400e29b41d4a716446655440000"));
    }

    @Test
    void testIsValidWithOptions() {
        UuidParseOptions options = UuidParseOptions.LENIENT;
        assertTrue(service.isValid("  550E8400E29B41D4A716446655440000  ", options));
    }

    @Test
    void testToCanonical() {
        String canonical = service.toCanonical("550e8400-e29b-41d4-a716-446655440000");
        assertEquals("550e8400-e29b-41d4-a716-446655440000", canonical);
    }

    @Test
    void testToUpperCase() {
        String upper = service.toUpperCase("550e8400-e29b-41d4-a716-446655440000");
        assertEquals("550E8400-E29B-41D4-A716-446655440000", upper);
    }

    @Test
    void testToLowerCase() {
        String lower = service.toLowerCase("550E8400-E29B-41D4-A716-446655440000");
        assertEquals("550e8400-e29b-41d4-a716-446655440000", lower);
    }

    @Test
    void testToNoDashes() {
        String noDashes = service.toNoDashes("550e8400-e29b-41d4-a716-446655440000");
        assertEquals("550e8400e29b41d4a716446655440000", noDashes);
        assertEquals(32, noDashes.length());
    }

    @Test
    void testGetSegmentedView() {
        UuidSegmentedView view = service.getSegmentedView("550e8400-e29b-41d4-a716-446655440000");
        assertNotNull(view);
        assertEquals("550e8400", view.timeLow());
        assertEquals("e29b", view.timeMid());
        assertEquals("41d4", view.timeHiAndVersion());
        assertEquals("a7", view.clockSeqHiAndReserved());
        assertEquals("16", view.clockSeqLow());
        assertEquals("446655440000", view.node());
    }

    @Test
    void testSegmentedViewRoundTrip() {
        String original = "550e8400-e29b-41d4-a716-446655440000";
        UuidSegmentedView view = service.getSegmentedView(original);
        assertEquals(original, view.toCanonical());
        UUID uuid = view.toUuid();
        assertEquals(original, uuid.toString());
    }

    @Test
    void testGetVersion() {
        UuidVersion v4 = service.getVersion("550e8400-e29b-41d4-a716-446655440000");
        assertEquals(UuidVersion.VERSION_4, v4);

        UuidVersion nil = service.getVersion(service.generateNil());
        assertEquals(UuidVersion.NIL, nil);
    }

    @Test
    void testIsNil() {
        assertTrue(service.isNil(service.generateNil()));
        assertFalse(service.isNil(service.generateVersion4()));
    }

    @Test
    void testToBytesAndFromBytes() {
        UUID original = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        byte[] bytes = service.toBytes(original);
        assertEquals(16, bytes.length);
        UUID restored = service.fromBytes(bytes);
        assertEquals(original, restored);
    }

    @Test
    void testFromBytesNull() {
        UuidException e = assertThrows(UuidException.class, () -> service.fromBytes(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testFromBytesInvalidLength() {
        byte[] tooShort = new byte[15];
        UuidException e = assertThrows(UuidException.class, () -> service.fromBytes(tooShort));
        assertEquals("INVALID_LENGTH", e.getErrorCode());
    }

    @Test
    void testFromBytesVersion4() {
        byte[] randomBytes = new byte[16];
        Arrays.fill(randomBytes, (byte) 0xFF);
        UUID uuid = service.fromBytesVersion4(randomBytes);
        assertEquals(4, uuid.version());
        assertEquals(2, uuid.variant());
    }

    @Test
    void testToBytesFromString() {
        String uuidStr = "550e8400-e29b-41d4-a716-446655440000";
        UUID uuid = UUID.fromString(uuidStr);
        byte[] fromUuid = service.toBytes(uuid);
        byte[] fromString = service.toBytes(uuidStr);
        assertArrayEquals(fromUuid, fromString);
    }

    @Test
    void testBatchParseAllSuccess() {
        List<String> items = Arrays.asList(
                "550e8400-e29b-41d4-a716-446655440000",
                "123e4567-e89b-12d3-a456-426614174000",
                "00000000-0000-0000-0000-000000000000"
        );
        UuidBatchRequest request = UuidBatchRequest.of(items);
        UuidBatchResult result = service.batchParse(request);

        assertTrue(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(3, result.items().size());

        for (UuidBatchResult.BatchResultItem item : result.items()) {
            assertTrue(item.success());
            assertNotNull(item.uuid());
            assertNotNull(item.canonical());
        }
    }

    @Test
    void testBatchParsePartialFailureFailFast() {
        List<String> items = Arrays.asList(
                "550e8400-e29b-41d4-a716-446655440000",
                "invalid-uuid",
                "123e4567-e89b-12d3-a456-426614174000"
        );
        UuidBatchRequest request = UuidBatchRequest.of(items, true);
        UuidBatchResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(2, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_LENGTH", result.items().get(1).errorCode());
    }

    @Test
    void testBatchParsePartialFailureContinue() {
        List<String> items = Arrays.asList(
                "550e8400-e29b-41d4-a716-446655440000",
                "invalid-uuid",
                "123e4567-e89b-12d3-a456-426614174000"
        );
        UuidBatchRequest request = UuidBatchRequest.of(items, false);
        UuidBatchResult result = service.batchParse(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchParseNullRequest() {
        UuidException e = assertThrows(UuidException.class, () -> service.batchParse(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testServiceWithCustomRandom() {
        SecureRandom random = new java.security.SecureRandom();
        UuidService service = new UuidService(random);

        UUID uuid1 = service.generateVersion4();
        UUID uuid2 = service.generateVersion4();

        assertNotNull(uuid1);
        assertNotNull(uuid2);
        assertEquals(4, uuid1.version());
        assertEquals(4, uuid2.version());
        assertEquals(2, uuid1.variant());
        assertEquals(2, uuid2.variant());
    }

    @Test
    void testServiceWithNullRandom() {
        UuidException e = assertThrows(UuidException.class, () -> new UuidService(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testValidateVersionWithStrictOption() {
        String validV4 = "550e8400-e29b-41d4-a716-446655440000";
        UuidParseOptions strict = UuidParseOptions.STRICT;
        UUID uuid = service.parse(validV4, strict);
        assertNotNull(uuid);
    }

    @Test
    void testToNoDashesNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.toNoDashes((UUID) null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testGetVersionNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.getVersion((UUID) null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testIsNilNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.isNil((UUID) null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testToBytesNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.toBytes((UUID) null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testGetSegmentedViewNullInput() {
        UuidException e = assertThrows(UuidException.class, () -> service.getSegmentedView((UUID) null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testUuidVersionEnum() {
        assertEquals(1, UuidVersion.VERSION_1.getVersion());
        assertEquals(4, UuidVersion.VERSION_4.getVersion());
        assertEquals(0, UuidVersion.NIL.getVersion());

        assertEquals(UuidVersion.VERSION_4, UuidVersion.fromVersion(4));
        assertEquals(UuidVersion.NIL, UuidVersion.fromVersion(0));
    }

    @Test
    void testUuidParseOptionsDefaults() {
        assertFalse(UuidParseOptions.DEFAULT.lenient());
        assertFalse(UuidParseOptions.DEFAULT.ignoreCase());
        assertFalse(UuidParseOptions.DEFAULT.allowNoDashes());
        assertFalse(UuidParseOptions.DEFAULT.allowSurroundingWhitespace());
        assertFalse(UuidParseOptions.DEFAULT.validateVersion());

        assertTrue(UuidParseOptions.LENIENT.lenient());
        assertTrue(UuidParseOptions.LENIENT.ignoreCase());
        assertTrue(UuidParseOptions.LENIENT.allowNoDashes());
        assertTrue(UuidParseOptions.LENIENT.allowSurroundingWhitespace());
    }

    @Test
    void testUuidParseOptionsWithMethods() {
        UuidParseOptions options = UuidParseOptions.DEFAULT
                .withLenient(true)
                .withIgnoreCase(true)
                .withAllowNoDashes(true)
                .withAllowSurroundingWhitespace(true)
                .withValidateVersion(true);

        assertTrue(options.lenient());
        assertTrue(options.ignoreCase());
        assertTrue(options.allowNoDashes());
        assertTrue(options.allowSurroundingWhitespace());
        assertTrue(options.validateVersion());
    }
}
