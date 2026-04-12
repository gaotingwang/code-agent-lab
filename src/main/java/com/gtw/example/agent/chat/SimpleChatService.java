package com.gtw.example.agent.chat;

import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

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

    public String chat(String userMessage) {
        return agentRuntimeService.run(userMessage);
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
