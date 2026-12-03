package com.cloudship.agent.dto;

/**
 * SSE 事件协议。前端只需要识别 4 种事件：
 * meta   -> 会话 ID
 * delta  -> 增量文本
 * done   -> 生成结束
 * error  -> 可展示的错误信息
 */
public record ChatEvent(String type, String content, String conversationId, String message) {

    public static ChatEvent meta(String conversationId) {
        return new ChatEvent("meta", null, conversationId, null);
    }

    public static ChatEvent delta(String content) {
        return new ChatEvent("delta", content, null, null);
    }

    public static ChatEvent done() {
        return new ChatEvent("done", null, null, null);
    }

    public static ChatEvent error(String message) {
        return new ChatEvent("error", null, null, message);
    }
}
