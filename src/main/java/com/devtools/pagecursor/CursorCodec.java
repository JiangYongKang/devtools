package com.devtools.pagecursor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public class CursorCodec {

    public static final int MAX_CURSOR_BYTES = 2048;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private static final byte VERSION = 0x01;
    private static final String DIGEST_ALGO = "SHA-256";
    private static final int SIGNATURE_LEN = 16;

    private final Clock clock;
    private final byte[] signatureSalt;
    private final Duration ttl;

    public CursorCodec(byte[] signatureSalt) {
        this(Clock.systemUTC(), signatureSalt, DEFAULT_TTL);
    }

    public CursorCodec(Clock clock, byte[] signatureSalt, Duration ttl) {
        this.clock = Objects.requireNonNull(clock);
        this.signatureSalt = Objects.requireNonNull(signatureSalt).clone();
        this.ttl = Objects.requireNonNull(ttl);
    }

    public String encode(List<SortKeyValue> sortKeyValues) {
        long issuedAt = clock.millis();
        byte[] payload = buildPayload(sortKeyValues, issuedAt);
        byte[] signature = computeSignature(payload);
        byte[] cursorBytes = concat(payload, signature);
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(cursorBytes);
        if (encoded.length() > MAX_CURSOR_BYTES) {
            throw new PageCursorException(
                    "CURSOR_TOO_LARGE",
                    "Cursor exceeds " + MAX_CURSOR_BYTES + " bytes",
                    encoded.length()
            );
        }
        return encoded;
    }

    public Optional<DecodedCursor> decode(String cursorString) {
        if (cursorString == null || cursorString.isBlank()) {
            return Optional.empty();
        }
        byte[] cursorBytes;
        try {
            cursorBytes = Base64.getUrlDecoder().decode(cursorString);
        } catch (IllegalArgumentException e) {
            throw new PageCursorException("INVALID_CURSOR", "Cursor is not valid Base64Url", cursorString.length());
        }
        if (cursorBytes.length < SIGNATURE_LEN + 9) {
            throw new PageCursorException("INVALID_CURSOR", "Cursor truncated", cursorBytes.length);
        }
        int payloadLen = cursorBytes.length - SIGNATURE_LEN;
        byte[] payload = Arrays.copyOfRange(cursorBytes, 0, payloadLen);
        byte[] actualSig = Arrays.copyOfRange(cursorBytes, payloadLen, cursorBytes.length);
        byte[] expectedSig = computeSignature(payload);
        if (!MessageDigest.isEqual(expectedSig, actualSig)) {
            throw new PageCursorException("CURSOR_TAMPERED", "Cursor signature mismatch");
        }
        DecodedCursor decoded = parsePayload(payload);
        Instant issued = Instant.ofEpochMilli(decoded.issuedAtMillis());
        if (Instant.now(clock).isAfter(issued.plus(ttl))) {
            throw new PageCursorException("CURSOR_EXPIRED", "Cursor has expired", decoded.issuedAtMillis());
        }
        return Optional.of(decoded);
    }

    private byte[] buildPayload(List<SortKeyValue> sortKeyValues, long issuedAt) {
        int size = 9;
        for (SortKeyValue kv : sortKeyValues) {
            size += 2 + kv.name().length();
            byte[] valBytes = serializeValue(kv.value());
            size += 4 + valBytes.length;
        }
        byte[] buf = new byte[size];
        buf[0] = VERSION;
        writeLong(buf, 1, issuedAt);
        int pos = 9;
        for (SortKeyValue kv : sortKeyValues) {
            byte[] nameBytes = kv.name().getBytes(StandardCharsets.UTF_8);
            writeShort(buf, pos, (short) nameBytes.length);
            pos += 2;
            System.arraycopy(nameBytes, 0, buf, pos, nameBytes.length);
            pos += nameBytes.length;
            byte[] valBytes = serializeValue(kv.value());
            writeInt(buf, pos, valBytes.length);
            pos += 4;
            System.arraycopy(valBytes, 0, buf, pos, valBytes.length);
            pos += valBytes.length;
        }
        return buf;
    }

    private DecodedCursor parsePayload(byte[] payload) {
        int pos = 0;
        if (payload[pos] != VERSION) {
            throw new PageCursorException("INVALID_CURSOR", "Unsupported cursor version", payload[0]);
        }
        pos++;
        long issuedAt = readLong(payload, pos);
        pos += 8;
        DecodedCursor.Builder builder = DecodedCursor.builder().issuedAtMillis(issuedAt);
        while (pos < payload.length) {
            int nameLen = readShort(payload, pos) & 0xFFFF;
            pos += 2;
            String name = new String(payload, pos, nameLen, StandardCharsets.UTF_8);
            pos += nameLen;
            int valLen = readInt(payload, pos);
            pos += 4;
            Object value = deserializeValue(payload, pos, valLen);
            pos += valLen;
            builder.sortKeyValue(new SortKeyValue(name, value));
        }
        return builder.build();
    }

    private byte[] serializeValue(Object value) {
        if (value instanceof Long l) {
            byte[] buf = new byte[9];
            buf[0] = 0x01;
            writeLong(buf, 1, l);
            return buf;
        }
        if (value instanceof String s) {
            byte[] strBytes = s.getBytes(StandardCharsets.UTF_8);
            byte[] buf = new byte[5 + strBytes.length];
            buf[0] = 0x02;
            writeInt(buf, 1, strBytes.length);
            System.arraycopy(strBytes, 0, buf, 5, strBytes.length);
            return buf;
        }
        throw new PageCursorException("INVALID_CURSOR_VALUE", "Unsupported value type: " + value.getClass());
    }

    private Object deserializeValue(byte[] buf, int off, int len) {
        byte type = buf[off];
        off++;
        return switch (type) {
            case 0x01 -> readLong(buf, off);
            case 0x02 -> {
                int strLen = readInt(buf, off);
                off += 4;
                yield new String(buf, off, strLen, StandardCharsets.UTF_8);
            }
            default -> throw new PageCursorException("INVALID_CURSOR", "Unknown value type: " + type);
        };
    }

    private byte[] computeSignature(byte[] payload) {
        try {
            MessageDigest md = MessageDigest.getInstance(DIGEST_ALGO);
            md.update(signatureSalt);
            md.update(payload);
            byte[] full = md.digest();
            return Arrays.copyOfRange(full, 0, SIGNATURE_LEN);
        } catch (NoSuchAlgorithmException e) {
            throw new PageCursorException("CURSOR_SIGNATURE_ERROR", "Signature algorithm unavailable");
        }
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = new byte[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    private static void writeLong(byte[] buf, int off, long v) {
        for (int i = 7; i >= 0; i--) {
            buf[off + i] = (byte) (v & 0xFF);
            v >>>= 8;
        }
    }

    private static long readLong(byte[] buf, int off) {
        long v = 0;
        for (int i = 0; i < 8; i++) {
            v = (v << 8) | (buf[off + i] & 0xFF);
        }
        return v;
    }

    private static void writeInt(byte[] buf, int off, int v) {
        for (int i = 3; i >= 0; i--) {
            buf[off + i] = (byte) (v & 0xFF);
            v >>>= 8;
        }
    }

    private static int readInt(byte[] buf, int off) {
        int v = 0;
        for (int i = 0; i < 4; i++) {
            v = (v << 8) | (buf[off + i] & 0xFF);
        }
        return v;
    }

    private static void writeShort(byte[] buf, int off, short v) {
        buf[off] = (byte) ((v >> 8) & 0xFF);
        buf[off + 1] = (byte) (v & 0xFF);
    }

    private static int readShort(byte[] buf, int off) {
        return ((buf[off] & 0xFF) << 8) | (buf[off + 1] & 0xFF);
    }
}
