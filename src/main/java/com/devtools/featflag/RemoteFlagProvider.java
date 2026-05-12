package com.devtools.featflag;

import java.util.Optional;

public interface RemoteFlagProvider {

    Optional<FlagSnapshot> fetchSnapshot(String namespace, String version);

    boolean isAvailable();
}
