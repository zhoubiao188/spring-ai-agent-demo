package com.cloudship.agent.service;

import com.cloudship.agent.config.AgentPrompts;
import com.cloudship.agent.dto.ChatEvent;
import com.cloudship.agent.dto.ChatResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Agent 对话编排：
 * 1. 读取该会话最近 N 轮历史
 * 2. 拼接系统提示词 + 历史消息 + 本轮用户消息
 * 3. 调用 ChatClient（自动完成 Tool Calling 循环）
 * 4. 把增量内容包装成 SSE 事件，并在成功结束后写入记忆
 */
@Service
public class AgentChatService {

    private static final Logger log = LoggerFactory.getLogger(AgentChatService.class);

    private final ChatClient chatClient;
    private final ConversationStore conversationStore;

    public AgentChatService(ChatClient chatClient, ConversationStore conversationStore) {
        this.chatClient = chatClient;
        this.conversationStore = conversationStore;
    }

    public Flux<ChatEvent> stream(String conversationId, String message) {
        String cid = normalize(conversationId);
        List<Message> messages = buildMessages(cid, message);
        StringBuilder answer = new StringBuilder();
        AtomicBoolean failed = new AtomicBoolean(false);

        Flux<ChatEvent> body = chatClient.prompt()
                .system(AgentPrompts.SYSTEM)
                .messages(messages)
                .stream()
                .content()
                .doOnNext(answer::append)
                .map(ChatEvent::delta)
                .onErrorResume(ex -> {
                    failed.set(true);
                    log.warn("AI 流式生成失败，conversationId={}", cid, ex);
                    return Flux.just(ChatEvent.error(friendlyError(ex)));
                })
                .doOnComplete(() -> {
                    if (!failed.get() && !answer.isEmpty()) {
                        conversationStore.append(cid, message, answer.toString());
                    }
                });

        return Flux.concat(
                Flux.just(ChatEvent.meta(cid)),
                body,
                Flux.just(ChatEvent.done()));
    }

    public Mono<ChatResult> complete(String conversationId, String message) {
        String cid = normalize(conversationId);
        return Mono.fromCallable(() -> {
                    List<Message> messages = buildMessages(cid, message);
                    String content = chatClient.prompt()
                            .system(AgentPrompts.SYSTEM)
                            .messages(messages)
                            .call()
                            .content();
                    String answer = content == null ? "" : content;
                    if (!answer.isBlank()) {
                        conversationStore.append(cid, message, answer);
                    }
                    return ChatResult.ok(cid, answer);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .onErrorResume(ex -> {
                    log.warn("AI 生成失败，conversationId={}", cid, ex);
                    return Mono.just(ChatResult.fail(cid, friendlyError(ex)));
                });
    }

    private List<Message> buildMessages(String conversationId, String message) {
        List<Message> messages = new ArrayList<>();
        for (ConversationStore.Turn turn : conversationStore.history(conversationId)) {
            messages.add(new UserMessage(turn.user()));
            messages.add(new AssistantMessage(turn.assistant()));
        }
        messages.add(new UserMessage(message));
        return messages;
    }

    public static String normalize(String conversationId) {
        return conversationId == null || conversationId.isBlank()
                ? UUID.randomUUID().toString()
                : conversationId;
    }

    static String friendlyError(Throwable ex) {
        String raw = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("401") || lower.contains("unauthorized")
                || lower.contains("invalid api key") || lower.contains("api key")) {
            return "AI 服务鉴权失败：请检查环境变量 AI_API_KEY 是否配置为有效的 DashScope API Key。";
        }
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return "AI 服务响应超时，请稍后重试。";
        }
        if (lower.contains("429") || lower.contains("rate limit")) {
            return "AI 服务触发限流，请稍后重试。";
        }
        String detail = raw.length() > 160 ? raw.substring(0, 160) + "…" : raw;
        return "AI 服务暂时不可用，请稍后重试。（" + detail + "）";
    }
}
