package com.gtw.example.agent.chat.model;

/**
 * 统一收口聊天返回结果，支持“待确认”这种非最终完成态。
 */
public record AgentResponse(
        String sessionId,
        String answer,
        boolean awaitingConfirmation,
        String confirmationId,
        String confirmationMessage,
        AgentTaskStateSnapshot taskState
) {

    public static AgentResponse completed(String sessionId, String answer) {
        return new AgentResponse(sessionId, answer, false, null, null, null);
    }

    public static AgentResponse completed(String sessionId, String answer, AgentTaskStateSnapshot taskState) {
        return new AgentResponse(sessionId, answer, false, null, null, taskState);
    }

    public static AgentResponse awaitingConfirmation(
            String sessionId,
            String answer,
            String confirmationId,
            String confirmationMessage,
            AgentTaskStateSnapshot taskState
    ) {
        return new AgentResponse(sessionId, answer, true, confirmationId, confirmationMessage, taskState);
    }
}
