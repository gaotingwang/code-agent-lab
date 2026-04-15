package com.gtw.example.agent.chat.model;

import com.gtw.example.agent.permission.PermissionEvaluation;
import dev.langchain4j.agent.tool.ToolExecutionRequest;

/**
 * 一次等待用户确认的高风险动作。
 */
public record PendingConfirmation(
        String confirmationId,
        String sessionId,
        AgentSession session,
        ToolExecutionRequest request,
        PermissionEvaluation evaluation
) {
}
