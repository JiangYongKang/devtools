package com.devtools.baseradix;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class BaseRadixService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_RADIX = "INVALID_RADIX";
    private static final String ERROR_CODE_INVALID_CHAR = "INVALID_CHAR";
    private static final String ERROR_CODE_NEGATIVE_NOT_ALLOWED = "NEGATIVE_NOT_ALLOWED";
    private static final String ERROR_CODE_LEADING_ZEROS_NOT_ALLOWED = "LEADING_ZEROS_NOT_ALLOWED";
    private static final String ERROR_CODE_OVERFLOW = "OVERFLOW";
    private static final String ERROR_CODE_VALUE_TOO_LONG = "VALUE_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_EMPTY_VALUE = "EMPTY_VALUE";

    private static final int MIN_RADIX = 2;
    private static final int MAX_RADIX = 36;
    private static final int MAX_SINGLE_VALUE_LENGTH = 64;
    private static final int MAX_BATCH_SIZE = 1000;
    private static final int MAX_BATCH_LENGTH_PRODUCT = 10000;

    private static final char[] DIGITS = "0123456789abcdefghijklmnopqrstuvwxyz".toCharArray();

    public BaseRadixService() {
    }

    public BaseRadixConvertResult convert(BaseRadixConvertRequest request) {
        validateRequestNotNull(request);
        validateValuePresent(request.value());

        int sourceRadix = request.sourceRadix();
        int targetRadix = request.targetRadix();
        boolean allowNegative = Boolean.TRUE.equals(request.allowNegative());
        boolean allowLeadingZeros = Boolean.TRUE.equals(request.allowLeadingZeros());
        String separator = request.separator();
        int outputMinLength = request.outputMinLength() != null ? request.outputMinLength() : 0;
        boolean outputUpperCase = Boolean.TRUE.equals(request.outputUpperCase());

        validateRadix(sourceRadix);
        validateRadix(targetRadix);

        String value = removeSeparator(request.value(), separator);

        boolean isNegative = false;
        String absValue = value;

        if (value.startsWith("-")) {
            if (!allowNegative) {
                throw new BaseRadixException(ERROR_CODE_NEGATIVE_NOT_ALLOWED,
                        "Negative numbers not allowed: " + truncateForError(value));
            }
            isNegative = true;
            absValue = value.substring(1);
        } else if (value.startsWith("+")) {
            absValue = value.substring(1);
        }

        if (absValue.isEmpty()) {
            throw new BaseRadixException(ERROR_CODE_EMPTY_VALUE, "Empty numeric value");
        }

        if (!allowLeadingZeros && absValue.length() > 1 && absValue.charAt(0) == '0') {
            throw new BaseRadixException(ERROR_CODE_LEADING_ZEROS_NOT_ALLOWED,
                    "Leading zeros not allowed: " + truncateForError(value));
        }

        if (absValue.length() > MAX_SINGLE_VALUE_LENGTH) {
            throw new BaseRadixException(ERROR_CODE_VALUE_TOO_LONG,
                    "Value length (" + absValue.length() + ") exceeds limit (" + MAX_SINGLE_VALUE_LENGTH + ")");
        }

        long numericValue = parseToLong(absValue, sourceRadix);

        if (isNegative) {
            if (numericValue == Long.MIN_VALUE) {
                throw new BaseRadixException(ERROR_CODE_OVERFLOW,
                        "Value exceeds representable range for signed 64-bit integer");
            }
            numericValue = -numericValue;
        }

        String convertedValue = longToRadixString(Math.abs(numericValue), targetRadix);

        if (isNegative && !convertedValue.equals("0")) {
            convertedValue = "-" + convertedValue;
        }

        if (outputMinLength > 0) {
            convertedValue = padToMinLength(convertedValue, outputMinLength);
        }

        if (outputUpperCase) {
            convertedValue = convertedValue.toUpperCase();
        }

        return new BaseRadixConvertResult(
                request.value(),
                sourceRadix,
                targetRadix,
                convertedValue,
                isNegative,
                numericValue
        );
    }

    public BaseRadixBatchResult batchConvert(BaseRadixBatchRequest request) {
        if (request == null || request.items() == null) {
            throw new BaseRadixException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }

        List<BaseRadixConvertRequest> items = request.items();
        int batchSize = items.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new BaseRadixException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")");
        }

        int totalLength = 0;
        for (BaseRadixConvertRequest item : items) {
            if (item != null && item.value() != null) {
                totalLength += item.value().length();
            }
        }

        if (totalLength > MAX_BATCH_LENGTH_PRODUCT) {
            throw new BaseRadixException(ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total input length (" + totalLength + ") exceeds batch limit (" + MAX_BATCH_LENGTH_PRODUCT + ")");
        }

        boolean failFast = Boolean.TRUE.equals(request.failFast());
        List<BaseRadixBatchResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            BaseRadixConvertRequest item = items.get(i);
            try {
                BaseRadixConvertResult result = convert(item);
                results.add(new BaseRadixBatchResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (BaseRadixException e) {
                results.add(new BaseRadixBatchResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    break;
                }
            }
        }

        return new BaseRadixBatchResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    private void validateRequestNotNull(BaseRadixConvertRequest request) {
        if (request == null) {
            throw new BaseRadixException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
    }

    private void validateValuePresent(String value) {
        if (value == null) {
            throw new BaseRadixException(ERROR_CODE_NULL_INPUT, "Value cannot be null");
        }
        if (value.isBlank()) {
            throw new BaseRadixException(ERROR_CODE_EMPTY_VALUE, "Value cannot be blank");
        }
    }

    private void validateRadix(int radix) {
        if (radix < MIN_RADIX || radix > MAX_RADIX) {
            throw new BaseRadixException(ERROR_CODE_INVALID_RADIX,
                    "Invalid radix: " + radix + ". Must be between " + MIN_RADIX + " and " + MAX_RADIX);
        }
    }

    private String removeSeparator(String value, String separator) {
        if (separator == null || separator.isEmpty()) {
            return value;
        }
        return value.replace(separator, "");
    }

    private long parseToLong(String value, int radix) {
        long result = 0;
        long limit = Long.MAX_VALUE;
        long multmin = limit / radix;

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int digit = charToDigit(c, radix);

            if (result > multmin) {
                throw new BaseRadixException(ERROR_CODE_OVERFLOW,
                        "Value exceeds representable range for 64-bit integer: " + truncateForError(value));
            }

            result = result * radix;

            if (result > limit - digit) {
                throw new BaseRadixException(ERROR_CODE_OVERFLOW,
                        "Value exceeds representable range for 64-bit integer: " + truncateForError(value));
            }

            result = result + digit;
        }

        return result;
    }

    private int charToDigit(char c, int radix) {
        int digit;
        if (c >= '0' && c <= '9') {
            digit = c - '0';
        } else if (c >= 'a' && c <= 'z') {
            digit = c - 'a' + 10;
        } else if (c >= 'A' && c <= 'Z') {
            digit = c - 'A' + 10;
        } else {
            throw new BaseRadixException(ERROR_CODE_INVALID_CHAR,
                    "Invalid character '" + c + "' for radix " + radix);
        }

        if (digit >= radix) {
            throw new BaseRadixException(ERROR_CODE_INVALID_CHAR,
                    "Character '" + c + "' (value " + digit + ") is not valid for radix " + radix);
        }

        return digit;
    }

    private String longToRadixString(long value, int radix) {
        if (value == 0) {
            return "0";
        }

        StringBuilder sb = new StringBuilder();
        long remaining = value;

        while (remaining > 0) {
            int digit = (int) (remaining % radix);
            sb.append(DIGITS[digit]);
            remaining = remaining / radix;
        }

        return sb.reverse().toString();
    }

    private String padToMinLength(String value, int minLength) {
        if (value.length() >= minLength) {
            return value;
        }

        boolean isNegative = value.startsWith("-");
        String absValue = isNegative ? value.substring(1) : value;

        int padCount = minLength - absValue.length();
        if (padCount <= 0) {
            return value;
        }

        StringBuilder padded = new StringBuilder();
        if (isNegative) {
            padded.append("-");
        }
        padded.append("0".repeat(padCount));
        padded.append(absValue);

        return padded.toString();
    }

    private String truncateForError(String value) {
        if (value == null) return "null";
        if (value.length() <= 50) return value;
        return value.substring(0, 50) + "...(truncated)";
    }

    public static int getMinRadix() {
        return MIN_RADIX;
    }

    public static int getMaxRadix() {
        return MAX_RADIX;
    }

    public static int getMaxSingleValueLength() {
        return MAX_SINGLE_VALUE_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxBatchLengthProduct() {
        return MAX_BATCH_LENGTH_PRODUCT;
    }
}
