package com.cloudship.agent.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationStoreTest {

    private final ConversationStore store = new ConversationStore();

    @Test
    void shouldKeepOnlyLatestTurns() {
        for (int i = 0; i < 12; i++) {
            store.append("c1", "q" + i, "a" + i);
        }

        assertThat(store.turnCount("c1")).isEqualTo(8);
        assertThat(store.history("c1").get(0).user()).isEqualTo("q4");
        assertThat(store.history("c1").get(7).user()).isEqualTo("q11");
    }

    @Test
    void shouldIsolateConversations() {
        store.append("c1", "hello", "hi");
        store.append("c2", "订单", "已查询");

        assertThat(store.history("c1")).hasSize(1);
        assertThat(store.history("c2")).hasSize(1);
        assertThat(store.history("c1").get(0).user()).isEqualTo("hello");
    }

    @Test
    void shouldClearConversation() {
        store.append("c1", "hello", "hi");
        store.clear("c1");

        assertThat(store.history("c1")).isEmpty();
        assertThat(store.turnCount("c1")).isZero();
    }
}
