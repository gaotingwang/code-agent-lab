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
    // 显式任务状态
    private final AgentTaskState taskState;

    /**
     * messages 像原始日志,保留的是“之前真实发生过什么”
     * taskState 像任务状态面板，保留的是“当前任务最关键的骨架信息”
     *
     * 只靠 messages 也能工作，但会有几个问题：
     * 1.重要状态分散在历史消息里，不够集中
     *   比如“已经读过哪些文件”、“已经改过哪些文件”，在消息里是零散出现的，不是集中表达的
     * 2.模型每轮都要自己重新归纳这些状态，稳定性较差
     *   这会增加不稳定性，有时它会忘，有时会重复读文件，有时会忽略已改动内容
     * 3.后续如果消息很多，任务骨架容易被埋深
     *   如果未来要缩短历史消息，taskState这种结构化状态就会更有价值，因为它能保留任务主干，不完全依赖完整聊天记录
     *
     * 真正稳定的 Agent，不是要求模型永远记住所有原文，而是让它在需要时能回到正确原文
     * 不是“把更多内容塞进记忆”，而是“让模型基于会话状态，更聪明地重取关键上下文”。
     */

    private AgentSession(String sessionId, Path workingDirectory, List<ChatMessage> messages, AgentTaskState taskState) {
        this.sessionId = sessionId;
        this.workingDirectory = workingDirectory;
        this.messages = messages;
        this.taskState = taskState;
    }

    public static AgentSession start(Path workingDirectory, String systemPrompt, String userMessage) {
        return start(UUID.randomUUID().toString(), workingDirectory, systemPrompt, userMessage);
    }

    public static AgentSession start(String sessionId, Path workingDirectory, String systemPrompt, String userMessage) {
        List<ChatMessage> messages = new ArrayList<ChatMessage>();
        messages.add(SystemMessage.from(systemPrompt));
        messages.add(UserMessage.from(userMessage));
        return new AgentSession(sessionId, workingDirectory, messages, new AgentTaskState(userMessage));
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

    public void addUserMessage(String userMessage) {
        messages.add(UserMessage.from(userMessage));
        taskState.updateCurrentGoal(userMessage);
    }

    public void replaceSystemPrompt(String systemPrompt) {
        if (!messages.isEmpty() && messages.get(0) instanceof SystemMessage) {
            messages.set(0, SystemMessage.from(systemPrompt));
        }
    }

    public AgentTaskState taskState() {
        return taskState;
    }

    public void recordReadFile(String path) {
        taskState.recordReadFile(path);
    }

    public void recordModifiedFile(String path) {
        taskState.recordModifiedFile(path);
    }

    public void updatePendingActionSummary(String pendingActionSummary) {
        taskState.updatePendingActionSummary(pendingActionSummary);
    }

    public void clearPendingActionSummary() {
        taskState.clearPendingActionSummary();
    }

    public AgentToolContext toolContext() {
        return new AgentToolContext(workingDirectory, sessionId);
    }
}
