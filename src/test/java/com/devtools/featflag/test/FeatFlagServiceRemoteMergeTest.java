package com.devtools.featflag.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.featflag.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

class FeatFlagServiceRemoteMergeTest {

    private MockRemoteFlagProvider mockRemote;
    private FeatFlagService service;
    private static final String NAMESPACE = "test";
    private static final String LOCAL_VERSION = "v1";
    private static final String REMOTE_VERSION = "v2";

    @BeforeEach
    void setUp() {
        mockRemote = new MockRemoteFlagProvider();
        service = new FeatFlagService(mockRemote);
    }

    @Test
    void testRemoteMergeUsesRemoteConfig() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("feature_X", new FlagConfig(
                "feature_X", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 0, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        Map<String, FlagConfig> remoteFlags = new HashMap<>();
        remoteFlags.put("feature_X", new FlagConfig(
                "feature_X", NAMESPACE, REMOTE_VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        mockRemote.setSnapshot(new FlagSnapshot(NAMESPACE, REMOTE_VERSION, remoteFlags));

        List<EvalItem> items = List.of(
                new EvalItem("feature_X", "user1", NAMESPACE, LOCAL_VERSION, REMOTE_VERSION)
        );
        EvalResult result = service.evaluate(items, true);

        assertTrue(result.allSuccess());
        EvalResultItem item = result.items().get(0);
        assertTrue(item.enabled());
        assertEquals("MERGED", item.source());
        assertEquals(REMOTE_VERSION, item.version());
    }

    @Test
    void testRemoteUnavailableMarksConflictWithLocalResult() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("feature_Y", new FlagConfig(
                "feature_Y", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        mockRemote.setThrowException(true);

        List<EvalItem> items = List.of(
                new EvalItem("feature_Y", "user1", NAMESPACE, LOCAL_VERSION, REMOTE_VERSION)
        );
        EvalResult result = service.evaluate(items, true);

        EvalResultItem item = result.items().get(0);
        assertTrue(item.hasConflict());
        assertTrue(item.remoteUnavailable());
        assertTrue(item.enabled());
        assertEquals("LOCAL", item.source());
    }

    @Test
    void testRemoteProviderNotAvailable() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("feature_Z", new FlagConfig(
                "feature_Z", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 0, null, null, null
        ));

        MockRemoteFlagProvider unavailableProvider = new MockRemoteFlagProvider(false);
        FeatFlagService serviceWithUnavailable = new FeatFlagService(unavailableProvider);
        serviceWithUnavailable.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        List<EvalItem> items = List.of(
                new EvalItem("feature_Z", "user1", NAMESPACE, LOCAL_VERSION, REMOTE_VERSION)
        );
        EvalResult result = serviceWithUnavailable.evaluate(items, true);

        EvalResultItem item = result.items().get(0);
        assertTrue(item.hasConflict());
        assertTrue(item.remoteUnavailable());
        assertFalse(item.enabled());
    }

    @Test
    void testFlagExistsLocallyButNotRemotely() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("local_only", new FlagConfig(
                "local_only", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        Map<String, FlagConfig> remoteFlags = new HashMap<>();
        mockRemote.setSnapshot(new FlagSnapshot(NAMESPACE, REMOTE_VERSION, remoteFlags));

        List<EvalItem> items = List.of(
                new EvalItem("local_only", "user1", NAMESPACE, LOCAL_VERSION, REMOTE_VERSION)
        );
        EvalResult result = service.evaluate(items, true);

        EvalResultItem item = result.items().get(0);
        assertTrue(item.hasConflict());
        assertEquals("VERSION_CONFLICT", item.errorCode());
        assertTrue(item.enabled());
        assertEquals("LOCAL", item.source());
    }

    @Test
    void testRemoteMergeDisabledUsesLocalOnly() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("feature_W", new FlagConfig(
                "feature_W", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 0, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        Map<String, FlagConfig> remoteFlags = new HashMap<>();
        remoteFlags.put("feature_W", new FlagConfig(
                "feature_W", NAMESPACE, REMOTE_VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        mockRemote.setSnapshot(new FlagSnapshot(NAMESPACE, REMOTE_VERSION, remoteFlags));

        List<EvalItem> items = List.of(
                new EvalItem("feature_W", "user1", NAMESPACE, LOCAL_VERSION, REMOTE_VERSION)
        );
        EvalResult result = service.evaluate(items, false);

        EvalResultItem item = result.items().get(0);
        assertFalse(item.enabled());
        assertEquals("LOCAL", item.source());
        assertEquals(LOCAL_VERSION, item.version());
    }

    @Test
    void testMixedResultsWithSuccessAndError() {
        Map<String, FlagConfig> localFlags = new HashMap<>();
        localFlags.put("good_flag", new FlagConfig(
                "good_flag", NAMESPACE, LOCAL_VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        service.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, LOCAL_VERSION, localFlags));

        List<EvalItem> items = List.of(
                new EvalItem("good_flag", "user1", NAMESPACE, LOCAL_VERSION, null),
                new EvalItem("bad_flag", "user1", NAMESPACE, LOCAL_VERSION, null)
        );
        EvalResult result = service.evaluate(items, false);

        assertFalse(result.allSuccess());
        assertEquals(1, result.successCount());
        assertEquals(1, result.errorCount());
    }

    static class MockRemoteFlagProvider implements RemoteFlagProvider {

        private final boolean available;
        private FlagSnapshot snapshot;
        private boolean throwException;

        public MockRemoteFlagProvider() {
            this(true);
        }

        public MockRemoteFlagProvider(boolean available) {
            this.available = available;
            this.throwException = false;
        }

        public void setSnapshot(FlagSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        public void setThrowException(boolean throwException) {
            this.throwException = throwException;
        }

        @Override
        public Optional<FlagSnapshot> fetchSnapshot(String namespace, String version) {
            if (throwException) {
                throw new RuntimeException("Remote fetch failed");
            }
            return Optional.ofNullable(snapshot);
        }

        @Override
        public boolean isAvailable() {
            return available;
        }
    }
}
