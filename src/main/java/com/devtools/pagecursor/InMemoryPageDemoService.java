package com.devtools.pagecursor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public class InMemoryPageDemoService {

    private final PageCursorService pageCursorService;
    private final List<DemoItem> dataset;

    public record DemoItem(long id, String name, long score) {
    }

    public InMemoryPageDemoService(PageCursorService pageCursorService, List<DemoItem> dataset) {
        this.pageCursorService = pageCursorService;
        this.dataset = new ArrayList<>(dataset);
        this.dataset.sort(Comparator.comparingLong(DemoItem::score).reversed().thenComparingLong(DemoItem::id));
    }

    public PageResult<DemoItem> fetchPage(PageRequest request) {
        PageRequest normalized = pageCursorService.normalizeAndValidate(request);
        int pageSize = normalized.normalizedSize();

        List<DemoItem> filtered = new ArrayList<>(dataset);

        if (normalized.isCursorMode()) {
            Optional<DecodedCursor> decoded = pageCursorService.decodeCursorIfPresent(normalized.cursor());
            if (decoded.isEmpty()) {
                return buildResult(filtered, 0, pageSize, normalized, filtered.size());
            }
            DecodedCursor cursor = decoded.get();
            long cursorScore = extractLongKey(cursor, "score");
            long cursorId = extractLongKey(cursor, "id");

            int startIdx = 0;
            for (int i = 0; i < filtered.size(); i++) {
                DemoItem item = filtered.get(i);
                int cmp = Long.compare(item.score(), cursorScore);
                if (cmp < 0) {
                    startIdx = i;
                    break;
                } else if (cmp == 0) {
                    if (item.id() > cursorId) {
                        startIdx = i;
                        break;
                    }
                }
            }
            filtered = filtered.subList(startIdx, filtered.size());
            return buildResult(filtered, 0, pageSize, normalized, filtered.size());
        } else {
            int page = normalized.page() != null ? normalized.page() : 0;
            int offset = page * pageSize;
            return buildResult(filtered, offset, pageSize, normalized, filtered.size());
        }
    }

    private Long extractLongKey(DecodedCursor cursor, String keyName) {
        for (SortKeyValue kv : cursor.sortKeyValues()) {
            if (keyName.equals(kv.name())) {
                if (kv.value() instanceof Long l) {
                    return l;
                }
            }
        }
        throw new PageCursorException("INVALID_CURSOR", "Missing or invalid sort key: " + keyName);
    }

    private PageResult<DemoItem> buildResult(
            List<DemoItem> source,
            int offset,
            int pageSize,
            PageRequest request,
            int totalFiltered
    ) {
        if (offset >= source.size()) {
            Long total = Boolean.TRUE.equals(request.includeTotal()) ? (long) totalFiltered : null;
            return new PageResult<>(
                    List.of(),
                    null,
                    total,
                    request.isOffsetMode() ? (request.page() != null ? request.page() : 0) : null,
                    pageSize
            );
        }

        int end = Math.min(offset + pageSize + 1, source.size());
        List<DemoItem> window = source.subList(offset, end);
        boolean hasMore = window.size() > pageSize;

        List<DemoItem> items = hasMore ? window.subList(0, pageSize) : new ArrayList<>(window);

        String nextCursor = null;
        if (hasMore && !items.isEmpty()) {
            DemoItem lastItem = items.get(items.size() - 1);
            List<SortKeyValue> sortKeys = List.of(
                    new SortKeyValue("score", lastItem.score()),
                    new SortKeyValue("id", lastItem.id())
            );
            nextCursor = pageCursorService.encodeCursor(sortKeys);
        }

        Long total = Boolean.TRUE.equals(request.includeTotal()) ? (long) totalFiltered : null;

        return new PageResult<>(
                items,
                nextCursor,
                total,
                request.isOffsetMode() ? (request.page() != null ? request.page() : 0) : null,
                pageSize
        );
    }
}
