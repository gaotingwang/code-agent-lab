package com.gtw.example.agent.chat;

import com.gtw.example.agent.config.AiProperties;
import com.gtw.example.agent.tool.AgentToolContext;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * 只负责主循环，管控流程：组织消息、调模型、判断是否继续、控制轮数
 */
@Service
public class AgentRuntimeService {

    private static final int MAX_TOOL_ROUNDS = 8;

    private static final String SYSTEM_PROMPT = """
            你是一个本地代码学习助手。
            当用户需要先了解项目结构、查找相关文件时，优先使用 listFiles 工具。
            当用户已经有关键词、类名、方法名、报错信息时，优先使用 searchCode 工具缩小范围。
            当用户要求读取、分析、解释某个本地文件时，优先使用 readFile 工具，不要假设文件内容。
            你应该优先遵循“先找文件或搜索代码，再读关键文件，最后分析”的顺序。
            在拿到工具结果后，再基于真实文件内容回答。
            """;

    private final ChatModel chatModel;
    private final AiProperties aiProperties;
    private final ToolExecutor toolExecutor;
    private final ToolRegistry toolRegistry;

    public AgentRuntimeService(
            ChatModel chatModel,
            AiProperties aiProperties,
            ToolExecutor toolExecutor,
            ToolRegistry toolRegistry
    ) {
        this.chatModel = chatModel;
        this.aiProperties = aiProperties;
        this.toolExecutor = toolExecutor;
        this.toolRegistry = toolRegistry;
    }

    /**
     * 负责模型调用、消息组装，决定什么时候执行工具
     */
    public String run(String userMessage) {
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        messages.add(SystemMessage.from(SYSTEM_PROMPT));
        messages.add(UserMessage.from(userMessage));
        AgentToolContext context = new AgentToolContext(Path.of(aiProperties.workingDirectory()), UUID.randomUUID().toString());

        // 控制对话轮数
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            // 模型调用
            ChatResponse response = chatModel.chat(ChatRequest.builder()
                    .messages(messages)
                    // 通过toolRegistry获取到已注册的所有工具
                    .toolSpecifications(toolRegistry.toolSpecifications())
                    .toolChoice(ToolChoice.AUTO)
                    .build());

            AiMessage aiMessage = response.aiMessage();
            messages.add(aiMessage);
            // 判断是否继续
            if (!aiMessage.hasToolExecutionRequests()) {
                return aiMessage.text();
            }

            for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
                // 组织消息
                messages.add(ToolExecutionResultMessage.from(
                        request,
                        // 这里负责工具调用，怎么执行是在toolExecutor中
                        toolExecutor.serialize(toolExecutor.execute(request, context))
                ));
            }
        }

        return "工具调用轮数已达上限，已停止继续执行。请缩小问题范围，或检查是否存在循环调用。";
    }
}
