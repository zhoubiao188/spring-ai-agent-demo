package com.cloudship.agent.controller;

import com.cloudship.agent.dto.ChatEvent;
import com.cloudship.agent.dto.ChatRequest;
import com.cloudship.agent.dto.ChatResult;
import com.cloudship.agent.dto.HistoryResponse;
import com.cloudship.agent.service.AgentChatService;
import com.cloudship.agent.service.ConversationStore;
import com.cloudship.agent.service.DemoChatService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final AgentChatService agentChatService;
    private final DemoChatService demoChatService;
    private final ConversationStore conversationStore;
    private final boolean demoMode;
    private final String model;

    public ChatController(AgentChatService agentChatService,
                          DemoChatService demoChatService,
                          ConversationStore conversationStore,
                          @Value("${app.demo-mode:false}") boolean demoMode,
                          @Value("${spring.ai.openai.chat.options.model:unknown}") String model) {
        this.agentChatService = agentChatService;
        this.demoChatService = demoChatService;
        this.conversationStore = conversationStore;
        this.demoMode = demoMode;
        this.model = model;
    }

    /**
     * 流式对话。SSE 事件协议见 {@link ChatEvent}。
     * 前端用 fetch + ReadableStream 消费，天然支持 POST 和自定义 Header。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<ChatEvent>> stream(@Valid @RequestBody ChatRequest request,
                                                   ServerHttpResponse response) {
        // 防止 Nginx / 压缩中间件缓存 SSE，导致前端长时间收不到增量内容
        response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        response.getHeaders().set("X-Accel-Buffering", "no");

        Flux<ChatEvent> events = demoMode
                ? demoChatService.stream(request.conversationId(), request.message())
                : agentChatService.stream(request.conversationId(), request.message());

        return events.map(event -> ServerSentEvent.<ChatEvent>builder(event)
                .event(event.type())
                .build());
    }

    /**
     * 非流式对话，方便 curl / 服务端集成。
     */
    @PostMapping
    public Mono<ChatResult> chat(@Valid @RequestBody ChatRequest request) {
        return demoMode
                ? demoChatService.complete(request.conversationId(), request.message())
                : agentChatService.complete(request.conversationId(), request.message());
    }

    @GetMapping("/history/{conversationId}")
    public Mono<HistoryResponse> history(@PathVariable String conversationId) {
        return Mono.just(new HistoryResponse(conversationId, conversationStore.history(conversationId)));
    }

    @DeleteMapping("/history/{conversationId}")
    public Mono<Void> clear(@PathVariable String conversationId) {
        conversationStore.clear(conversationId);
        return Mono.empty();
    }

    @GetMapping("/health")
    public Mono<Map<String, Object>> health() {
        return Mono.just(Map.of(
                "status", "UP",
                "mode", demoMode ? "demo" : "live",
                "model", demoMode ? "demo-script" : model));
    }
}
