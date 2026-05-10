package com.devtools.digest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

public class HashDigestBuilder {

    private static final String ERROR_CODE_ALGORITHM_UNAVAILABLE = "ALGORITHM_UNAVAILABLE";
    private static final String ERROR_CODE_BUILDER_ALREADY_COMPLETED = "BUILDER_ALREADY_COMPLETED";
    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_CHARSET = "INVALID_CHARSET";
    private static final String ERROR_CODE_READ_STREAM_FAILED = "READ_STREAM_FAILED";

    private static final int DEFAULT_BUFFER_SIZE = 8192;

    private final HashAlgorithm algorithm;
    private final MessageDigest messageDigest;
    private boolean completed;
    private byte[] cachedDigest;

    private HashDigestBuilder(HashAlgorithm algorithm) {
        this.algorithm = algorithm;
        try {
            this.messageDigest = MessageDigest.getInstance(algorithm.getJdkAlgorithmName());
        } catch (NoSuchAlgorithmException e) {
            throw new HashDigestException(ERROR_CODE_ALGORITHM_UNAVAILABLE,
                    "Algorithm " + algorithm.getJdkAlgorithmName() + " is not available in this environment", e);
        }
        this.completed = false;
    }

    public static HashDigestBuilder create(HashAlgorithm algorithm) {
        return new HashDigestBuilder(algorithm);
    }

    public HashAlgorithm getAlgorithm() {
        return algorithm;
    }

    public HashDigestBuilder update(byte[] data) {
        checkNotCompleted();
        if (data == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Data cannot be null");
        }
        messageDigest.update(data);
        return this;
    }

    public HashDigestBuilder update(byte[] data, int offset, int length) {
        checkNotCompleted();
        if (data == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Data cannot be null");
        }
        messageDigest.update(data, offset, length);
        return this;
    }

    public HashDigestBuilder update(String text) {
        return update(text, StandardCharsets.UTF_8);
    }

    public HashDigestBuilder update(String text, String charsetName) {
        checkNotCompleted();
        if (text == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        Charset charset;
        try {
            charset = charsetName != null ? Charset.forName(charsetName) : StandardCharsets.UTF_8;
        } catch (Exception e) {
            throw new HashDigestException(ERROR_CODE_INVALID_CHARSET,
                    "Invalid charset: " + charsetName, e);
        }
        messageDigest.update(text.getBytes(charset));
        return this;
    }

    public HashDigestBuilder update(String text, Charset charset) {
        checkNotCompleted();
        if (text == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        Charset actualCharset = charset != null ? charset : StandardCharsets.UTF_8;
        messageDigest.update(text.getBytes(actualCharset));
        return this;
    }

    public HashDigestBuilder updateFromStream(InputStream inputStream) {
        return updateFromStream(inputStream, DEFAULT_BUFFER_SIZE);
    }

    public HashDigestBuilder updateFromStream(InputStream inputStream, int bufferSize) {
        checkNotCompleted();
        if (inputStream == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "InputStream cannot be null");
        }
        if (bufferSize <= 0) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Buffer size must be positive");
        }
        byte[] buffer = new byte[bufferSize];
        int bytesRead;
        try {
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                messageDigest.update(buffer, 0, bytesRead);
            }
        } catch (IOException e) {
            throw new HashDigestException(ERROR_CODE_READ_STREAM_FAILED,
                    "Failed to read from InputStream", e);
        }
        return this;
    }

    private void checkNotCompleted() {
        if (completed) {
            throw new HashDigestException(ERROR_CODE_BUILDER_ALREADY_COMPLETED,
                    "Builder has already been completed. Call reset() to reuse or create a new builder.");
        }
    }

    public byte[] completeToBytes() {
        if (!completed) {
            cachedDigest = messageDigest.digest();
            completed = true;
        }
        return cachedDigest.clone();
    }

    public String completeToHexLowercase() {
        return bytesToHexLowercase(completeToBytes());
    }

    public String completeToHexUppercase() {
        return completeToHexLowercase().toUpperCase();
    }

    public String completeToBase64() {
        return Base64.getEncoder().encodeToString(completeToBytes());
    }

    public String complete(HashOutputFormat format) {
        HashOutputFormat actualFormat = format != null ? format : HashOutputFormat.HEX_LOWERCASE;
        return switch (actualFormat) {
            case HEX_LOWERCASE -> completeToHexLowercase();
            case HEX_UPPERCASE -> completeToHexUppercase();
            case BASE64 -> completeToBase64();
        };
    }

    public HashDigestBuilder reset() {
        messageDigest.reset();
        completed = false;
        cachedDigest = null;
        return this;
    }

    public boolean isCompleted() {
        return completed;
    }

    static String bytesToHexLowercase(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }
}
