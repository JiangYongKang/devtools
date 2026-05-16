package com.devtools.apiversioning;

public record VersionTriple(int major, int minor, String previewChannel) {

    private static final int MAX_HEADER_VALUE_LENGTH = 100;
    private static final int MAX_VERSION_COMPONENT = 999;

    public VersionTriple {
        if (major < 0 || major > MAX_VERSION_COMPONENT) {
            throw new IllegalArgumentException("Major version out of range");
        }
        if (minor < 0 || minor > MAX_VERSION_COMPONENT) {
            throw new IllegalArgumentException("Minor version out of range");
        }
        if (previewChannel != null && !isValidPreviewChannel(previewChannel)) {
            throw new IllegalArgumentException("Invalid preview channel format");
        }
    }

    public static VersionTriple of(int major, int minor) {
        return new VersionTriple(major, minor, null);
    }

    public static VersionTriple ofPreview(int major, int minor, String channel) {
        return new VersionTriple(major, minor, channel);
    }

    public static VersionTriple parse(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Version string cannot be blank");
        }
        if (value.length() > MAX_HEADER_VALUE_LENGTH) {
            throw new IllegalArgumentException("Version string too long");
        }

        String trimmed = value.trim();
        int dashIndex = trimmed.indexOf('-');

        String channel = null;
        String versionPart = trimmed;

        if (dashIndex >= 0) {
            channel = trimmed.substring(dashIndex + 1);
            versionPart = trimmed.substring(0, dashIndex);
        }

        String[] parts = versionPart.split("\\.");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Version must be in format major.minor");
        }

        try {
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            return new VersionTriple(major, minor, channel);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid version number format", e);
        }
    }

    private static boolean isValidPreviewChannel(String channel) {
        if (channel == null || channel.isBlank()) {
            return true;
        }
        if (channel.length() > 50) {
            return false;
        }
        return channel.matches("^[a-zA-Z0-9_-]+$");
    }

    public boolean isPreview() {
        return previewChannel != null && !previewChannel.isBlank();
    }

    public String toHeaderString() {
        if (isPreview()) {
            return major + "." + minor + "-" + previewChannel;
        }
        return major + "." + minor;
    }

    public int compareTo(VersionTriple other) {
        if (this.major != other.major) {
            return Integer.compare(this.major, other.major);
        }
        if (this.minor != other.minor) {
            return Integer.compare(this.minor, other.minor);
        }
        if (this.previewChannel == null && other.previewChannel == null) {
            return 0;
        }
        if (this.previewChannel == null) {
            return 1;
        }
        if (other.previewChannel == null) {
            return -1;
        }
        return this.previewChannel.compareTo(other.previewChannel);
    }
}
