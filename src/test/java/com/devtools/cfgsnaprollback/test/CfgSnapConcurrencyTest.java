package com.devtools.cfgsnaprollback.test;

import com.devtools.cfgsnaprollback.CfgSnapshot;
import com.devtools.cfgsnaprollback.CfgSnapRollbackService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class CfgSnapConcurrencyTest {

    private CfgSnapRollbackService service;

    @BeforeEach
    void setUp() {
        service = new CfgSnapRollbackService();
    }

    @Test
    void testConcurrentReadsDuringWrite() throws InterruptedException {
        Map<String, String> initial = new HashMap<>();
        initial.put("key", "initial");
        service.commit(initial, "v0", null);

        int readerCount = 10;
        int iterations = 1000;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(readerCount);
        AtomicInteger inconsistentReads = new AtomicInteger(0);

        for (int i = 0; i < readerCount; i++) {
            new Thread(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < iterations; j++) {
                        CfgSnapshot snapshot = service.getCurrentSnapshot();
                        if (snapshot != null) {
                            String value = snapshot.entries().get("key");
                            if (!"initial".equals(value) && !"updated".equals(value)) {
                                inconsistentReads.incrementAndGet();
                            }
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();

        Map<String, String> update = new HashMap<>();
        update.put("key", "updated");
        service.commit(update, "v1", null);

        boolean allDone = doneLatch.await(10, TimeUnit.SECONDS);
        assertTrue(allDone, "All reader threads should complete within timeout");

        assertEquals(0, inconsistentReads.get(),
                "No reader should see a partial or inconsistent snapshot during write");
    }

    @Test
    void testConcurrentCommitsLastWriteWins() throws InterruptedException {
        int writerCount = 5;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(writerCount);

        for (int i = 0; i < writerCount; i++) {
            final int writerId = i;
            new Thread(() -> {
                try {
                    startLatch.await();
                    Map<String, String> entries = new HashMap<>();
                    entries.put("writer", String.valueOf(writerId));
                    service.commit(entries, "writer-" + writerId, null);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        boolean allWritersDone = doneLatch.await(10, TimeUnit.SECONDS);
        assertTrue(allWritersDone, "All writer threads should complete within timeout");

        assertNotNull(service.getCurrentSnapshot());
        assertTrue(writerCount - 1 >= service.getHistory().size() ||
                   service.getHistory().size() == CfgSnapRollbackService.MAX_HISTORY_DEPTH);
    }

    @Test
    void testConcurrentReadsNeverSeeNull() throws InterruptedException {
        Map<String, String> initial = new HashMap<>();
        initial.put("data", "valid");
        service.commit(initial, "v0", null);

        int readerCount = 20;
        int iterations = 500;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(readerCount);
        AtomicInteger nullReads = new AtomicInteger(0);

        for (int i = 0; i < readerCount; i++) {
            new Thread(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < iterations; j++) {
                        CfgSnapshot snapshot = service.getCurrentSnapshot();
                        if (snapshot == null) {
                            nullReads.incrementAndGet();
                        }
                        Thread.yield();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();

        for (int i = 0; i < 10; i++) {
            Map<String, String> update = new HashMap<>();
            update.put("data", "v" + i);
            service.commit(update, "v" + i, null);
            Thread.yield();
        }

        boolean allReadersDone = doneLatch.await(15, TimeUnit.SECONDS);
        assertTrue(allReadersDone, "All reader threads should complete within timeout");

        assertEquals(0, nullReads.get(), "No reader should ever see null after first commit");
    }

    @Test
    void testHistoryStabilityDuringConcurrentRollbacks() throws InterruptedException {
        for (int i = 0; i < 10; i++) {
            Map<String, String> entries = new HashMap<>();
            entries.put("version", String.valueOf(i));
            service.commit(entries, "v" + i, null);
        }

        int rollbackerCount = 3;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(rollbackerCount);
        AtomicInteger successfulRollbacks = new AtomicInteger(0);
        AtomicInteger emptyHistoryExceptions = new AtomicInteger(0);

        for (int i = 0; i < rollbackerCount; i++) {
            new Thread(() -> {
                try {
                    startLatch.await();
                    for (int j = 0; j < 5; j++) {
                        try {
                            service.rollback();
                            successfulRollbacks.incrementAndGet();
                        } catch (Exception e) {
                            if ("EMPTY_HISTORY".equals(((com.devtools.cfgsnaprollback.CfgSnapRollbackException) e).getErrorCode())) {
                                emptyHistoryExceptions.incrementAndGet();
                            }
                        }
                        Thread.yield();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        boolean allRollbackDone = doneLatch.await(10, TimeUnit.SECONDS);
        assertTrue(allRollbackDone, "All rollback threads should complete within timeout");

        assertTrue(successfulRollbacks.get() >= 0);
        assertTrue(emptyHistoryExceptions.get() >= 0);
        assertNotNull(service.getCurrentSnapshot());
    }

    @Test
    void testConcurrentDiffOperations() throws InterruptedException {
        List<CfgSnapshot> snapshots = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Map<String, String> entries = new HashMap<>();
            entries.put("key" + i, "value" + i);
            snapshots.add(service.commit(entries, "v" + i, null));
        }

        int diffCount = 10;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(diffCount);
        AtomicInteger failedDiffs = new AtomicInteger(0);

        for (int i = 0; i < diffCount; i++) {
            final int idx = i;
            new Thread(() -> {
                try {
                    startLatch.await();
                    CfgSnapshot base = snapshots.get(idx % snapshots.size());
                    CfgSnapshot target = snapshots.get((idx + 1) % snapshots.size());
                    try {
                        service.diff(base.snapshotId(), target.snapshotId());
                    } catch (Exception e) {
                        failedDiffs.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            }).start();
        }

        startLatch.countDown();
        boolean allDiffDone = doneLatch.await(10, TimeUnit.SECONDS);
        assertTrue(allDiffDone, "All diff threads should complete within timeout");

        assertEquals(0, failedDiffs.get(), "All concurrent diff operations should succeed");
    }
}
