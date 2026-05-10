package com.devtools.digest;

import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.UnsupportedCharsetException;
import java.util.ArrayList;
import java.util.List;

@Service
public class HashDigestService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_REQUEST = "INVALID_REQUEST";
    private static final String ERROR_CODE_INVALID_CHARSET = "INVALID_CHARSET";

    private static final HashOutputFormat DEFAULT_FORMAT = HashOutputFormat.HEX_LOWERCASE;
    private static final String DEFAULT_CHARSET = "UTF-8";

    public byte[] digestToBytes(byte[] data, HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        if (data == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Data cannot be null");
        }
        HashDigestBuilder builder = HashDigestBuilder.create(algorithm);
        builder.update(data);
        return builder.completeToBytes();
    }

    public byte[] digestTextToBytes(String text, HashAlgorithm algorithm) {
        return digestTextToBytes(text, DEFAULT_CHARSET, algorithm);
    }

    public byte[] digestTextToBytes(String text, String charsetName, HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        if (text == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        Charset charset = resolveCharset(charsetName);
        return digestToBytes(text.getBytes(charset), algorithm);
    }

    public String digestToHexLowercase(byte[] data, HashAlgorithm algorithm) {
        return HashDigestBuilder.bytesToHexLowercase(digestToBytes(data, algorithm));
    }

    public String digestToHexUppercase(byte[] data, HashAlgorithm algorithm) {
        return digestToHexLowercase(data, algorithm).toUpperCase();
    }

    public String digestToBase64(byte[] data, HashAlgorithm algorithm) {
        return java.util.Base64.getEncoder().encodeToString(digestToBytes(data, algorithm));
    }

    public String digestTextToHexLowercase(String text, HashAlgorithm algorithm) {
        return digestTextToHexLowercase(text, DEFAULT_CHARSET, algorithm);
    }

    public String digestTextToHexLowercase(String text, String charsetName, HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        if (text == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        Charset charset = resolveCharset(charsetName);
        return digestToHexLowercase(text.getBytes(charset), algorithm);
    }

    public String digestTextToHexUppercase(String text, HashAlgorithm algorithm) {
        return digestTextToHexUppercase(text, DEFAULT_CHARSET, algorithm);
    }

    public String digestTextToHexUppercase(String text, String charsetName, HashAlgorithm algorithm) {
        return digestTextToHexLowercase(text, charsetName, algorithm).toUpperCase();
    }

    public String digestTextToBase64(String text, HashAlgorithm algorithm) {
        return digestTextToBase64(text, DEFAULT_CHARSET, algorithm);
    }

    public String digestTextToBase64(String text, String charsetName, HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        if (text == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Text cannot be null");
        }
        Charset charset = resolveCharset(charsetName);
        return digestToBase64(text.getBytes(charset), algorithm);
    }

    public HashDigestBuilder createBuilder(HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        return HashDigestBuilder.create(algorithm);
    }

    public HashDigestResult digest(HashDigestRequest request) {
        validateRequest(request);

        HashAlgorithm algorithm = request.algorithm();
        HashOutputFormat format = request.format() != null ? request.format() : DEFAULT_FORMAT;

        byte[] bytes;
        if (request.data() != null) {
            bytes = request.data();
        } else if (request.text() != null) {
            Charset charset = resolveCharset(request.charset());
            bytes = request.text().getBytes(charset);
        } else {
            bytes = new byte[0];
        }

        byte[] digest = digestToBytes(bytes, algorithm);
        String hash = formatDigest(digest, format);

        return new HashDigestResult(hash, algorithm, format, digest, request.businessKey());
    }

    public com.devtools.service.timestamp.BatchResult<HashDigestResult> batchDigest(BatchHashDigestRequest request) {
        if (request == null || request.items() == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<com.devtools.service.timestamp.BatchResult.BatchResultItem<HashDigestResult>> items = new ArrayList<>();
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < request.items().size(); i++) {
            HashDigestRequest itemRequest = request.items().get(i);
            try {
                HashDigestResult result = digest(itemRequest);
                items.add(new com.devtools.service.timestamp.BatchResult.BatchResultItem<>(i, true, result, null, null));
                successCount++;
            } catch (HashDigestException e) {
                items.add(new com.devtools.service.timestamp.BatchResult.BatchResultItem<>(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (request.failFast()) {
                    break;
                }
            }
        }

        return new com.devtools.service.timestamp.BatchResult<>(
                failureCount == 0,
                request.items().size(),
                successCount,
                failureCount,
                items
        );
    }

    public byte[] digestStreamToBytes(InputStream inputStream, HashAlgorithm algorithm) {
        validateAlgorithm(algorithm);
        HashDigestBuilder builder = HashDigestBuilder.create(algorithm);
        builder.updateFromStream(inputStream);
        return builder.completeToBytes();
    }

    public String digestStreamToHexLowercase(InputStream inputStream, HashAlgorithm algorithm) {
        return HashDigestBuilder.bytesToHexLowercase(digestStreamToBytes(inputStream, algorithm));
    }

    public String digestStreamToHexUppercase(InputStream inputStream, HashAlgorithm algorithm) {
        return digestStreamToHexLowercase(inputStream, algorithm).toUpperCase();
    }

    public String digestStreamToBase64(InputStream inputStream, HashAlgorithm algorithm) {
        return java.util.Base64.getEncoder().encodeToString(digestStreamToBytes(inputStream, algorithm));
    }

    private String formatDigest(byte[] digest, HashOutputFormat format) {
        return switch (format) {
            case HEX_LOWERCASE -> HashDigestBuilder.bytesToHexLowercase(digest);
            case HEX_UPPERCASE -> HashDigestBuilder.bytesToHexLowercase(digest).toUpperCase();
            case BASE64 -> java.util.Base64.getEncoder().encodeToString(digest);
        };
    }

    private void validateAlgorithm(HashAlgorithm algorithm) {
        if (algorithm == null) {
            throw new HashDigestException(ERROR_CODE_INVALID_REQUEST, "Algorithm cannot be null");
        }
    }

    private void validateRequest(HashDigestRequest request) {
        if (request == null) {
            throw new HashDigestException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.algorithm() == null) {
            throw new HashDigestException(ERROR_CODE_INVALID_REQUEST, "Algorithm cannot be null");
        }
    }

    private Charset resolveCharset(String charsetName) {
        String actualName = charsetName != null && !charsetName.isBlank() ? charsetName : DEFAULT_CHARSET;
        try {
            return Charset.forName(actualName);
        } catch (UnsupportedCharsetException e) {
            throw new HashDigestException(ERROR_CODE_INVALID_CHARSET,
                    "Invalid charset: " + actualName, e);
        }
    }
}
