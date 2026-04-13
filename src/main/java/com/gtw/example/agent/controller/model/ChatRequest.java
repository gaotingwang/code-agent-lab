package com.gtw.example.agent.controller.model;

public record ChatRequest(
        String message,
        String sessionId,
        String confirmationId,
        Boolean approved
) {
}
