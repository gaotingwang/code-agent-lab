package com.gtw.example.agent.controller;

import com.gtw.example.agent.chat.service.SimpleChatService;
import com.gtw.example.agent.controller.model.ChatRequest;
import com.gtw.example.agent.controller.model.ChatResponse;
import com.gtw.example.agent.controller.model.SessionStateResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final SimpleChatService simpleChatService;

    public ChatController(SimpleChatService simpleChatService) {
        this.simpleChatService = simpleChatService;
    }

    /**
     *
     * 第一步：POST /api/chat
     * {
     *   "message": "请在 src/main/java/com/gtw/example/agent/chat/model/AgentSession.java 文件末尾追加一行注释：// phase6 confirm test"
     * }
     * 第二步：POST /api/chat
     * {
     *   "confirmationId": "上一步返回的confirmationId",
     *   "approved": true
     * }
     */
    @PostMapping
    public Mono<ChatResponse> chat(@RequestBody ChatRequest request) {
        return Mono.fromCallable(() -> {
                    var response = simpleChatService.chat(
                            request.message(),
                            request.sessionId(),
                            request.confirmationId(),
                            request.approved()
                    );
                    return new ChatResponse(
                            response.sessionId(),
                            response.answer(),
                            response.awaitingConfirmation(),
                            response.confirmationId(),
                            response.confirmationMessage(),
                            response.taskState()
                    );
                })
                .subscribeOn(Schedulers.boundedElastic());
    }

    @GetMapping("/session/{sessionId}")
    public Mono<SessionStateResponse> sessionState(@PathVariable String sessionId) {
        return Mono.fromCallable(() -> new SessionStateResponse(
                        sessionId,
                        simpleChatService.getSessionState(sessionId).orElse(null)
                ))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> streamChat(@RequestBody ChatRequest request) {
        return simpleChatService.streamChat(request.message());
    }
}
