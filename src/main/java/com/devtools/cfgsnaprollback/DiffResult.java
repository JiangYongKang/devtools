package com.devtools.cfgsnaprollback;

import java.util.Collections;
import java.util.List;

public record DiffResult(
        String baseSnapshotId,
        String targetSnapshotId,
        int totalHunks,
        List<DiffHunk> hunks
) {
    public static final int MAX_HUNKS = 500;

    public record DiffHunk(
            ChangeType changeType,
            String keyPath,
            String oldValueMasked,
            String newValueMasked
    ) {
        public enum ChangeType {
            ADD,
            MODIFY,
            DELETE
        }
    }

    public DiffResult {
        if (hunks == null) {
            hunks = Collections.emptyList();
        } else if (hunks.size() > MAX_HUNKS) {
            hunks = hunks.subList(0, MAX_HUNKS);
        }
        hunks = Collections.unmodifiableList(hunks);
    }

    public int addCount() {
        return (int) hunks.stream().filter(h -> h.changeType() == DiffHunk.ChangeType.ADD).count();
    }

    public int modifyCount() {
        return (int) hunks.stream().filter(h -> h.changeType() == DiffHunk.ChangeType.MODIFY).count();
    }

    public int deleteCount() {
        return (int) hunks.stream().filter(h -> h.changeType() == DiffHunk.ChangeType.DELETE).count();
    }
}
