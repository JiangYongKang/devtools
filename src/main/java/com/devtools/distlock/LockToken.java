package com.devtools.distlock;

import java.util.Objects;

public final class LockToken {

    private final String value;

    public LockToken(String value) {
        if (value == null || value.isBlank()) {
            throw new DistLockException("NULL_INPUT", "LockToken 不能为空");
        }
        this.value = value;
    }

    public String value() {
        return value;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        LockToken lockToken = (LockToken) o;
        return Objects.equals(value, lockToken.value);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
