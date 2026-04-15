package com.gtw.example.agent.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.ModelProvider;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ChatRequestParameters;
import dev.langchain4j.model.chat.request.json.JsonAnyOfSchema;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonReferenceSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.TokenUsage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 兼容某些 OpenAI 兼容层把文本和 tool_calls 拆到多个 choices 的情况。
 */
public class MultiChoiceCompatibleChatModel implements ChatModel {

    private static final Logger log = LoggerFactory.getLogger(MultiChoiceCompatibleChatModel.class);

    private final HttpClient httpClient;
    private final URI chatCompletionsUri;
    private final String apiKey;
    private final ObjectMapper objectMapper;
    private final ChatRequestParameters defaultRequestParameters;
    private final List<ChatModelListener> listeners;
    private final Boolean logRequests;
    private final Boolean logResponses;
    private final Map<String, String> customHeaders;
    private final Map<String, Object> customParameters;
    private final int maxRetries;

    private MultiChoiceCompatibleChatModel(Builder builder) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(builder.timeout != null ? builder.timeout : Duration.ofSeconds(15))
                .build();
        this.chatCompletionsUri = URI.create(stripTrailingSlash(builder.baseUrl) + "/chat/completions");
        this.apiKey = builder.apiKey;
        this.objectMapper = builder.objectMapper;
        this.defaultRequestParameters = ChatRequestParameters.builder()
                .modelName(builder.modelName)
                .temperature(builder.temperature)
                .maxOutputTokens(builder.maxTokens)
                .build();
        this.listeners = builder.listeners == null ? List.of() : List.copyOf(builder.listeners);
        this.logRequests = builder.logRequests;
        this.logResponses = builder.logResponses;
        this.customHeaders = builder.customHeaders == null ? Map.of() : Map.copyOf(builder.customHeaders);
        this.customParameters = builder.customParameters == null ? Map.of() : Map.copyOf(builder.customParameters);
        this.maxRetries = builder.maxRetries == null ? 0 : Math.max(0, builder.maxRetries);
    }

    @Override
    public ChatResponse doChat(ChatRequest chatRequest) {
        Map<String, Object> requestBody = new LinkedHashMap<String, Object>();
        ChatRequestParameters parameters = chatRequest.parameters();

        requestBody.put("model", parameters.modelName());
        requestBody.put("messages", toOpenAiMessages(chatRequest.messages()));
        requestBody.put("stream", false);
        requestBody.put("n", 1);

        if (parameters.temperature() != null) {
            requestBody.put("temperature", parameters.temperature());
        }
        if (parameters.maxOutputTokens() != null) {
            requestBody.put("max_tokens", parameters.maxOutputTokens());
        }
        if (parameters.toolSpecifications() != null && !parameters.toolSpecifications().isEmpty()) {
            requestBody.put("tools", toOpenAiTools(parameters.toolSpecifications()));
        }
        if (parameters.toolChoice() != null) {
            requestBody.put("tool_choice", parameters.toolChoice().name().toLowerCase());
        }
        if (!customParameters.isEmpty()) {
            requestBody.putAll(customParameters);
        }

        try {
            String body = objectMapper.writeValueAsString(requestBody);
            HttpRequest httpRequest = buildHttpRequest(body);
            IOException lastException = null;
            for (int attempt = 0; attempt <= maxRetries; attempt++) {
                try {
                    logHttpRequest(body, httpRequest);
                    HttpResponse<String> httpResponse = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
                    logHttpResponse(httpResponse);
                    if (httpResponse.statusCode() < 200 || httpResponse.statusCode() >= 300) {
                        throw new IllegalStateException("模型调用失败，HTTP " + httpResponse.statusCode()
                                + ", url=" + chatCompletionsUri + ", body=" + httpResponse.body());
                    }

                    JsonNode root = objectMapper.readTree(httpResponse.body());
                    if (root == null) {
                        throw new IllegalStateException("模型返回为空，无法继续处理。");
                    }
                    return toChatResponse(root);
                } catch (IOException exception) {
                    lastException = exception;
                    if (attempt >= maxRetries) {
                        break;
                    }
                    log.warn("调用模型接口失败，准备重试。attempt={}/{}, url={}, reason={}",
                            attempt + 1, maxRetries + 1, chatCompletionsUri, exception.getMessage());
                }
            }
            throw new IllegalStateException("调用模型接口失败，无法读写请求或响应。", lastException);
        } catch (IOException exception) {
            throw new IllegalStateException("调用模型接口失败，无法读写请求或响应。", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("调用模型接口时线程被中断。", exception);
        }
    }

    @Override
    public ChatRequestParameters defaultRequestParameters() {
        return defaultRequestParameters;
    }

    @Override
    public List<ChatModelListener> listeners() {
        return listeners;
    }

    @Override
    public ModelProvider provider() {
        return ModelProvider.OPEN_AI;
    }

    private ChatResponse toChatResponse(JsonNode root) {
        JsonNode choicesNode = root.path("choices");
        if (!choicesNode.isArray() || choicesNode.isEmpty()) {
            throw new IllegalStateException("模型响应缺少 choices: " + root);
        }

        List<ChoicePayload> choicePayloads = new ArrayList<ChoicePayload>();
        FinishReason finishReason = FinishReason.OTHER;

        for (JsonNode choiceNode : choicesNode) {
            int index = intOrDefault(choiceNode.get("index"), Integer.MAX_VALUE);
            JsonNode messageNode = choiceNode.path("message");
            String content = textOrNull(messageNode.get("content"));
            List<ToolExecutionRequest> toolRequests = extractToolRequests(messageNode.get("tool_calls"));
            choicePayloads.add(new ChoicePayload(index, content, toolRequests));

            FinishReason mappedFinishReason = mapFinishReason(textOrNull(choiceNode.get("finish_reason")));
            if (finishReason == FinishReason.OTHER || mappedFinishReason == FinishReason.TOOL_EXECUTION) {
                finishReason = mappedFinishReason;
            }
        }

        choicePayloads.sort(Comparator.comparingInt(ChoicePayload::index));

        List<String> textParts = collectMergedText(choicePayloads);
        List<ToolExecutionRequest> toolRequests = collectMergedToolRequests(choicePayloads);
        if (!toolRequests.isEmpty()) {
            finishReason = FinishReason.TOOL_EXECUTION;
        }

        String mergedText = textParts.isEmpty() ? null : String.join("\n\n", textParts);
        AiMessage aiMessage = AiMessage.builder()
                .text(mergedText)
                .toolExecutionRequests(toolRequests)
                .build();

        JsonNode usageNode = root.path("usage");
        TokenUsage tokenUsage = null;
        if (!usageNode.isMissingNode()) {
            tokenUsage = new TokenUsage(
                    intOrNull(usageNode.get("prompt_tokens")),
                    intOrNull(usageNode.get("completion_tokens")),
                    intOrNull(usageNode.get("total_tokens"))
            );
        }

        return ChatResponse.builder()
                .id(textOrNull(root.get("id")))
                .modelName(textOrNull(root.get("model")))
                .aiMessage(aiMessage)
                .tokenUsage(tokenUsage)
                .finishReason(finishReason)
                .build();
    }

    private HttpRequest buildHttpRequest(String body) {
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(chatCompletionsUri)
                .header("Authorization", "Bearer " + apiKey)
                .header("User-Agent", "langchain4j-openai")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        for (Map.Entry<String, String> entry : customHeaders.entrySet()) {
            requestBuilder.header(entry.getKey(), entry.getValue());
        }
        return requestBuilder.build();
    }

    private List<Map<String, Object>> toOpenAiMessages(List<ChatMessage> messages) {
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (ChatMessage message : messages) {
            result.add(toOpenAiMessage(message));
        }
        return result;
    }

    private Map<String, Object> toOpenAiMessage(ChatMessage message) {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        if (message instanceof SystemMessage systemMessage) {
            payload.put("role", "system");
            payload.put("content", systemMessage.text());
            return payload;
        }
        if (message instanceof UserMessage userMessage) {
            payload.put("role", "user");
            payload.put("content", userMessage.hasSingleText()
                    ? userMessage.singleText()
                    : safeJson(userMessage.contents()));
            return payload;
        }
        if (message instanceof AiMessage aiMessage) {
            payload.put("role", "assistant");
            if (aiMessage.text() != null) {
                payload.put("content", aiMessage.text());
            }
            if (aiMessage.hasToolExecutionRequests()) {
                payload.put("tool_calls", aiMessage.toolExecutionRequests().stream()
                        .map(this::toOpenAiToolCall)
                        .toList());
            }
            return payload;
        }
        if (message instanceof ToolExecutionResultMessage toolMessage) {
            payload.put("role", "tool");
            payload.put("tool_call_id", toolMessage.id());
            payload.put("content", toolMessage.text());
            return payload;
        }
        throw new IllegalArgumentException("当前适配器暂不支持消息类型: " + message.type());
    }

    private Map<String, Object> toOpenAiToolCall(ToolExecutionRequest request) {
        Map<String, Object> toolCall = new LinkedHashMap<String, Object>();
        toolCall.put("id", request.id());
        toolCall.put("type", "function");

        Map<String, Object> function = new LinkedHashMap<String, Object>();
        function.put("name", request.name());
        function.put("arguments", request.arguments());
        toolCall.put("function", function);
        return toolCall;
    }

    private List<Map<String, Object>> toOpenAiTools(List<ToolSpecification> toolSpecifications) {
        List<Map<String, Object>> tools = new ArrayList<Map<String, Object>>();
        for (ToolSpecification toolSpecification : toolSpecifications) {
            Map<String, Object> tool = new LinkedHashMap<String, Object>();
            tool.put("type", "function");

            Map<String, Object> function = new LinkedHashMap<String, Object>();
            function.put("name", toolSpecification.name());
            function.put("description", toolSpecification.description());
            function.put("parameters", toOpenAiSchema(toolSpecification.parameters()));
            tool.put("function", function);
            tools.add(tool);
        }
        return tools;
    }

    private List<ToolExecutionRequest> extractToolRequests(JsonNode toolCallsNode) {
        List<ToolExecutionRequest> toolRequests = new ArrayList<ToolExecutionRequest>();
        if (toolCallsNode == null || !toolCallsNode.isArray()) {
            return toolRequests;
        }
        for (JsonNode toolCallNode : toolCallsNode) {
            toolRequests.add(ToolExecutionRequest.builder()
                    .id(textOrNull(toolCallNode.get("id")))
                    .name(textOrNull(toolCallNode.path("function").get("name")))
                    .arguments(textOrNull(toolCallNode.path("function").get("arguments")))
                    .build());
        }
        return toolRequests;
    }

    private List<String> collectMergedText(List<ChoicePayload> choicePayloads) {
        LinkedHashSet<String> textParts = new LinkedHashSet<String>();
        for (ChoicePayload payload : choicePayloads) {
            if (payload.content() != null && !payload.content().isBlank()) {
                textParts.add(payload.content().trim());
            }
        }
        return new ArrayList<String>(textParts);
    }

    private List<ToolExecutionRequest> collectMergedToolRequests(List<ChoicePayload> choicePayloads) {
        LinkedHashMap<String, ToolExecutionRequest> merged = new LinkedHashMap<String, ToolExecutionRequest>();
        for (ChoicePayload payload : choicePayloads) {
            for (ToolExecutionRequest toolRequest : payload.toolRequests()) {
                merged.putIfAbsent(toolRequestKey(toolRequest), toolRequest);
            }
        }
        return new ArrayList<ToolExecutionRequest>(merged.values());
    }

    private String toolRequestKey(ToolExecutionRequest request) {
        return Objects.toString(request.id(), "") + "|"
                + Objects.toString(request.name(), "") + "|"
                + Objects.toString(request.arguments(), "");
    }

    private Map<String, Object> toOpenAiSchema(JsonObjectSchema schema) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("type", "object");
        putIfPresent(result, "description", schema.description());

        Map<String, Object> properties = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, JsonSchemaElement> entry : schema.properties().entrySet()) {
            properties.put(entry.getKey(), toOpenAiSchemaElement(entry.getValue()));
        }
        result.put("properties", properties);

        if (schema.required() != null && !schema.required().isEmpty()) {
            result.put("required", schema.required());
        }
        if (schema.additionalProperties() != null) {
            result.put("additionalProperties", schema.additionalProperties());
        }
        if (schema.definitions() != null && !schema.definitions().isEmpty()) {
            Map<String, Object> definitions = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, JsonSchemaElement> entry : schema.definitions().entrySet()) {
                definitions.put(entry.getKey(), toOpenAiSchemaElement(entry.getValue()));
            }
            result.put("$defs", definitions);
        }
        return result;
    }

    private Map<String, Object> toOpenAiSchemaElement(JsonSchemaElement element) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();

        if (element instanceof JsonObjectSchema objectSchema) {
            return toOpenAiSchema(objectSchema);
        }
        if (element instanceof JsonStringSchema stringSchema) {
            result.put("type", "string");
            putIfPresent(result, "description", stringSchema.description());
            return result;
        }
        if (element instanceof JsonIntegerSchema integerSchema) {
            result.put("type", "integer");
            putIfPresent(result, "description", integerSchema.description());
            return result;
        }
        if (element instanceof JsonNumberSchema numberSchema) {
            result.put("type", "number");
            putIfPresent(result, "description", numberSchema.description());
            return result;
        }
        if (element instanceof JsonBooleanSchema booleanSchema) {
            result.put("type", "boolean");
            putIfPresent(result, "description", booleanSchema.description());
            return result;
        }
        if (element instanceof JsonArraySchema arraySchema) {
            result.put("type", "array");
            putIfPresent(result, "description", arraySchema.description());
            result.put("items", toOpenAiSchemaElement(arraySchema.items()));
            return result;
        }
        if (element instanceof JsonEnumSchema enumSchema) {
            result.put("type", "string");
            putIfPresent(result, "description", enumSchema.description());
            result.put("enum", enumSchema.enumValues());
            return result;
        }
        if (element instanceof JsonReferenceSchema referenceSchema) {
            result.put("$ref", referenceSchema.reference());
            return result;
        }
        if (element instanceof JsonAnyOfSchema anyOfSchema) {
            putIfPresent(result, "description", anyOfSchema.description());
            result.put("anyOf", anyOfSchema.anyOf().stream()
                    .map(this::toOpenAiSchemaElement)
                    .toList());
            return result;
        }

        throw new IllegalArgumentException("当前适配器暂不支持的 schema 类型: " + element.getClass().getName());
    }

    private FinishReason mapFinishReason(String finishReason) {
        if (finishReason == null || finishReason.isBlank()) {
            return FinishReason.OTHER;
        }
        return switch (finishReason) {
            case "stop" -> FinishReason.STOP;
            case "length" -> FinishReason.LENGTH;
            case "tool_calls", "function_call" -> FinishReason.TOOL_EXECUTION;
            case "content_filter" -> FinishReason.CONTENT_FILTER;
            default -> FinishReason.OTHER;
        };
    }

    private String safeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            return String.valueOf(value);
        }
    }

    private String textOrNull(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String text = node.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private Integer intOrNull(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        return node.asInt();
    }

    private int intOrDefault(JsonNode node, int defaultValue) {
        if (node == null || node.isNull()) {
            return defaultValue;
        }
        return node.asInt(defaultValue);
    }

    private void putIfPresent(Map<String, Object> target, String key, String value) {
        if (value != null && !value.isBlank()) {
            target.put(key, value);
        }
    }

    private void logHttpRequest(String body, HttpRequest request) {
        if (!Boolean.TRUE.equals(logRequests)) {
            return;
        }
        log.info("""
                HTTP request:
                - method: POST
                - url: {}
                - headers: {}
                - body: {}
                """.trim(), chatCompletionsUri, sanitizeRequestHeaders(request), body);
    }

    private void logHttpResponse(HttpResponse<String> response) {
        if (!Boolean.TRUE.equals(logResponses)) {
            return;
        }
        log.info("""
                HTTP response:
                - status code: {}
                - headers: {}
                - body: {}
                """.trim(), response.statusCode(), response.headers().map(), response.body());
    }

    private String stripTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl 不能为空");
        }
        if (baseUrl.endsWith("/")) {
            return baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl;
    }

    private Map<String, List<String>> sanitizeRequestHeaders(HttpRequest request) {
        Map<String, List<String>> sanitized = new LinkedHashMap<String, List<String>>();
        request.headers().map().forEach((key, value) -> {
            if ("authorization".equalsIgnoreCase(key)) {
                sanitized.put(key, List.of("Beare..."));
            } else {
                sanitized.put(key, value);
            }
        });
        return sanitized;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {

        private String baseUrl;
        private String apiKey;
        private String modelName;
        private Double temperature;
        private Integer maxTokens;
        private Duration timeout;
        private Boolean logRequests;
        private Boolean logResponses;
        private ObjectMapper objectMapper;
        private List<ChatModelListener> listeners = Collections.emptyList();
        private Map<String, String> customHeaders = Collections.emptyMap();
        private Map<String, Object> customParameters = Collections.emptyMap();
        private Integer maxRetries;

        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        public Builder apiKey(String apiKey) {
            this.apiKey = apiKey;
            return this;
        }

        public Builder modelName(String modelName) {
            this.modelName = modelName;
            return this;
        }

        public Builder temperature(Double temperature) {
            this.temperature = temperature;
            return this;
        }

        public Builder maxTokens(Integer maxTokens) {
            this.maxTokens = maxTokens;
            return this;
        }

        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        public Builder logRequests(Boolean logRequests) {
            this.logRequests = logRequests;
            return this;
        }

        public Builder logResponses(Boolean logResponses) {
            this.logResponses = logResponses;
            return this;
        }

        public Builder objectMapper(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
            return this;
        }

        public Builder listeners(ChatModelListener... listeners) {
            this.listeners = List.of(listeners);
            return this;
        }

        public Builder listeners(List<ChatModelListener> listeners) {
            this.listeners = listeners;
            return this;
        }

        public Builder customHeaders(Map<String, String> customHeaders) {
            this.customHeaders = customHeaders;
            return this;
        }

        public Builder customParameters(Map<String, Object> customParameters) {
            this.customParameters = customParameters;
            return this;
        }

        public Builder maxRetries(Integer maxRetries) {
            this.maxRetries = maxRetries;
            return this;
        }

        public MultiChoiceCompatibleChatModel build() {
            if (baseUrl == null || baseUrl.isBlank()) {
                throw new IllegalArgumentException("baseUrl 不能为空");
            }
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalArgumentException("apiKey 不能为空");
            }
            if (modelName == null || modelName.isBlank()) {
                throw new IllegalArgumentException("modelName 不能为空");
            }
            if (objectMapper == null) {
                throw new IllegalArgumentException("objectMapper 不能为空");
            }
            return new MultiChoiceCompatibleChatModel(this);
        }
    }

    private record ChoicePayload(
            int index,
            String content,
            List<ToolExecutionRequest> toolRequests
    ) {
    }
}
