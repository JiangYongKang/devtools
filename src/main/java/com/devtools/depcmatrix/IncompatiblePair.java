package com.devtools.depcmatrix;

import java.util.Objects;

public class IncompatiblePair {

    private final String componentA;
    private final String rangeA;
    private final String componentB;
    private final String rangeB;
    private final String mitigation;
    private final String cveReference;

    private final VersionRange parsedRangeA;
    private final VersionRange parsedRangeB;

    public IncompatiblePair(String componentA, String rangeA,
                            String componentB, String rangeB,
                            String mitigation, String cveReference) {
        if (componentA == null || componentA.isEmpty()) {
            throw new DepcMatrixException("INVALID_PAIR", "componentA cannot be null or empty");
        }
        if (componentB == null || componentB.isEmpty()) {
            throw new DepcMatrixException("INVALID_PAIR", "componentB cannot be null or empty");
        }
        if (rangeA == null || rangeA.isEmpty()) {
            throw new DepcMatrixException("INVALID_PAIR", "rangeA cannot be null or empty");
        }
        if (rangeB == null || rangeB.isEmpty()) {
            throw new DepcMatrixException("INVALID_PAIR", "rangeB cannot be null or empty");
        }

        this.componentA = componentA;
        this.rangeA = rangeA;
        this.componentB = componentB;
        this.rangeB = rangeB;
        this.mitigation = mitigation;
        this.cveReference = cveReference;

        this.parsedRangeA = new VersionRange(rangeA);
        this.parsedRangeB = new VersionRange(rangeB);
    }

    public boolean matches(String compA, String versionA, String compB, String versionB) {
        if (componentA.equals(compA) && componentB.equals(compB)) {
            return parsedRangeA.contains(versionA) && parsedRangeB.contains(versionB);
        }
        if (componentA.equals(compB) && componentB.equals(compA)) {
            return parsedRangeA.contains(versionB) && parsedRangeB.contains(versionA);
        }
        return false;
    }

    public String getComponentA() {
        return componentA;
    }

    public String getRangeA() {
        return rangeA;
    }

    public String getComponentB() {
        return componentB;
    }

    public String getRangeB() {
        return rangeB;
    }

    public String getMitigation() {
        return mitigation;
    }

    public String getCveReference() {
        return cveReference;
    }

    public VersionRange getParsedRangeA() {
        return parsedRangeA;
    }

    public VersionRange getParsedRangeB() {
        return parsedRangeB;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        IncompatiblePair that = (IncompatiblePair) o;
        return Objects.equals(componentA, that.componentA) &&
                Objects.equals(rangeA, that.rangeA) &&
                Objects.equals(componentB, that.componentB) &&
                Objects.equals(rangeB, that.rangeB);
    }

    @Override
    public int hashCode() {
        return Objects.hash(componentA, rangeA, componentB, rangeB);
    }
}
