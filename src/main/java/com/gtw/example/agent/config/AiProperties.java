package com.gtw.example.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        String baseUrl,
        String apiKey,
        String modelName,
        Double temperature,
        Integer maxTokens,
        String workingDirectory,
        Boolean logMessages,
        Boolean logRequests,
        Boolean logResponses
) {
}
