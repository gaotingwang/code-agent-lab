package com.gtw.example.agent.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiModelConfig {

    @Bean
    public ChatModel chatLanguageModel(AiProperties aiProperties, ObjectMapper objectMapper, ChatModelListener chatModelListener) {
        return MultiChoiceCompatibleChatModel.builder()
                .baseUrl(aiProperties.baseUrl())
                .apiKey(aiProperties.apiKey())
                .modelName(aiProperties.modelName())
                .temperature(aiProperties.temperature())
                .maxTokens(aiProperties.maxTokens())
                .timeout(Duration.ofSeconds(60))
                .maxRetries(1)
                .customHeaders(Map.of())
                .customParameters(Map.of())
                .objectMapper(objectMapper)
                .logRequests(Boolean.TRUE.equals(aiProperties.logRequests())) // 打印请求LLM的原生请求日志
                .logResponses(Boolean.TRUE.equals(aiProperties.logResponses())) // 打印LLM响应的原生响应日志
                .listeners(chatModelListener) // 这是Model的处理监听
                .build();
    }

    @Bean
    public StreamingChatModel streamingChatModel(AiProperties aiProperties, ChatModelListener chatModelListener) {
        return OpenAiStreamingChatModel.builder()
                .baseUrl(aiProperties.baseUrl())
                .apiKey(aiProperties.apiKey())
                .modelName(aiProperties.modelName())
                .temperature(aiProperties.temperature())
                .maxTokens(aiProperties.maxTokens())
                .timeout(Duration.ofSeconds(60))
                .logRequests(Boolean.TRUE.equals(aiProperties.logRequests()))
                .logResponses(Boolean.TRUE.equals(aiProperties.logResponses()))
                .listeners(chatModelListener)
                .build();
    }
}
