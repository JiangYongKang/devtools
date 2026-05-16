package com.devtools.depcmatrix;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SemanticVersion implements Comparable<SemanticVersion> {

    private static final Pattern SEMVER_PATTERN = Pattern.compile(
            "^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-((?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*)(?:\\.(?:0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*))*))?(?:\\+([0-9a-zA-Z-]+(?:\\.[0-9a-zA-Z-]+)*))?$"
    );

    private final int major;
    private final int minor;
    private final int patch;
    private final String preRelease;
    private final String buildMetadata;
    private final String original;

    public SemanticVersion(String version) {
        if (version == null || version.isEmpty()) {
            throw new DepcMatrixException("INVALID_SEMVER", "Version cannot be null or empty");
        }
        this.original = version;

        Matcher matcher = SEMVER_PATTERN.matcher(version);
        if (!matcher.matches()) {
            throw new DepcMatrixException("INVALID_SEMVER", "Invalid semver format: " + version);
        }

        this.major = Integer.parseInt(matcher.group(1));
        this.minor = Integer.parseInt(matcher.group(2));
        this.patch = Integer.parseInt(matcher.group(3));
        this.preRelease = matcher.group(4);
        this.buildMetadata = matcher.group(5);
    }

    public int getMajor() {
        return major;
    }

    public int getMinor() {
        return minor;
    }

    public int getPatch() {
        return patch;
    }

    public String getPreRelease() {
        return preRelease;
    }

    public String getBuildMetadata() {
        return buildMetadata;
    }

    public String getOriginal() {
        return original;
    }

    @Override
    public int compareTo(SemanticVersion other) {
        if (other == null) {
            return 1;
        }

        if (this.major != other.major) {
            return Integer.compare(this.major, other.major);
        }
        if (this.minor != other.minor) {
            return Integer.compare(this.minor, other.minor);
        }
        if (this.patch != other.patch) {
            return Integer.compare(this.patch, other.patch);
        }

        if (this.preRelease == null && other.preRelease == null) {
            return 0;
        }
        if (this.preRelease == null) {
            return 1;
        }
        if (other.preRelease == null) {
            return -1;
        }

        String[] thisParts = this.preRelease.split("\\.");
        String[] otherParts = other.preRelease.split("\\.");

        int maxLength = Math.max(thisParts.length, otherParts.length);
        for (int i = 0; i < maxLength; i++) {
            if (i >= thisParts.length) {
                return -1;
            }
            if (i >= otherParts.length) {
                return 1;
            }

            String thisPart = thisParts[i];
            String otherPart = otherParts[i];

            boolean thisIsNumeric = thisPart.matches("\\d+");
            boolean otherIsNumeric = otherPart.matches("\\d+");

            if (thisIsNumeric && otherIsNumeric) {
                int thisNum = Integer.parseInt(thisPart);
                int otherNum = Integer.parseInt(otherPart);
                if (thisNum != otherNum) {
                    return Integer.compare(thisNum, otherNum);
                }
            } else if (thisIsNumeric) {
                return -1;
            } else if (otherIsNumeric) {
                return 1;
            } else {
                int cmp = thisPart.compareTo(otherPart);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }

        return 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SemanticVersion that = (SemanticVersion) o;
        return major == that.major &&
                minor == that.minor &&
                patch == that.patch &&
                Objects.equals(preRelease, that.preRelease);
    }

    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, preRelease);
    }

    @Override
    public String toString() {
        return original;
    }
}
