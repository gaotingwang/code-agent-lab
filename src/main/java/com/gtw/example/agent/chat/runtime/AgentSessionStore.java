package com.gtw.example.agent.chat.runtime;

import com.gtw.example.agent.chat.model.AgentSession;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 阶段 8 第一版只做进程内会话续接。
 * 先把会话状态从 Runtime 方法体里抽出来，后续再替换成文件或数据库实现。
 */
@Component
public class AgentSessionStore {

    private final Map<String, AgentSession> storage = new ConcurrentHashMap<String, AgentSession>();

    public Optional<AgentSession> find(String sessionId) {
        return Optional.ofNullable(storage.get(sessionId));
    }

    public void save(AgentSession session) {
        storage.put(session.sessionId(), session);
    }
}
