package com.gtw.example.agent.chat;

import com.gtw.example.agent.config.AiProperties;
import com.gtw.example.agent.prompt.PromptBuilder;
import com.gtw.example.agent.prompt.PromptContext;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * 只负责主循环，管控流程：组织消息、调模型、判断是否继续、控制轮数
 */
@Service
public class AgentRuntimeService {

    private static final int MAX_TOOL_ROUNDS = 8;

    private final ChatModel chatModel;
    private final AiProperties aiProperties;
    private final ToolExecutor toolExecutor;
    private final ToolRegistry toolRegistry;
    private final PromptBuilder promptBuilder;

    public AgentRuntimeService(
            ChatModel chatModel,
            AiProperties aiProperties,
            ToolExecutor toolExecutor,
            ToolRegistry toolRegistry,
            PromptBuilder promptBuilder
    ) {
        this.chatModel = chatModel;
        this.aiProperties = aiProperties;
        this.toolExecutor = toolExecutor;
        this.toolRegistry = toolRegistry;
        this.promptBuilder = promptBuilder;
    }

    /**
     * 负责模型调用、消息组装，决定什么时候执行工具
     */
    public String run(String userMessage) {
        Path workingDirectory = Path.of(aiProperties.workingDirectory());
        String sessionId = UUID.randomUUID().toString();
        // Prompt 不是一整块硬编码文本,而是可组合的 Section 系统
        String systemPrompt = promptBuilder.buildSystemPrompt(new PromptContext(
                workingDirectory,
                sessionId,
                userMessage
        ));
        AgentSession session = AgentSession.start(sessionId, workingDirectory, systemPrompt, userMessage);

        // 控制对话轮数
        for (int round = 0; round < MAX_TOOL_ROUNDS; round++) {
            // 模型调用
            ChatResponse response = chatModel.chat(ChatRequest.builder()
                    .messages(session.messages())
                    // 通过toolRegistry获取到已注册的所有工具
                    .toolSpecifications(toolRegistry.toolSpecifications())
                    .toolChoice(ToolChoice.AUTO)
                    .build());

            AiMessage aiMessage = response.aiMessage();
            session.addMessage(aiMessage);
            // 判断是否继续
            if (!aiMessage.hasToolExecutionRequests()) {
                return aiMessage.text();
            }

            for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
                // 组织消息
                session.addMessage(ToolExecutionResultMessage.from(
                        request,
                        // 这里负责工具调用，怎么执行是在toolExecutor中
                        toolExecutor.serialize(toolExecutor.execute(request, session.toolContext()))
                ));
            }
        }

        return "工具调用轮数已达上限，已停止继续执行。请缩小问题范围，或检查是否存在循环调用。";
    }
}
