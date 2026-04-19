package com.gtw.example.agent.controller.model;

import com.gtw.example.agent.chat.model.AgentTaskStateSnapshot;

public record SessionStateResponse(
        String sessionId,
        AgentTaskStateSnapshot taskState
) {
}
