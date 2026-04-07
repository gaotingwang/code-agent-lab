package com.gtw.example.agent.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gtw.example.agent.config.AiProperties;
import com.gtw.example.agent.tool.AgentToolContext;
import com.gtw.example.agent.tool.ReadFileTool;
import com.gtw.example.agent.tool.ToolResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class SimpleChatService {

    private static final String SYSTEM_PROMPT = """
            你是一个本地代码学习助手。
            当用户要求读取、分析、解释某个本地文件时，优先使用 readFile 工具，不要假设文件内容。
            在拿到工具结果后，再基于真实文件内容回答。
            """;

    private final ChatModel chatModel;
    private final StreamingChatModel streamingChatModel;
    private final ReadFileTool readFileTool;
    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;
    private final List<ToolSpecification> toolSpecifications;

    public SimpleChatService(
            ChatModel chatModel,
            StreamingChatModel streamingChatModel,
            ReadFileTool readFileTool,
            ObjectMapper objectMapper,
            AiProperties aiProperties
    ) {
        this.chatModel = chatModel;
        this.streamingChatModel = streamingChatModel;
        this.readFileTool = readFileTool;
        this.objectMapper = objectMapper;
        this.aiProperties = aiProperties;
        this.toolSpecifications = ToolSpecifications.toolSpecificationsFrom(readFileTool);
    }

    public String chat(String userMessage) {
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        messages.add(SystemMessage.from(SYSTEM_PROMPT));
        messages.add(UserMessage.from(userMessage));

        ChatResponse initialResponse = chatModel.chat(ChatRequest.builder()
                .messages(messages)
                .toolSpecifications(toolSpecifications)
                .toolChoice(ToolChoice.AUTO)
                .build());

        AiMessage aiMessage = initialResponse.aiMessage();
        if (!aiMessage.hasToolExecutionRequests()) {
            return aiMessage.text();
        }

        messages.add(aiMessage);
        AgentToolContext context = new AgentToolContext(Path.of(aiProperties.workingDirectory()), UUID.randomUUID().toString());
        // 从ai回复的消息中解析出调用工具的请求
        for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
            ToolResult toolResult = executeTool(request, context);
            // 工具执行结果序列化json字符串，放入消息中
            messages.add(ToolExecutionResultMessage.from(request, toToolResultText(toolResult)));
        }

        ChatResponse finalResponse = chatModel.chat(ChatRequest.builder()
                .messages(messages)
                .toolSpecifications(toolSpecifications)
                .toolChoice(ToolChoice.AUTO)
                .build());
        return finalResponse.aiMessage().text();
    }

    public Flux<String> streamChat(String userMessage) {
        return Flux.create(sink -> streamingChatModel.chat(userMessage, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                sink.next(partialResponse);
            }

            @Override
            public void onCompleteResponse(ChatResponse chatResponse) {
                sink.complete();
            }

            @Override
            public void onError(Throwable error) {
                sink.error(error);
            }
        }));
    }

    /**
     * 由自己控制工具真实的执行
     */
    private ToolResult executeTool(ToolExecutionRequest request, AgentToolContext context) {
        if (!"readFile".equals(request.name())) {
            return ToolResult.failure("未知工具", "当前只支持 readFile 工具，收到: " + request.name());
        }
        String path = extractPath(request.arguments());
        // 触发真实工具执行
        return readFileTool.execute(path, context);
    }

    private String extractPath(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode pathNode = root.get("path");
            if (pathNode == null || pathNode.isNull() || pathNode.asText().isBlank()) {
                throw new IllegalArgumentException("工具参数里缺少 path");
            }
            return pathNode.asText();
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("无法解析工具参数: " + arguments, exception);
        }
    }

    private String toToolResultText(ToolResult toolResult) {
        try {
            return objectMapper.writeValueAsString(toolResult);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法序列化工具结果", exception);
        }
    }
}
