package com.devtools.cfghot.test;

import static org.junit.jupiter.api.Assertions.*;

import com.devtools.cfghot.*;
import com.devtools.cfghot.fs.InMemoryFileSystem;
import com.devtools.cfghot.parser.JsonContentParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

class CfgHotServiceCoreTest {

    private CfgHotService service;
    private InMemoryFileSystem fs;
    private static final Path ROOT_PATH = Path.of("/test/config");
    private static final String ROOT_PATH_STR = "/test/config";
    private static final String VALID_JSON = "{\"key\":\"value\",\"number\":42}";
    private static final String INVALID_JSON = "{invalid json";
    private static final String EXTENSION_JSON = ".json";

    @BeforeEach
    void setUp() {
        fs = new InMemoryFileSystem();
        fs.createDirectory(ROOT_PATH);
        service = new CfgHotService(fs);
    }

    @AfterEach
    void tearDown() {
        if (service != null) {
            service.close();
        }
    }

    @Test
    void testRegisterSuccess() throws Exception {
        Path configFile = ROOT_PATH.resolve("app.json");
        fs.write(configFile, VALID_JSON.getBytes(StandardCharsets.UTF_8));

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<CfgHotEvent> eventRef = new AtomicReference<>();

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-reg-1",
                ROOT_PATH_STR,
                "app.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), CfgHotSnapshot -> CfgHotValidator.ValidationResult.ok());

        Thread.sleep(200);

        CfgHotSnapshot snapshot = service.getSnapshot("test-reg-1");
        assertNotNull(snapshot);
        assertTrue(snapshot.valid());
        assertEquals(1, snapshot.version());
        assertEquals("value", snapshot.parsedContent().get("key"));
        assertEquals(42, snapshot.parsedContent().get("number"));
    }

    @Test
    void testUpdateSuccess() throws Exception {
        Path configFile = ROOT_PATH.resolve("update.json");
        fs.write(configFile, "{\"version\":1}".getBytes(StandardCharsets.UTF_8));

        CountDownLatch loadedLatch = new CountDownLatch(1);
        CountDownLatch updateLatch = new CountDownLatch(1);
        AtomicReference<CfgHotEvent> lastEvent = new AtomicReference<>();

        CfgHotSubscriber subscriber = event -> {
            if (event.type() == CfgHotEvent.EventType.LOADED) {
                loadedLatch.countDown();
            } else if (event.type() == CfgHotEvent.EventType.UPDATED) {
                lastEvent.set(event);
                updateLatch.countDown();
            }
        };

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-update-1",
                ROOT_PATH_STR,
                "update.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok());
        service.subscribe("test-update-1", subscriber);

        assertTrue(loadedLatch.await(5, TimeUnit.SECONDS));

        Thread.sleep(100);

        CfgHotSnapshot initialSnapshot = service.getSnapshot("test-update-1");
        assertNotNull(initialSnapshot);
        assertEquals(1, initialSnapshot.version());
        assertEquals(1, initialSnapshot.parsedContent().get("version"));

        fs.write(configFile, "{\"version\":2,\"newField\":\"test\"}".getBytes(StandardCharsets.UTF_8));
        service.triggerFileChange("test-update-1");

        for (int i = 0; i < 50; i++) {
            CfgHotSnapshot snapshot = service.getSnapshot("test-update-1");
            if (snapshot != null && snapshot.version() == 2) {
                break;
            }
            Thread.sleep(100);
        }

        Thread.sleep(200);

        CfgHotSnapshot snapshot = service.getSnapshot("test-update-1");
        assertNotNull(snapshot);
        assertEquals(2, snapshot.version());
        assertEquals(2, snapshot.parsedContent().get("version"));
        assertEquals("test", snapshot.parsedContent().get("newField"));

        assertTrue(updateLatch.getCount() == 0 || lastEvent.get() != null,
                "Update event should have been received or snapshot updated");
    }

    @Test
    void testValidationFailedKeepsOldSnapshot() throws Exception {
        Path configFile = ROOT_PATH.resolve("validate.json");
        fs.write(configFile, "{\"valid\":true,\"mustExist\":\"initial\"}".getBytes(StandardCharsets.UTF_8));

        CountDownLatch loadedLatch = new CountDownLatch(1);
        CountDownLatch updateLatch = new CountDownLatch(1);
        CountDownLatch failedLatch = new CountDownLatch(1);
        AtomicReference<CfgHotEvent> failedEvent = new AtomicReference<>();

        CfgHotSubscriber subscriber = event -> {
            if (event.type() == CfgHotEvent.EventType.LOADED) {
                loadedLatch.countDown();
            } else if (event.type() == CfgHotEvent.EventType.UPDATED) {
                updateLatch.countDown();
            } else if (event.type() == CfgHotEvent.EventType.VALIDATION_FAILED) {
                failedEvent.set(event);
                failedLatch.countDown();
            }
        };

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-validate-1",
                ROOT_PATH_STR,
                "validate.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), snapshot -> {
            if (snapshot.parsedContent().containsKey("mustExist")) {
                return CfgHotValidator.ValidationResult.ok();
            }
            return CfgHotValidator.ValidationResult.fail("MISSING_FIELD", "Field 'mustExist' is required");
        });

        service.subscribe("test-validate-1", subscriber);

        assertTrue(loadedLatch.await(5, TimeUnit.SECONDS));

        Thread.sleep(100);

        CfgHotSnapshot initialSnapshot = service.getSnapshot("test-validate-1");
        assertNotNull(initialSnapshot);
        assertEquals("initial", initialSnapshot.parsedContent().get("mustExist"));
        assertEquals(1, initialSnapshot.version());

        fs.write(configFile, "{\"valid\":true,\"mustExist\":\"updated\"}".getBytes(StandardCharsets.UTF_8));
        service.triggerFileChange("test-validate-1");

        for (int i = 0; i < 50; i++) {
            CfgHotSnapshot snapshot = service.getSnapshot("test-validate-1");
            if (snapshot != null && snapshot.version() == 2) {
                break;
            }
            Thread.sleep(100);
        }

        Thread.sleep(200);

        CfgHotSnapshot snapshotV2 = service.getSnapshot("test-validate-1");
        assertNotNull(snapshotV2);
        assertEquals("updated", snapshotV2.parsedContent().get("mustExist"));
        assertEquals(2, snapshotV2.version());

        fs.write(configFile, "{\"valid\":false}".getBytes(StandardCharsets.UTF_8));
        service.triggerFileChange("test-validate-1");

        for (int i = 0; i < 50; i++) {
            if (failedLatch.getCount() == 0) {
                break;
            }
            Thread.sleep(100);
        }

        Thread.sleep(200);

        CfgHotEvent event = failedEvent.get();
        assertNotNull(event);
        assertEquals(CfgHotEvent.EventType.VALIDATION_FAILED, event.type());
        assertEquals("MISSING_FIELD", event.errorCode());

        CfgHotSnapshot currentSnapshot = service.getSnapshot("test-validate-1");
        assertNotNull(currentSnapshot);
        assertTrue(currentSnapshot.parsedContent().containsKey("mustExist"));
        assertEquals("updated", currentSnapshot.parsedContent().get("mustExist"));
        assertEquals(2, currentSnapshot.version());
    }

    @Test
    void testIllegalPathThrows() {
        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-illegal",
                ROOT_PATH_STR,
                "../secret/passwords.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        CfgHotException exception = assertThrows(CfgHotException.class, () ->
                service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok())
        );

        assertEquals("ILLEGAL_PATH", exception.getErrorCode());
    }

    @Test
    void testExtensionNotAllowedThrows() {
        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-extension",
                ROOT_PATH_STR,
                "secret.exe",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        CfgHotException exception = assertThrows(CfgHotException.class, () ->
                service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok())
        );

        assertEquals("EXTENSION_NOT_ALLOWED", exception.getErrorCode());
    }

    @Test
    void testDuplicateRegistrationThrows() throws Exception {
        Path configFile = ROOT_PATH.resolve("dup.json");
        fs.write(configFile, VALID_JSON.getBytes(StandardCharsets.UTF_8));

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-dup",
                ROOT_PATH_STR,
                "dup.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok());

        CfgHotException exception = assertThrows(CfgHotException.class, () ->
                service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok())
        );

        assertEquals("DUPLICATE_REGISTRATION", exception.getErrorCode());
    }

    @Test
    void testQueueOverflow() throws Exception {
        Path configFile = ROOT_PATH.resolve("overflow.json");
        fs.write(configFile, VALID_JSON.getBytes(StandardCharsets.UTF_8));

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-overflow",
                ROOT_PATH_STR,
                "overflow.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(5000),
                1024 * 1024,
                1,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok());

        assertTrue(service.triggerFileChange("test-overflow"));
        assertFalse(service.triggerFileChange("test-overflow"));
    }

    @Test
    void testRegistrationNotFoundThrows() {
        CfgHotException exception = assertThrows(CfgHotException.class, () ->
                service.getSnapshot("non-existent")
        );

        assertEquals("REGISTRATION_NOT_FOUND", exception.getErrorCode());
    }

    @Test
    void testUnsubscribe() throws Exception {
        Path configFile = ROOT_PATH.resolve("unsubscribe.json");
        fs.write(configFile, VALID_JSON.getBytes(StandardCharsets.UTF_8));

        CountDownLatch loadedLatch = new CountDownLatch(1);
        CountDownLatch updateLatch = new CountDownLatch(1);

        CfgHotSubscriber subscriber = event -> {
            if (event.type() == CfgHotEvent.EventType.LOADED) {
                loadedLatch.countDown();
            } else if (event.type() == CfgHotEvent.EventType.UPDATED) {
                updateLatch.countDown();
            }
        };

        CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                "test-unsubscribe-1",
                ROOT_PATH_STR,
                "unsubscribe.json",
                Set.of(EXTENSION_JSON),
                Duration.ofMillis(50),
                1024 * 1024,
                64,
                3,
                Duration.ofMillis(500)
        );

        service.register(config, new JsonContentParser(), snapshot -> CfgHotValidator.ValidationResult.ok());
        service.subscribe("test-unsubscribe-1", subscriber);

        assertTrue(loadedLatch.await(5, TimeUnit.SECONDS));

        Thread.sleep(100);

        service.unsubscribe("test-unsubscribe-1", subscriber);

        fs.write(configFile, "{\"updated\":true}".getBytes(StandardCharsets.UTF_8));
        service.triggerFileChange("test-unsubscribe-1");

        for (int i = 0; i < 20; i++) {
            if (updateLatch.getCount() == 0) {
                break;
            }
            Thread.sleep(100);
        }

        boolean receivedUpdate = updateLatch.getCount() == 0;
        assertFalse(receivedUpdate, "Subscriber should not receive events after unsubscribe");
    }

    @Test
    void testUnsubscribeWithNullDoesNotThrow() {
        assertDoesNotThrow(() -> service.unsubscribe(null, null));
        assertDoesNotThrow(() -> service.unsubscribe("any-id", null));
        assertDoesNotThrow(() -> service.unsubscribe(null, event -> {}));
    }
}
