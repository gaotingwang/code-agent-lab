package com.gtw.example.agent.controller.model;

public record ChatResponse(
        String sessionId,
        String answer,
        boolean awaitingConfirmation,
        String confirmationId,
        String confirmationMessage
) {
}
