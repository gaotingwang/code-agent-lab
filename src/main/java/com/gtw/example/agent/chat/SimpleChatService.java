package com.gtw.example.agent.chat;

import dev.langchain4j.model.chat.ChatModel;
import org.springframework.stereotype.Service;

@Service
public class SimpleChatService {

    private final ChatModel chatLanguageModel;

    public SimpleChatService(ChatModel chatLanguageModel) {
        this.chatLanguageModel = chatLanguageModel;
    }

    public String chat(String userMessage) {
        return chatLanguageModel.chat(userMessage);
    }
}
