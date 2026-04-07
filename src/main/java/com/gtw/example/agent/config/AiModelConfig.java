package com.gtw.example.agent.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import java.time.Duration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiModelConfig {

    @Bean
    public ChatModel chatLanguageModel(AiProperties aiProperties, ChatModelListener chatModelListener) {
        return OpenAiChatModel.builder()
                .baseUrl(aiProperties.baseUrl())
                .apiKey(aiProperties.apiKey())
                .modelName(aiProperties.modelName())
                .temperature(aiProperties.temperature())
                .maxTokens(aiProperties.maxTokens())
                .timeout(Duration.ofSeconds(60))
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
