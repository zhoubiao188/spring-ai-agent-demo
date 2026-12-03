package com.cloudship.agent.dto;

import com.cloudship.agent.service.ConversationStore;

import java.util.List;

public record HistoryResponse(String conversationId, List<ConversationStore.Turn> turns) {
}
