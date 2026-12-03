package com.cloudship.agent.dto;

public record ChatResult(String conversationId, String content, String error) {

    public static ChatResult ok(String conversationId, String content) {
        return new ChatResult(conversationId, content, null);
    }

    public static ChatResult fail(String conversationId, String error) {
        return new ChatResult(conversationId, null, error);
    }
}
