package com.devtools.pagecursor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record DecodedCursor(long issuedAtMillis, List<SortKeyValue> sortKeyValues) {
    public DecodedCursor {
        if (sortKeyValues == null) {
            sortKeyValues = Collections.emptyList();
        }
        sortKeyValues = Collections.unmodifiableList(new ArrayList<>(sortKeyValues));
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private long issuedAtMillis;
        private final List<SortKeyValue> sortKeyValues = new ArrayList<>();

        public Builder issuedAtMillis(long issuedAtMillis) {
            this.issuedAtMillis = issuedAtMillis;
            return this;
        }

        public Builder sortKeyValue(SortKeyValue kv) {
            this.sortKeyValues.add(kv);
            return this;
        }

        public DecodedCursor build() {
            return new DecodedCursor(issuedAtMillis, sortKeyValues);
        }
    }
}
