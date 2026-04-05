package com.gtw.example.agent.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiModelConfig {

    @Bean
    public ChatModel chatLanguageModel(AiProperties aiProperties) {
        return OpenAiChatModel.builder()
                .baseUrl(aiProperties.baseUrl())
                .apiKey(aiProperties.apiKey())
                .modelName(aiProperties.modelName())
                .temperature(aiProperties.temperature())
                .maxTokens(aiProperties.maxTokens())
                .timeout(Duration.ofSeconds(60))
                .build();
    }
}
