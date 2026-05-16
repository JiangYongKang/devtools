package com.devtools.depcmatrix;

public class VersionRange {

    private final String start;
    private final String end;
    private final boolean includeStart;
    private final boolean includeEnd;

    private final SemanticVersion startSemVer;
    private final SemanticVersion endSemVer;

    public VersionRange(String range) {
        if (range == null || range.isEmpty()) {
            throw new DepcMatrixException("INVALID_RANGE", "Range cannot be null or empty");
        }

        range = range.trim();

        if (range.startsWith("[") || range.startsWith("(")) {
            this.includeStart = range.startsWith("[");
            int commaIdx = range.indexOf(',');
            if (commaIdx < 0) {
                throw new DepcMatrixException("INVALID_RANGE", "Range must contain comma: " + range);
            }
            this.start = range.substring(1, commaIdx).trim();

            String endPart = range.substring(commaIdx + 1).trim();
            if (endPart.endsWith("]") || endPart.endsWith(")")) {
                this.includeEnd = endPart.endsWith("]");
                this.end = endPart.substring(0, endPart.length() - 1).trim();
            } else {
                throw new DepcMatrixException("INVALID_RANGE", "Range must end with ] or ): " + range);
            }
        } else {
            if (range.contains(" - ")) {
                String[] parts = range.split(" - ");
                this.start = parts[0].trim();
                this.end = parts[1].trim();
                this.includeStart = true;
                this.includeEnd = true;
            } else {
                this.start = range;
                this.end = range;
                this.includeStart = true;
                this.includeEnd = true;
            }
        }

        if (!start.isEmpty()) {
            try {
                this.startSemVer = new SemanticVersion(start);
            } catch (DepcMatrixException e) {
                throw new DepcMatrixException("INVALID_RANGE", "Invalid start version: " + start);
            }
        } else {
            this.startSemVer = null;
        }
        if (!end.isEmpty()) {
            try {
                this.endSemVer = new SemanticVersion(end);
            } catch (DepcMatrixException e) {
                throw new DepcMatrixException("INVALID_RANGE", "Invalid end version: " + end);
            }
        } else {
            this.endSemVer = null;
        }
    }

    public boolean contains(String versionStr) {
        SemanticVersion version;
        try {
            version = new SemanticVersion(versionStr);
        } catch (DepcMatrixException e) {
            return false;
        }
        return contains(version);
    }

    public boolean contains(SemanticVersion version) {
        if (version == null) {
            return false;
        }

        if (startSemVer != null) {
            int cmp = version.compareTo(startSemVer);
            if (includeStart) {
                if (cmp < 0) return false;
            } else {
                if (cmp <= 0) return false;
            }
        }

        if (endSemVer != null) {
            int cmp = version.compareTo(endSemVer);
            if (includeEnd) {
                if (cmp > 0) return false;
            } else {
                if (cmp >= 0) return false;
            }
        }

        return true;
    }

    public boolean overlaps(VersionRange other) {
        if (other == null) {
            return false;
        }

        if (this.endSemVer == null || other.startSemVer == null) {
            return true;
        }
        if (this.startSemVer == null || other.endSemVer == null) {
            return true;
        }

        int thisEndVsOtherStart = this.endSemVer.compareTo(other.startSemVer);
        if (this.includeEnd && other.includeStart) {
            if (thisEndVsOtherStart < 0) return false;
        } else {
            if (thisEndVsOtherStart <= 0) return false;
        }

        int otherEndVsThisStart = other.endSemVer.compareTo(this.startSemVer);
        if (other.includeEnd && this.includeStart) {
            if (otherEndVsThisStart < 0) return false;
        } else {
            if (otherEndVsThisStart <= 0) return false;
        }

        return true;
    }

    public String getStart() {
        return start;
    }

    public String getEnd() {
        return end;
    }

    public boolean isIncludeStart() {
        return includeStart;
    }

    public boolean isIncludeEnd() {
        return includeEnd;
    }

    public SemanticVersion getStartSemVer() {
        return startSemVer;
    }

    public SemanticVersion getEndSemVer() {
        return endSemVer;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(includeStart ? "[" : "(");
        sb.append(start);
        sb.append(",");
        sb.append(end);
        sb.append(includeEnd ? "]" : ")");
        return sb.toString();
    }
}
