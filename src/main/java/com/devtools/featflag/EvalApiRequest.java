package com.devtools.featflag;

import java.util.List;

public record EvalApiRequest(
        String namespace,
        String localVersion,
        String remoteVersion,
        Boolean allowRemoteMerge,
        List<EvalApiItem> items
) {
    public record EvalApiItem(
            String flagKey,
            String hashKey
    ) {}

    public List<EvalItem> toServiceItems() {
        if (items == null) {
            return List.of();
        }
        return items.stream()
                .map(item -> new EvalItem(
                        item.flagKey(),
                        item.hashKey(),
                        namespace(),
                        localVersion(),
                        remoteVersion()
                ))
                .toList();
    }
}
