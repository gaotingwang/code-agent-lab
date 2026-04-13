package com.gtw.example.agent.chat.service;

import com.gtw.example.agent.chat.model.AgentResponse;
import com.gtw.example.agent.chat.runtime.AgentRuntimeService;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

/**
 * 应用入口，只负责对外提供接口
 */
@Service
public class SimpleChatService {

    private final StreamingChatModel streamingChatModel;
    private final AgentRuntimeService agentRuntimeService;

    public SimpleChatService(
            StreamingChatModel streamingChatModel,
            AgentRuntimeService agentRuntimeService
    ) {
        this.streamingChatModel = streamingChatModel;
        this.agentRuntimeService = agentRuntimeService;
    }

    public AgentResponse chat(String userMessage, String sessionId, String confirmationId, Boolean approved) {
        // 通过主循环控制器来真实执行
        return agentRuntimeService.run(userMessage, sessionId, confirmationId, approved);
    }

    public Flux<String> streamChat(String userMessage) {
        return Flux.create(sink -> streamingChatModel.chat(userMessage, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                sink.next(partialResponse);
            }

            @Override
            public void onCompleteResponse(ChatResponse chatResponse) {
                sink.complete();
            }

            @Override
            public void onError(Throwable error) {
                sink.error(error);
            }
        }));
    }
}
