package com.gtw.example.agent.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.listener.ChatModelErrorContext;
import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import jakarta.annotation.PostConstruct;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ConsoleChatModelListener implements ChatModelListener {

    private static final Logger log = LoggerFactory.getLogger(ConsoleChatModelListener.class);

    private final ObjectMapper objectMapper;
    private final AiProperties aiProperties;

    public ConsoleChatModelListener(ObjectMapper objectMapper, AiProperties aiProperties) {
        this.objectMapper = objectMapper;
        this.aiProperties = aiProperties;
    }

    @PostConstruct
    void printLoggingStatus() {
        log.info("[ConsoleChatModelListener] app.ai.log-messages={}", aiProperties.logMessages());
    }

    @Override
    public void onRequest(ChatModelRequestContext context) {
        if (!Boolean.TRUE.equals(aiProperties.logMessages())) {
            return;
        }
        log.info("\r\n========== LLM REQUEST ==========\n{}", formatMessages(context.chatRequest().messages()));
    }

    @Override
    public void onResponse(ChatModelResponseContext context) {
        if (!Boolean.TRUE.equals(aiProperties.logMessages())) {
            return;
        }
        log.info("========== LLM RESPONSE ==========\n{}", formatMessage(context.chatResponse().aiMessage()));
    }

    @Override
    public void onError(ChatModelErrorContext context) {
        if (!Boolean.TRUE.equals(aiProperties.logMessages())) {
            return;
        }
        log.error("========== LLM ERROR ==========\n{}", formatMessages(context.chatRequest().messages()), context.error());
    }

    private String formatMessages(List<ChatMessage> messages) {
        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < messages.size(); index++) {
            if (index > 0) {
                builder.append("\n\n");
            }
            builder.append("[").append(index).append("] ").append(formatMessage(messages.get(index)));
        }
        return builder.toString();
    }

    private String formatMessage(ChatMessage message) {
        if (message instanceof SystemMessage systemMessage) {
            return "SYSTEM\n" + systemMessage.text();
        }
        if (message instanceof UserMessage userMessage) {
            return "USER\n" + userText(userMessage);
        }
        if (message instanceof AiMessage aiMessage) {
            return "AI\n" + aiText(aiMessage);
        }
        if (message instanceof ToolExecutionResultMessage toolMessage) {
            return "TOOL_RESULT " + toolMessage.toolName() + " (" + toolMessage.id() + ")\n" + toolMessage.text();
        }
        return message.type() + "\n" + message;
    }

    private String userText(UserMessage userMessage) {
        if (userMessage.hasSingleText()) {
            return userMessage.singleText();
        }
        return safeJson(userMessage.contents());
    }

    private String aiText(AiMessage aiMessage) {
        StringBuilder builder = new StringBuilder();
        if (aiMessage.text() != null && !aiMessage.text().isBlank()) {
            builder.append(aiMessage.text());
        }
        if (aiMessage.hasToolExecutionRequests()) {
            if (builder.length() > 0) {
                builder.append("\n");
            }
            builder.append("toolCalls=");
            builder.append(safeJson(aiMessage.toolExecutionRequests()));
        }
        if (builder.length() == 0) {
            builder.append("(empty)");
        }
        return builder.toString();
    }

    private String safeJson(Object value) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            return String.valueOf(value);
        }
    }
}
