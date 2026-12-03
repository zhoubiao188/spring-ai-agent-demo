package com.cloudship.agent.service;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内会话记忆：按 conversationId 保存最近 N 轮问答。
 * 生产环境建议替换为 Redis / JDBC + MessageWindowChatMemory，
 * 这里刻意保持无外部依赖，方便读者一键运行。
 */
@Component
public class ConversationStore {

    private static final int MAX_TURNS = 8;

    private final Map<String, Deque<Turn>> buckets = new ConcurrentHashMap<>();

    public List<Turn> history(String conversationId) {
        Deque<Turn> turns = buckets.get(conversationId);
        if (turns == null) {
            return List.of();
        }
        synchronized (turns) {
            return List.copyOf(turns);
        }
    }

    public void append(String conversationId, String user, String assistant) {
        Deque<Turn> turns = buckets.computeIfAbsent(conversationId, key -> new ArrayDeque<>());
        synchronized (turns) {
            turns.addLast(new Turn(user, assistant));
            while (turns.size() > MAX_TURNS) {
                turns.removeFirst();
            }
        }
    }

    public void clear(String conversationId) {
        buckets.remove(conversationId);
    }

    public int turnCount(String conversationId) {
        Deque<Turn> turns = buckets.get(conversationId);
        if (turns == null) {
            return 0;
        }
        synchronized (turns) {
            return turns.size();
        }
    }

    public record Turn(String user, String assistant) {
    }
}
