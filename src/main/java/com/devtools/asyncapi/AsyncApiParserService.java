package com.devtools.asyncapi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

@Service
public class AsyncApiParserService {

    public static final int MAX_CHANNELS = 100;
    public static final int MAX_MESSAGES_PER_CHANNEL = 50;
    public static final int MAX_REF_DEPTH = 20;
    public static final int MAX_BATCH_SIZE = 50;
    public static final int MAX_CONTENT_LENGTH = 1024 * 1024;

    private final ObjectMapper jsonMapper = new ObjectMapper();
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    public AsyncApiAnalysisResult analyze(String content, String format) {
        if (content == null || content.isEmpty()) {
            throw new IllegalArgumentException("Content cannot be empty");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("Content exceeds maximum length of " + MAX_CONTENT_LENGTH);
        }

        JsonNode rootNode = parseContent(content, format);
        return analyzeNode(rootNode);
    }

    private JsonNode parseContent(String content, String format) {
        try {
            if ("yaml".equalsIgnoreCase(format) || "yml".equalsIgnoreCase(format)) {
                return yamlMapper.readTree(content);
            } else {
                return jsonMapper.readTree(content);
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse content: " + e.getMessage());
        }
    }

    private AsyncApiAnalysisResult analyzeNode(JsonNode rootNode) {
        String asyncapiVersion = rootNode.path("asyncapi").asText();
        if (asyncapiVersion.isEmpty()) {
            throw new IllegalArgumentException("Missing asyncapi version field");
        }

        JsonNode infoNode = rootNode.path("info");
        String title = infoNode.path("title").asText();
        String version = infoNode.path("version").asText();

        AsyncApiDocument document = new AsyncApiDocument.Builder()
                .asyncapi(asyncapiVersion)
                .title(title)
                .version(version)
                .build();

        List<Channel> channels = new ArrayList<>();
        List<Conflict> conflicts = new ArrayList<>();
        List<Issue> issues = new ArrayList<>();
        Set<String> seenMessageIds = new HashSet<>();
        int unresolvedRefCount = 0;
        int maxRefDepthFound = 0;

        JsonNode channelsNode = rootNode.path("channels");
        if (channelsNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> channelFields = channelsNode.fields();
            int channelCount = 0;
            boolean truncated = false;

            while (channelFields.hasNext()) {
                if (channelCount >= MAX_CHANNELS) {
                    truncated = true;
                    break;
                }

                Map.Entry<String, JsonNode> channelEntry = channelFields.next();
                String channelAddress = channelEntry.getKey();
                JsonNode channelNode = channelEntry.getValue();

                Channel channel = parseChannel(channelAddress, channelNode, rootNode, issues, seenMessageIds, 0);
                channels.add(channel);

                for (Message msg : channel.getMessages()) {
                    if (msg.getPayload() != null && !msg.getPayload().isResolved()) {
                        unresolvedRefCount++;
                    }
                    if (msg.getPayload() != null && msg.getPayload().getDepth() > maxRefDepthFound) {
                        maxRefDepthFound = msg.getPayload().getDepth();
                    }
                }

                for (Operation op : channel.getOperations()) {
                    for (Message msg : op.getMessages()) {
                        if (msg.getPayload() != null && !msg.getPayload().isResolved()) {
                            unresolvedRefCount++;
                        }
                        if (msg.getPayload() != null && msg.getPayload().getDepth() > maxRefDepthFound) {
                            maxRefDepthFound = msg.getPayload().getDepth();
                        }
                    }
                }

                channelCount++;
            }

            detectChannelConflicts(channels, conflicts);
            detectOperationConflicts(channels, conflicts);
            detectMessageIdConflicts(seenMessageIds, conflicts, issues);

            if (truncated) {
                issues.add(new Issue(
                        SeverityLevel.WARNING,
                        "CHANNELS_TRUNCATED",
                        "Channel list truncated due to exceeding maximum limit",
                        "channels",
                        "Maximum " + MAX_CHANNELS + " channels are supported"
                ));
            }
        }

        List<ChannelSummary> summaries = generateChannelSummaries(channels);

        int operationCount = channels.stream()
                .mapToInt(c -> c.getOperations().size())
                .sum();
        int messageCount = channels.stream()
                .mapToInt(c -> c.getMessages().size())
                .sum();
        messageCount += channels.stream()
                .flatMap(c -> c.getOperations().stream())
                .mapToInt(o -> o.getMessages().size())
                .sum();

        return new AsyncApiAnalysisResult.Builder()
                .asyncapiVersion(asyncapiVersion)
                .documentTitle(title)
                .documentVersion(version)
                .channelCount(channels.size())
                .operationCount(operationCount)
                .messageCount(messageCount)
                .unresolvedRefCount(unresolvedRefCount)
                .maxRefDepth(maxRefDepthFound)
                .channelSummaries(summaries)
                .conflicts(conflicts)
                .issues(issues)
                .truncated(false)
                .build();
    }

    private Channel parseChannel(String address, JsonNode channelNode, JsonNode rootNode,
                                  List<Issue> issues, Set<String> seenMessageIds, int refDepth) {
        if (refDepth > MAX_REF_DEPTH) {
            issues.add(new Issue(
                    SeverityLevel.CRITICAL,
                    "REF_DEPTH_EXCEEDED",
                    "Reference depth exceeds maximum limit for channel: " + address,
                    address,
                    "Check for circular references or reduce nesting"
            ));
            return new Channel.Builder().address(address).build();
        }

        String title = channelNode.path("title").asText();
        String summary = channelNode.path("summary").asText();
        String description = channelNode.path("description").asText();

        Channel.Builder channelBuilder = new Channel.Builder()
                .address(address)
                .title(title)
                .summary(summary)
                .description(description);

        List<Binding> bindings = parseBindings(channelNode.path("bindings"), issues, address);
        for (Binding binding : bindings) {
            channelBuilder.addBinding(binding);
        }

        JsonNode messagesNode = channelNode.path("messages");
        if (messagesNode.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> messageFields = messagesNode.fields();
            int messageCount = 0;
            while (messageFields.hasNext() && messageCount < MAX_MESSAGES_PER_CHANNEL) {
                Map.Entry<String, JsonNode> messageEntry = messageFields.next();
                String messageName = messageEntry.getKey();
                JsonNode messageNode = messageEntry.getValue();
                Message message = parseMessage(messageName, messageNode, rootNode, issues, refDepth + 1, seenMessageIds);
                channelBuilder.addMessage(message);
                messageCount++;
            }
        }

        if (channelNode.has("publish")) {
            Operation publishOp = parseOperation("publish", channelNode.path("publish"), rootNode, issues, refDepth + 1, seenMessageIds);
            channelBuilder.addOperation(publishOp);
        }
        if (channelNode.has("subscribe")) {
            Operation subscribeOp = parseOperation("subscribe", channelNode.path("subscribe"), rootNode, issues, refDepth + 1, seenMessageIds);
            channelBuilder.addOperation(subscribeOp);
        }

        return channelBuilder.build();
    }

    private Operation parseOperation(String direction, JsonNode opNode, JsonNode rootNode,
                                     List<Issue> issues, int refDepth, Set<String> seenMessageIds) {
        String operationId = opNode.path("operationId").asText();
        String summary = opNode.path("summary").asText();
        String description = opNode.path("description").asText();

        Operation.Builder opBuilder = new Operation.Builder()
                .operationId(operationId)
                .direction(OperationDirection.fromString(direction))
                .summary(summary)
                .description(description);

        List<Binding> bindings = parseBindings(opNode.path("bindings"), issues, "operation:" + operationId);
        for (Binding binding : bindings) {
            opBuilder.addBinding(binding);
        }

        JsonNode messageNode = opNode.path("message");
        if (!messageNode.isMissingNode()) {
            Message message = parseMessage("operation-message", messageNode, rootNode, issues, refDepth + 1, seenMessageIds);
            opBuilder.addMessage(message);
        }

        return opBuilder.build();
    }

    private Message parseMessage(String name, JsonNode msgNode, JsonNode rootNode,
                                 List<Issue> issues, int refDepth, Set<String> seenMessageIds) {
        if (refDepth > MAX_REF_DEPTH) {
            issues.add(new Issue(
                    SeverityLevel.CRITICAL,
                    "REF_DEPTH_EXCEEDED",
                    "Reference depth exceeds maximum limit for message: " + name,
                    name,
                    "Check for circular references or reduce nesting"
            ));
            return new Message.Builder().name(name).build();
        }

        String messageId = msgNode.path("messageId").asText();
        String title = msgNode.path("title").asText();
        String summary = msgNode.path("summary").asText();
        String contentType = msgNode.path("contentType").asText();

        if (!messageId.isEmpty()) {
            if (seenMessageIds.contains(messageId)) {
                issues.add(new Issue(
                        SeverityLevel.HIGH,
                        "DUPLICATE_MESSAGE_ID",
                        "Duplicate messageId detected: " + messageId,
                        name,
                        "Ensure messageId is unique across the document"
                ));
            } else {
                seenMessageIds.add(messageId);
            }
        }

        Message.Builder msgBuilder = new Message.Builder()
                .name(name)
                .messageId(messageId)
                .title(title)
                .summary(summary)
                .contentType(contentType);

        SchemaRef payloadRef = parseSchemaRef(msgNode.path("payload"), rootNode, issues, "payload:" + name, refDepth + 1);
        if (payloadRef != null) {
            msgBuilder.payload(payloadRef);
        }

        SchemaRef headersRef = parseSchemaRef(msgNode.path("headers"), rootNode, issues, "headers:" + name, refDepth + 1);
        if (headersRef != null) {
            msgBuilder.headers(headersRef);
        }

        List<Binding> bindings = parseBindings(msgNode.path("bindings"), issues, "message:" + name);
        for (Binding binding : bindings) {
            msgBuilder.addBinding(binding);
        }

        return msgBuilder.build();
    }

    private SchemaRef parseSchemaRef(JsonNode schemaNode, JsonNode rootNode, List<Issue> issues,
                                     String location, int refDepth) {
        if (schemaNode.isMissingNode()) {
            return null;
        }

        if (schemaNode.has("$ref")) {
            String ref = schemaNode.get("$ref").asText();
            JsonNode resolvedNode = resolveRef(ref, rootNode, issues, location, refDepth + 1);
            if (resolvedNode != null) {
                String schemaType = resolvedNode.path("type").asText();
                return new SchemaRef(ref, true, refDepth + 1, schemaType);
            } else {
                issues.add(new Issue(
                        SeverityLevel.HIGH,
                        "UNRESOLVED_REF",
                        "Failed to resolve reference: " + ref,
                        location,
                        "Ensure the reference path is valid"
                ));
                return new SchemaRef(ref, false, refDepth + 1, null);
            }
        }

        String schemaType = schemaNode.path("type").asText();
        return new SchemaRef(null, true, refDepth, schemaType);
    }

    private JsonNode resolveRef(String ref, JsonNode rootNode, List<Issue> issues,
                                 String location, int refDepth) {
        if (refDepth > MAX_REF_DEPTH) {
            issues.add(new Issue(
                    SeverityLevel.CRITICAL,
                    "CIRCULAR_REF_DETECTED",
                    "Circular reference detected or depth exceeded: " + ref,
                    location,
                    "Check for circular references"
            ));
            return null;
        }

        if (!ref.startsWith("#/")) {
            return null;
        }

        String[] parts = ref.substring(2).split("/");
        JsonNode current = rootNode;
        for (String part : parts) {
            if (current == null) {
                return null;
            }
            String decodedPart = part.replace("~1", "/").replace("~0", "~");
            current = current.path(decodedPart);
        }

        if (current == null || current.isMissingNode()) {
            return null;
        }

        if (current.has("$ref")) {
            return resolveRef(current.get("$ref").asText(), rootNode, issues, location, refDepth + 1);
        }

        return current;
    }

    private List<Binding> parseBindings(JsonNode bindingsNode, List<Issue> issues, String location) {
        List<Binding> bindings = new ArrayList<>();
        if (bindingsNode.isMissingNode() || !bindingsNode.isObject()) {
            return bindings;
        }

        Iterator<Map.Entry<String, JsonNode>> bindingFields = bindingsNode.fields();
        while (bindingFields.hasNext()) {
            Map.Entry<String, JsonNode> bindingEntry = bindingFields.next();
            String bindingTypeStr = bindingEntry.getKey();
            BindingType bindingType = BindingType.fromString(bindingTypeStr);

            Map<String, Object> properties = new HashMap<>();
            JsonNode bindingProps = bindingEntry.getValue();
            if (bindingProps.isObject()) {
                Iterator<String> propNames = bindingProps.fieldNames();
                while (propNames.hasNext()) {
                    String propName = propNames.next();
                    properties.put(propName, bindingProps.path(propName).asText());
                }
            }

            bindings.add(new Binding(bindingType, properties));

            if (bindingType == BindingType.UNKNOWN) {
                issues.add(new Issue(
                        SeverityLevel.INFO,
                        "UNKNOWN_BINDING",
                        "Unknown binding type: " + bindingTypeStr,
                        location,
                        "Binding is not modeled but will be included in summary"
                ));
            }
        }

        return bindings;
    }

    private void detectChannelConflicts(List<Channel> channels, List<Conflict> conflicts) {
        Map<String, List<Channel>> addressMap = new HashMap<>();
        for (Channel channel : channels) {
            String normalized = normalizeAddress(channel.getAddress());
            addressMap.computeIfAbsent(normalized, k -> new ArrayList<>()).add(channel);
        }

        for (Map.Entry<String, List<Channel>> entry : addressMap.entrySet()) {
            if (entry.getValue().size() > 1) {
                conflicts.add(new Conflict(
                        "CHANNEL_NAMING_CONFLICT",
                        SeverityLevel.HIGH,
                        entry.getKey(),
                        "Multiple channels resolve to the same normalized address",
                        "Count: " + entry.getValue().size()
                ));
            }
        }
    }

    private void detectOperationConflicts(List<Channel> channels, List<Conflict> conflicts) {
        for (Channel channel : channels) {
            boolean hasPublish = false;
            boolean hasSubscribe = false;
            for (Operation op : channel.getOperations()) {
                if (op.getDirection() == OperationDirection.PUBLISH) hasPublish = true;
                if (op.getDirection() == OperationDirection.SUBSCRIBE) hasSubscribe = true;
            }
            if (hasPublish && hasSubscribe) {
                conflicts.add(new Conflict(
                        "OPERATION_DIRECTION_CONFLICT",
                        SeverityLevel.MEDIUM,
                        channel.getAddress(),
                        "Channel has both publish and subscribe operations",
                        "Review if bidirectional communication is intended"
                ));
            }
        }
    }

    private void detectMessageIdConflicts(Set<String> seenMessageIds, List<Conflict> conflicts, List<Issue> issues) {
        for (Issue issue : issues) {
            if ("DUPLICATE_MESSAGE_ID".equals(issue.getCode())) {
                conflicts.add(new Conflict(
                        "DUPLICATE_MESSAGE_ID",
                        SeverityLevel.HIGH,
                        issue.getLocation(),
                        issue.getMessage(),
                        issue.getSuggestion()
                ));
            }
        }
    }

    private String normalizeAddress(String address) {
        if (address == null) return "";
        return address.toLowerCase().trim();
    }

    private List<ChannelSummary> generateChannelSummaries(List<Channel> channels) {
        List<ChannelSummary> summaries = new ArrayList<>();
        for (Channel channel : channels) {
            ChannelSummary.Builder builder = new ChannelSummary.Builder()
                    .address(channel.getAddress())
                    .hasTemplateParameters(channel.hasTemplateParameters())
                    .title(channel.getTitle())
                    .summary(channel.getSummary());

            for (Operation op : channel.getOperations()) {
                builder.addOperation(op.getDirection().name() + ":" + op.getOperationId());
            }

            for (Message msg : channel.getMessages()) {
                builder.addMessageName(msg.getName());
            }
            for (Operation op : channel.getOperations()) {
                for (Message msg : op.getMessages()) {
                    builder.addMessageName(msg.getName());
                }
            }

            String qos = null;
            String partitionKey = null;
            for (Binding binding : channel.getBindings()) {
                builder.addBindingType(binding.getType().name());
                if (binding.getQos() != null) qos = binding.getQos();
                if (binding.getPartitionKey() != null) partitionKey = binding.getPartitionKey();
            }
            for (Operation op : channel.getOperations()) {
                for (Binding binding : op.getBindings()) {
                    if (binding.getQos() != null) qos = binding.getQos();
                    if (binding.getPartitionKey() != null) partitionKey = binding.getPartitionKey();
                }
            }
            for (Message msg : channel.getMessages()) {
                for (Binding binding : msg.getBindings()) {
                    if (binding.getQos() != null) qos = binding.getQos();
                    if (binding.getPartitionKey() != null) partitionKey = binding.getPartitionKey();
                }
            }
            for (Operation op : channel.getOperations()) {
                for (Message msg : op.getMessages()) {
                    for (Binding binding : msg.getBindings()) {
                        if (binding.getQos() != null) qos = binding.getQos();
                        if (binding.getPartitionKey() != null) partitionKey = binding.getPartitionKey();
                    }
                }
            }

            builder.qos(qos);
            builder.partitionKey(partitionKey);

            boolean allResolved = true;
            int totalSchemas = 0;
            int resolvedSchemas = 0;
            for (Message msg : channel.getMessages()) {
                if (msg.getPayload() != null) {
                    totalSchemas++;
                    if (msg.getPayload().isResolved()) resolvedSchemas++;
                    else allResolved = false;
                }
                if (msg.getHeaders() != null) {
                    totalSchemas++;
                    if (msg.getHeaders().isResolved()) resolvedSchemas++;
                    else allResolved = false;
                }
            }
            for (Operation op : channel.getOperations()) {
                for (Message msg : op.getMessages()) {
                    if (msg.getPayload() != null) {
                        totalSchemas++;
                        if (msg.getPayload().isResolved()) resolvedSchemas++;
                        else allResolved = false;
                    }
                    if (msg.getHeaders() != null) {
                        totalSchemas++;
                        if (msg.getHeaders().isResolved()) resolvedSchemas++;
                        else allResolved = false;
                    }
                }
            }

            builder.hasAllSchemasResolved(allResolved);
            builder.schemaConfidence(totalSchemas > 0 ? (double) resolvedSchemas / totalSchemas : 1.0);

            summaries.add(builder.build());
        }
        return summaries;
    }
}
