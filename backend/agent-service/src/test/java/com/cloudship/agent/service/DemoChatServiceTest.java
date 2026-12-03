package com.cloudship.agent.service;

import com.cloudship.agent.dto.ChatEvent;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DemoChatServiceTest {

    @Test
    void shouldStreamEventsAndRememberTurn() {
        ConversationStore store = new ConversationStore();
        DemoChatService service = new DemoChatService(store);

        List<ChatEvent> events = service.stream("demo-1", "七天无理由退货规则是什么？")
                .collectList()
                .block(Duration.ofSeconds(5));

        assertThat(events).isNotEmpty();
        assertThat(events.get(0).type()).isEqualTo("meta");
        assertThat(events.get(events.size() - 1).type()).isEqualTo("done");
        assertThat(events.stream()
                .filter(event -> "delta".equals(event.type()))
                .map(ChatEvent::content)
                .reduce("", String::concat))
                .contains("七天无理由退货");
        assertThat(store.turnCount("demo-1")).isEqualTo(1);
    }
}
