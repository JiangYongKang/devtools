package com.devtools.asyncapi.test;

import com.devtools.asyncapi.AsyncApiAnalysisResult;
import com.devtools.asyncapi.AsyncApiParserService;
import com.devtools.asyncapi.Conflict;
import com.devtools.asyncapi.Issue;
import com.devtools.asyncapi.SeverityLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AsyncApiParserServiceTest {

    private final AsyncApiParserService service = new AsyncApiParserService();

    @Test
    public void testMqttBindingSuccess() {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    description: Sensor data channel\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      bindings:\n" +
                "        mqtt:\n" +
                "          qos: '1'\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object\n" +
                "          properties:\n" +
                "            temperature:\n" +
                "              type: number";

        AsyncApiAnalysisResult result = service.analyze(yamlContent, "yaml");

        assertEquals("2.5.0", result.getAsyncapiVersion());
        assertEquals("Test API", result.getDocumentTitle());
        assertEquals("1.0.0", result.getDocumentVersion());
        assertEquals(1, result.getChannelCount());
        assertEquals(1, result.getOperationCount());
        assertEquals(1, result.getMessageCount());
        assertEquals(0, result.getUnresolvedRefCount());
        assertFalse(result.getChannelSummaries().isEmpty());
        assertTrue(result.getChannelSummaries().get(0).isHasAllSchemasResolved());
    }

    @Test
    public void testUnresolvedReference() {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          $ref: '#/components/schemas/NonExistentSchema'";

        AsyncApiAnalysisResult result = service.analyze(yamlContent, "yaml");

        assertEquals(1, result.getUnresolvedRefCount());
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "UNRESOLVED_REF".equals(i.getCode())));
    }

    @Test
    public void testOperationDirectionConflict() {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object\n" +
                "    subscribe:\n" +
                "      operationId: subscribeSensorData\n" +
                "      message:\n" +
                "        name: Command\n" +
                "        payload:\n" +
                "          type: object";

        AsyncApiAnalysisResult result = service.analyze(yamlContent, "yaml");

        assertTrue(result.getConflicts().stream()
                .anyMatch(c -> "OPERATION_DIRECTION_CONFLICT".equals(c.getConflictType())));
    }

    @Test
    public void testUnknownBinding() {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      bindings:\n" +
                "        someUnknownProtocol:\n" +
                "          someProperty: 'value'\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object";

        AsyncApiAnalysisResult result = service.analyze(yamlContent, "yaml");

        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "UNKNOWN_BINDING".equals(i.getCode())));
    }

    @Test
    public void testDuplicateMessageId() {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  channel1:\n" +
                "    publish:\n" +
                "      operationId: op1\n" +
                "      message:\n" +
                "        name: Message1\n" +
                "        messageId: 'DUPLICATE_ID'\n" +
                "        payload:\n" +
                "          type: object\n" +
                "  channel2:\n" +
                "    publish:\n" +
                "      operationId: op2\n" +
                "      message:\n" +
                "        name: Message2\n" +
                "        messageId: 'DUPLICATE_ID'\n" +
                "        payload:\n" +
                "          type: object";

        AsyncApiAnalysisResult result = service.analyze(yamlContent, "yaml");

        assertTrue(result.getConflicts().stream()
                .anyMatch(c -> "DUPLICATE_MESSAGE_ID".equals(c.getConflictType())));
        assertTrue(result.getIssues().stream()
                .anyMatch(i -> "DUPLICATE_MESSAGE_ID".equals(i.getCode())));
    }

    @Test
    public void testEmptyContent() {
        assertThrows(IllegalArgumentException.class, () -> {
            service.analyze("", "yaml");
        });
    }

    @Test
    public void testMissingAsyncapiVersion() {
        String yamlContent = "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels: {}";

        assertThrows(IllegalArgumentException.class, () -> {
            service.analyze(yamlContent, "yaml");
        });
    }
}
