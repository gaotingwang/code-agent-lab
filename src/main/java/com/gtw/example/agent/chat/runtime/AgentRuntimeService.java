package com.gtw.example.agent.chat.runtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gtw.example.agent.chat.model.AgentResponse;
import com.gtw.example.agent.chat.model.AgentSession;
import com.gtw.example.agent.chat.model.AgentTaskStateSnapshot;
import com.gtw.example.agent.chat.model.PendingConfirmation;
import com.gtw.example.agent.chat.tool.ToolExecutor;
import com.gtw.example.agent.chat.tool.ToolRegistry;
import com.gtw.example.agent.config.AiProperties;
import com.gtw.example.agent.permission.PermissionDecision;
import com.gtw.example.agent.permission.PermissionEvaluation;
import com.gtw.example.agent.prompt.PromptBuilder;
import com.gtw.example.agent.prompt.PromptContext;
import com.gtw.example.agent.prompt.PromptTaskState;
import com.gtw.example.agent.tool.ToolResult;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ToolChoice;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.nio.file.Path;
import java.util.List;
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
    private final AgentSessionStore agentSessionStore;
    private final PendingConfirmationStore pendingConfirmationStore;
    private final ObjectMapper objectMapper;

    public AgentRuntimeService(
            ChatModel chatModel,
            AiProperties aiProperties,
            ToolExecutor toolExecutor,
            ToolRegistry toolRegistry,
            PromptBuilder promptBuilder,
            AgentSessionStore agentSessionStore,
            PendingConfirmationStore pendingConfirmationStore,
            ObjectMapper objectMapper
    ) {
        this.chatModel = chatModel;
        this.aiProperties = aiProperties;
        this.toolExecutor = toolExecutor;
        this.toolRegistry = toolRegistry;
        this.promptBuilder = promptBuilder;
        this.agentSessionStore = agentSessionStore;
        this.pendingConfirmationStore = pendingConfirmationStore;
        this.objectMapper = objectMapper;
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
        // 解决的是“任务做了一半，下轮还能接着做”这个问题，而不是“长期记住用户偏好”
        AgentSession session = agentSessionStore.find(sessionId)
                .map(existingSession -> {
                    existingSession.addUserMessage(userMessage);
                    return existingSession;
                })
                .orElseGet(() -> {
                    // Prompt 不是一整块硬编码文本,而是可组合的 Section 系统
                    String systemPrompt = promptBuilder.buildSystemPrompt(new PromptContext(
                            workingDirectory,
                            sessionId,
                            userMessage,
                            PromptTaskState.empty()
                    ));
                    return AgentSession.start(sessionId, workingDirectory, systemPrompt, userMessage);
                });
        agentSessionStore.save(session);
        return continueAgentLoop(session);
    }

    /**
     * 基于session可恢复的推理循环
     */
    private AgentResponse continueAgentLoop(AgentSession session) {
        // 每次进入主循环前，都基于当前会话状态重建动态 prompt。
        // 这样模型看到的不只是历史 messages，还能显式看到当前任务目标、已读文件、已改文件和待确认动作。
        refreshSystemPrompt(session);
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
            agentSessionStore.save(session);
            // 判断是否继续
            if (!aiMessage.hasToolExecutionRequests()) {
                return AgentResponse.completed(session.sessionId(), aiMessage.text(), snapshotOf(session));
            }

            for (ToolExecutionRequest request : aiMessage.toolExecutionRequests()) {
                PermissionEvaluation evaluation = toolExecutor.evaluatePermission(request);
                // 权限判断必须发生在真实执行之前，而且要在 Runtime 主链路里
                if (evaluation.decision() == PermissionDecision.ASK) {
                    return createAwaitingConfirmation(session, request, evaluation, aiMessage.text());
                }
                if (evaluation.decision() == PermissionDecision.DENY) {
                    return AgentResponse.completed(
                            session.sessionId(),
                            "权限拒绝: " + evaluation.reason().message(),
                            snapshotOf(session)
                    );
                }

                // 组织消息
                ToolResult toolResult = toolExecutor.execute(request, session.toolContext());
                session.addMessage(ToolExecutionResultMessage.from(
                        request,
                        // 这里负责工具调用，怎么执行是在toolExecutor中
                        toolExecutor.serialize(toolResult)
                ));
                updateTaskState(session, request, toolResult);
                agentSessionStore.save(session);
            }
        }

        return AgentResponse.completed(
                session.sessionId(),
                "工具调用轮数已达上限，已停止继续执行。请缩小问题范围，或检查是否存在循环调用。",
                snapshotOf(session)
        );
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
        // PendingConfirmationStore 仍然有独立价值：
        // 确认回调是通过 confirmationId 进入的，运行时需要先根据 confirmationId 找到待确认动作。
        pendingConfirmationStore.save(new PendingConfirmation(
                confirmationId,
                session.sessionId(),
                session,
                request,
                evaluation
        ));
        // 同时把待确认动作摘要写入 session 的任务状态。
        // 这样下一轮恢复会话时，模型不仅能从运行时找到待确认动作，也能在动态 prompt 中看到“当前任务卡在确认点”。
        session.updatePendingActionSummary(buildPendingActionSummary(evaluation));
        agentSessionStore.save(session);

        return AgentResponse.awaitingConfirmation(
                session.sessionId(),
                buildConfirmationAnswer(evaluation, aiPlanText),
                confirmationId,
                buildConfirmationMessage(evaluation),
                snapshotOf(session)
        );
    }

    private AgentResponse handleConfirmation(String confirmationId, Boolean approved) {
        if (approved == null) {
            return AgentResponse.completed(null, "缺少 approved 参数。确认请求必须显式传 true 或 false。");
        }

        if (Boolean.FALSE.equals(approved)) {
            PendingConfirmation cancelledConfirmation = pendingConfirmationStore.remove(confirmationId).orElse(null);
            if (cancelledConfirmation != null) {
                // 用户取消后，清空会话里的待确认动作摘要，避免后续 prompt 继续把任务描述成“卡在确认中”。
                cancelledConfirmation.session().clearPendingActionSummary();
                agentSessionStore.save(cancelledConfirmation.session());
                return AgentResponse.completed(
                        cancelledConfirmation.session().sessionId(),
                        "已取消待确认操作，本次不会执行文件修改。",
                        snapshotOf(cancelledConfirmation.session())
                );
            }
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
        // 用户确认后，先清空待确认动作摘要，再继续执行工具并恢复主循环。
        session.clearPendingActionSummary();
        session.addMessage(ToolExecutionResultMessage.from(
                pendingConfirmation.request(),
                toolExecutor.serialize(toolResult)
        ));
        updateTaskState(session, pendingConfirmation.request(), toolResult);
        agentSessionStore.save(session);
        return continueAgentLoop(session);
    }

    private void updateTaskState(AgentSession session, ToolExecutionRequest request, ToolResult toolResult) {
        if (toolResult == null || !toolResult.ok()) {
            return;
        }

        String path = extractPath(request.arguments());
        if (path == null || path.isBlank()) {
            return;
        }

        switch (request.name()) {
            case "readFile" -> session.recordReadFile(path);
            case "editFile" -> session.recordModifiedFile(path);
            default -> {
                // 阶段 8 第一版只先记录最关键的读/写文件状态
            }
        }
    }

    private String extractPath(String arguments) {
        try {
            JsonNode root = objectMapper.readTree(arguments);
            JsonNode pathNode = root.get("path");
            if (pathNode == null || pathNode.isNull()) {
                return null;
            }
            return pathNode.asText();
        } catch (JsonProcessingException exception) {
            return null;
        }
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

    private void refreshSystemPrompt(AgentSession session) {
        String currentUserGoal = session.taskState().currentGoal();
        String systemPrompt = promptBuilder.buildSystemPrompt(new PromptContext(
                session.toolContext().workingDirectory(),
                session.sessionId(),
                currentUserGoal,
                new PromptTaskState(
                        session.taskState().currentGoal(),
                        List.copyOf(session.taskState().readFiles()),
                        List.copyOf(session.taskState().modifiedFiles()),
                        session.taskState().pendingActionSummary()
                )
        ));
        session.replaceSystemPrompt(systemPrompt);
    }

    private String buildPendingActionSummary(PermissionEvaluation evaluation) {
        return "工具=" + evaluation.toolName()
                + ", 参数=" + evaluation.argumentSummary()
                + ", 风险=" + evaluation.reason().riskLevel();
    }

    private AgentTaskStateSnapshot snapshotOf(AgentSession session) {
        return AgentTaskStateSnapshot.from(session.taskState());
    }
}
