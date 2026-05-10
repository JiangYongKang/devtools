package com.devtools.uuidtool;

public record UuidParseOptions(
        boolean lenient,
        boolean ignoreCase,
        boolean allowNoDashes,
        boolean allowSurroundingWhitespace,
        boolean validateVersion
) {

    public static UuidParseOptions DEFAULT = new UuidParseOptions(false, false, false, false, false);

    public static UuidParseOptions LENIENT = new UuidParseOptions(true, true, true, true, false);

    public static UuidParseOptions STRICT = new UuidParseOptions(false, false, false, false, true);

    public UuidParseOptions withLenient(boolean lenient) {
        return new UuidParseOptions(lenient, this.ignoreCase, this.allowNoDashes, this.allowSurroundingWhitespace, this.validateVersion);
    }

    public UuidParseOptions withIgnoreCase(boolean ignoreCase) {
        return new UuidParseOptions(this.lenient, ignoreCase, this.allowNoDashes, this.allowSurroundingWhitespace, this.validateVersion);
    }

    public UuidParseOptions withAllowNoDashes(boolean allowNoDashes) {
        return new UuidParseOptions(this.lenient, this.ignoreCase, allowNoDashes, this.allowSurroundingWhitespace, this.validateVersion);
    }

    public UuidParseOptions withAllowSurroundingWhitespace(boolean allowSurroundingWhitespace) {
        return new UuidParseOptions(this.lenient, this.ignoreCase, this.allowNoDashes, allowSurroundingWhitespace, this.validateVersion);
    }

    public UuidParseOptions withValidateVersion(boolean validateVersion) {
        return new UuidParseOptions(this.lenient, this.ignoreCase, this.allowNoDashes, this.allowSurroundingWhitespace, validateVersion);
    }
}
