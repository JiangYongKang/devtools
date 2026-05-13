package com.devtools.pagecursor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public class PageCursorService {

    private final CursorCodec cursorCodec;

    public PageCursorService(CursorCodec cursorCodec) {
        this.cursorCodec = cursorCodec;
    }

    public PageCursorService(byte[] signatureSalt) {
        this.cursorCodec = new CursorCodec(signatureSalt);
    }

    public PageCursorService() {
        this(new CursorCodec(new byte[]{0x42, 0x2A, 0x10}));
    }

    public Optional<DecodedCursor> decodeCursorIfPresent(String cursorString) {
        return cursorCodec.decode(cursorString);
    }

    public String encodeCursor(List<SortKeyValue> sortKeyValues) {
        return cursorCodec.encode(sortKeyValues);
    }

    public PageRequest normalizeAndValidate(PageRequest request) {
        if (request == null) {
            return new PageRequest(0, CursorCodec.DEFAULT_PAGE_SIZE, null, false);
        }
        int page = request.page() != null ? request.page() : 0;
        int size = request.normalizedSize();
        return new PageRequest(
                request.isCursorMode() ? null : page,
                size,
                request.cursor(),
                Boolean.TRUE.equals(request.includeTotal())
        );
    }

    public static List<SortKeyValue> extractSortKeyFromItem(Object item, List<String> sortKeyNames, Function<Object, Object> resolver) {
        List<SortKeyValue> keys = new ArrayList<>();
        for (String name : sortKeyNames) {
            keys.add(new SortKeyValue(name, resolver.apply(item)));
        }
        return keys;
    }
}
