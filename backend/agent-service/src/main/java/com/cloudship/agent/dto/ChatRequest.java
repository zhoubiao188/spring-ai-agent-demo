package com.cloudship.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "消息不能为空")
        @Size(max = 4000, message = "单条消息不能超过 4000 字")
        String message,

        @Size(max = 64, message = "conversationId 长度不能超过 64")
        String conversationId
) {
}
