package com.gtw.example.agent.chat.runtime;

import com.gtw.example.agent.chat.model.AgentResponse;
import com.gtw.example.agent.chat.model.AgentSession;
import com.gtw.example.agent.chat.model.PendingConfirmation;
import com.gtw.example.agent.chat.tool.ToolExecutor;
import com.gtw.example.agent.chat.tool.ToolRegistry;
import com.gtw.example.agent.config.AiProperties;
import com.gtw.example.agent.permission.PermissionDecision;
import com.gtw.example.agent.permission.PermissionEvaluation;
import com.gtw.example.agent.prompt.PromptBuilder;
import com.gtw.example.agent.prompt.PromptContext;
import com.gtw.example.agent.tool.ToolResult;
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
    private final PendingConfirmationStore pendingConfirmationStore;

    public AgentRuntimeService(
            ChatModel chatModel,
            AiProperties aiProperties,
            ToolExecutor toolExecutor,
            ToolRegistry toolRegistry,
            PromptBuilder promptBuilder,
            PendingConfirmationStore pendingConfirmationStore
    ) {
        this.chatModel = chatModel;
        this.aiProperties = aiProperties;
        this.toolExecutor = toolExecutor;
        this.toolRegistry = toolRegistry;
        this.promptBuilder = promptBuilder;
        this.pendingConfirmationStore = pendingConfirmationStore;
    }

    /**
     * 负责模型调用、消息组装，决定什么时候执行工具
     */
    public AgentResponse run(String userMessage, String requestSessionId, String confirmationId, Boolean approved) {
        if (confirmationId != null && !confirmationId.isBlank()) {
            return handleConfirmation(confirmationId, approved);
        }

        Path workingDirectory = Path.of(aiProperties.workingDirectory());
        String sessionId = requestSessionId != null && !requestSessionId.isBlank()
                ? requestSessionId
                : UUID.randomUUID().toString();
        // Prompt 不是一整块硬编码文本,而是可组合的 Section 系统
        String systemPrompt = promptBuilder.buildSystemPrompt(new PromptContext(
                workingDirectory,
                sessionId,
                userMessage
        ));
        AgentSession session = AgentSession.start(sessionId, workingDirectory, systemPrompt, userMessage);
        return continueAgentLoop(session);
    }

    /**
     * 基于session可恢复的推理循环
     */
    private AgentResponse continueAgentLoop(AgentSession session) {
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
                return AgentResponse.completed(session.sessionId(), aiMessage.text());
            }

            for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
                PermissionEvaluation evaluation = toolExecutor.evaluatePermission(request);
                // 权限判断必须发生在真实执行之前，而且要在 Runtime 主链路里
                if (evaluation.decision() == PermissionDecision.ASK) {
                    return createAwaitingConfirmation(session, request, evaluation, aiMessage.text());
                }
                if (evaluation.decision() == PermissionDecision.DENY) {
                    return AgentResponse.completed(session.sessionId(), "权限拒绝: " + evaluation.reason().message());
                }

                // 组织消息
                session.addMessage(ToolExecutionResultMessage.from(
                        request,
                        // 这里负责工具调用，怎么执行是在toolExecutor中
                        toolExecutor.serialize(toolExecutor.execute(request, session.toolContext()))
                ));
            }
        }

        return AgentResponse.completed(session.sessionId(), "工具调用轮数已达上限，已停止继续执行。请缩小问题范围，或检查是否存在循环调用。");
    }

    /**
     * 确认点本质上是“暂停会话”，不是“暂停一个工具调用”,记录会话可以下次恢复会话
     */
    private AgentResponse createAwaitingConfirmation(
            AgentSession session,
            ToolExecutionRequest request,
            PermissionEvaluation evaluation,
            String aiPlanText
    ) {
        String confirmationId = UUID.randomUUID().toString();
        pendingConfirmationStore.save(new PendingConfirmation(
                confirmationId,
                session.sessionId(),
                session,
                request,
                evaluation
        ));
        return AgentResponse.awaitingConfirmation(
                session.sessionId(),
                buildConfirmationAnswer(evaluation, aiPlanText),
                confirmationId,
                buildConfirmationMessage(evaluation)
        );
    }

    private AgentResponse handleConfirmation(String confirmationId, Boolean approved) {
        if (approved == null) {
            return AgentResponse.completed(null, "缺少 approved 参数。确认请求必须显式传 true 或 false。");
        }

        if (Boolean.FALSE.equals(approved)) {
            pendingConfirmationStore.remove(confirmationId);
            return AgentResponse.completed(null, "已取消待确认操作，本次不会执行文件修改。");
        }

        PendingConfirmation pendingConfirmation = pendingConfirmationStore.remove(confirmationId)
                .orElse(null);
        if (pendingConfirmation == null) {
            return AgentResponse.completed(null, "找不到对应的待确认操作，可能已执行、已取消或 confirmationId 无效。");
        }

        ToolResult toolResult = toolExecutor.executeApproved(
                pendingConfirmation.request(),
                pendingConfirmation.session().toolContext()
        );
        AgentSession session = pendingConfirmation.session();
        session.addMessage(ToolExecutionResultMessage.from(
                pendingConfirmation.request(),
                toolExecutor.serialize(toolResult)
        ));
        return continueAgentLoop(session);
    }

    private String buildConfirmationAnswer(PermissionEvaluation evaluation, String aiPlanText) {
        String normalizedPlan = aiPlanText == null ? "" : aiPlanText.trim();
        if (!normalizedPlan.isBlank()) {
            return """
                    %s

                    下面是系统确认信息:
                    工具: %s
                    参数摘要: %s
                    风险等级: %s
                    原因: %s
                    """.formatted(
                    normalizedPlan,
                    evaluation.toolName(),
                    evaluation.argumentSummary(),
                    evaluation.reason().riskLevel(),
                    evaluation.reason().message()
            ).trim();
        }

        return """
                我已经生成修改方案，但在真正执行前需要你确认。
                工具: %s
                参数摘要: %s
                风险等级: %s
                原因: %s
                """.formatted(
                evaluation.toolName(),
                evaluation.argumentSummary(),
                evaluation.reason().riskLevel(),
                evaluation.reason().message()
        ).trim();
    }

    private String buildConfirmationMessage(PermissionEvaluation evaluation) {
        return """
                Agent 想调用高风险工具: %s
                参数摘要: %s
                风险等级: %s
                原因: %s
                如需继续，请携带 confirmationId 并传 approved=true。
                """.formatted(
                evaluation.toolName(),
                evaluation.argumentSummary(),
                evaluation.reason().riskLevel(),
                evaluation.reason().message()
        ).trim();
    }
}
