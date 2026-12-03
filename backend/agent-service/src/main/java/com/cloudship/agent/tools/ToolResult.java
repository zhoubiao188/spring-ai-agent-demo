package com.cloudship.agent.tools;

/**
 * 工具统一返回结构。不要让工具直接抛异常：
 * 把失败原因作为可读信息返回给模型，模型才能组织出自然的兜底回复。
 */
public record ToolResult<T>(boolean success, String message, T data) {

    public static <T> ToolResult<T> ok(String message, T data) {
        return new ToolResult<>(true, message, data);
    }

    public static <T> ToolResult<T> fail(String message) {
        return new ToolResult<>(false, message, null);
    }
}
