package com.gtw.example.agent.chat.model;

import com.gtw.example.agent.tool.AgentToolContext;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 收口当前 Agent 运行时的会话状态，避免状态散落在 runtime 方法内部。
 * 这里关注运行时有哪些会话状态要被保存
 * 是挂记忆、权限、任务状态的基础对象
 */
public class AgentSession {

    private final String sessionId;
    private final Path workingDirectory;
    private final List<ChatMessage> messages;

    private AgentSession(String sessionId, Path workingDirectory, List<ChatMessage> messages) {
        this.sessionId = sessionId;
        this.workingDirectory = workingDirectory;
        this.messages = messages;
    }

    public static AgentSession start(Path workingDirectory, String systemPrompt, String userMessage) {
        return start(UUID.randomUUID().toString(), workingDirectory, systemPrompt, userMessage);
    }

    public static AgentSession start(String sessionId, Path workingDirectory, String systemPrompt, String userMessage) {
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        messages.add(SystemMessage.from(systemPrompt));
        messages.add(UserMessage.from(userMessage));
        return new AgentSession(sessionId, workingDirectory, messages);
    }

    public List<ChatMessage> messages() {
        return messages;
    }

    public String sessionId() {
        return sessionId;
    }

    public void addMessage(ChatMessage message) {
        messages.add(message);
    }

    public AgentToolContext toolContext() {
        return new AgentToolContext(workingDirectory, sessionId);
    }
}
