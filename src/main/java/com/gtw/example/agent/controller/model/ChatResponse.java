package com.gtw.example.agent.controller.model;

import com.gtw.example.agent.chat.model.AgentTaskStateSnapshot;

public record ChatResponse(
        String sessionId,
        String answer,
        boolean awaitingConfirmation,
        String confirmationId,
        String confirmationMessage,
        AgentTaskStateSnapshot taskState
) {
}
